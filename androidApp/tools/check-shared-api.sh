#!/usr/bin/env bash
# Gate for the code Android compiles from outside androidApp/: Pardes desktop's files that the Sync tasks of
# app/build.gradle.kts copy as they are, SeforimLibrary's modules, htmlparser and icons. Lint leaves these sources out,
# and a call Android 8.0 (API 26) lacks fails there only when it runs, often inside a runCatching that hides it
# (desktop's PardesLexicon called Stream.toList, API 34, and its dictionary was never built on Android 13, 2026-12-03).
# Their classes are taken from the release build by package and source file, then dexed for API 26 and checked as
# lucene-android's gate checks lucene-core (lucene-android/check-min-api.sh --levels-only).
#
# Usage: tools/check-shared-api.sh, after :app:assembleRelease (or :app:compileReleaseKotlinAndroid).
set -euo pipefail

here="$(cd "$(dirname "$0")/.." && pwd)"
classes="$here/app/build/tmp/kotlin-classes/release"
out="$here/app/build/check-shared-api"
if [ ! -d "$classes" ]; then
  echo "no release classes in $classes: run ./gradlew :app:compileReleaseKotlinAndroid first" >&2
  exit 2
fi
mkdir -p "$out"

python3 - "$here" "$classes" "$out/shared.jar" <<'PY'
import os, re, struct, sys, zipfile

here, classes, jar = sys.argv[1:4]
app = os.path.join(here, 'app')
library = os.path.normpath(os.path.join(here, '..', 'SeforimLibrary'))
desktop = os.path.normpath(os.path.join(here, '..'))
build = open(os.path.join(app, 'build.gradle.kts'), encoding='utf-8').read()
# The files Android leaves out of the directories it compiles: its own variants have their names
excluded = set()
for block in re.findall(r'kotlin\.exclude\((.*?)\)', build, re.S):
    excluded.update(re.findall(r'"([^"]+\.kt)"', block))

generated = os.path.join(app, 'build', 'generated')
dirs = [os.path.join(generated, d) for d in os.listdir(generated)
        if d.startswith(('desktop', 'patch')) and 'Test' not in d]
dirs += [os.path.join(library, d, 'src', s, 'kotlin') for d, s in
         [('core', 'commonMain'), ('dao', 'commonMain'), ('dao', 'androidMain'), ('search', 'jvmMain'), ('delta-updater', 'jvmMain')]]
dirs += [os.path.join(desktop, d, 'src', 'commonMain', 'kotlin') for d in ('htmlparser', 'icons')]

shared = set()  # (package's folder, file name)
for top in dirs:
    for root, _, files in os.walk(top):
        for name in files:
            path = os.path.join(root, name)
            if not name.endswith('.kt') or os.path.relpath(path, top) in excluded:
                continue
            found = re.search(r'^package\s+([\w.]+)', open(path, encoding='utf-8').read(), re.M)
            shared.add((found.group(1).replace('.', '/') if found else '', name))

def source_file(data):
    """The class's SourceFile attribute, read from its constant pool and attributes."""
    count, = struct.unpack_from('>H', data, 8)
    i, k, utf8 = 10, 1, {}
    while k < count:
        tag = data[i]
        i += 1
        if tag == 1:
            size, = struct.unpack_from('>H', data, i)
            utf8[k] = data[i + 2:i + 2 + size].decode('utf-8', 'replace')
            i += 2 + size
        elif tag in (5, 6):
            i += 8
            k += 1
        else:
            i += {3: 4, 4: 4, 7: 2, 8: 2, 16: 2, 19: 2, 20: 2, 9: 4, 10: 4, 11: 4, 12: 4, 17: 4, 18: 4, 15: 3}[tag]
        k += 1
    interfaces, = struct.unpack_from('>H', data, i + 6)
    i += 8 + 2 * interfaces
    for _ in range(2):  # fields, then methods
        members, = struct.unpack_from('>H', data, i)
        i += 2
        for _ in range(members):
            attributes, = struct.unpack_from('>H', data, i + 6)
            i += 8
            for _ in range(attributes):
                size, = struct.unpack_from('>I', data, i + 2)
                i += 6 + size
    attributes, = struct.unpack_from('>H', data, i)
    i += 2
    for _ in range(attributes):
        name, size = struct.unpack_from('>HI', data, i)
        if utf8.get(name) == 'SourceFile':
            return utf8.get(struct.unpack_from('>H', data, i + 6)[0])
        i += 6 + size
    return None

taken = 0
with zipfile.ZipFile(jar, 'w') as z:
    for root, _, files in os.walk(classes):
        for name in files:
            if name.endswith('.class'):
                path = os.path.join(root, name)
                folder = os.path.relpath(root, classes)
                if (folder, source_file(open(path, 'rb').read())) in shared:
                    z.write(path, os.path.relpath(path, classes))
                    taken += 1
print(f'{len(shared)} shared files, {taken} classes', file=sys.stderr)
PY

"$here/lucene-android/check-min-api.sh" --levels-only "$out/shared.jar"
