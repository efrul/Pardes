"""Compares two LuceneAB.kt runs of the same searches: every list and every score, then the stages' timings (the last
round's) and the time of each kind of search.

    python3 compare.py a.jsonl b.jsonl [label_a label_b]
"""

import json
import statistics
import sys


def load(path):
    with open(path, encoding="utf-8") as f:
        return {r["id"]: r for r in map(json.loads, f)}


def pct(values, q):
    values = sorted(values)
    return values[min(len(values) - 1, int(round(q * (len(values) - 1))))]


a, b = load(sys.argv[1]), load(sys.argv[2])
la, lb = (sys.argv[3], sys.argv[4]) if len(sys.argv) > 4 else ("A", "B")
assert a.keys() == b.keys(), "not the same searches"
fields = ("hybrid", "lexCand", "denseCand")
same = {f: 0 for f in fields}
same_ids = {f: 0 for f in fields}
diffs = []
for i in a:
    ra, rb = a[i], b[i]
    for f in fields:
        if ra[f] == rb[f]:
            same[f] += 1
            same_ids[f] += 1
        else:
            ids_a, ids_b = [x[0] for x in ra[f]], [x[0] for x in rb[f]]
            if ids_a == ids_b:
                same_ids[f] += 1
            diffs.append((i, f, ids_a == ids_b, ra[f][:5], rb[f][:5]))
    for k in ("lexTotal", "baseTotal", "scope", "errors"):
        if ra.get(k) != rb.get(k):
            diffs.append((i, k, False, ra.get(k), rb.get(k)))
n = len(a)
print(f"{n} searches")
for f in fields:
    print(f"  {f:10s} identical (ids and scores): {same[f]}/{n}   same ids in the same order: {same_ids[f]}/{n}")
others = [d for d in diffs if d[1] not in fields]
print(f"  lexTotal/baseTotal/scope/errors differing: {len(others)}")
errs = sum(1 for r in a.values() if r["errors"])
print(f"  searches with an error ({la}): {errs}; ({lb}): {sum(1 for r in b.values() if r['errors'])}")
for d in diffs[:30]:
    print("  DIFF", d[0], d[1], "same ids" if d[2] else "", "\n     ", la, d[3], "\n     ", lb, d[4])

print("\ntimings, last round (ms): median / p90 / mean / total")
stages = ("baseFacetsMs", "hybMs", "lexMs", "facetsMs", "denseMs")
for s in stages:
    ta = [r["timings"][-1][s] for r in a.values()]
    tb = [r["timings"][-1][s] for r in b.values()]
    print(
        f"  {s:12s} {la}: {statistics.median(ta):7.1f} / {pct(ta, .9):7.1f} / {statistics.mean(ta):7.1f} / {sum(ta):8.0f}"
        f"   {lb}: {statistics.median(tb):7.1f} / {pct(tb, .9):7.1f} / {statistics.mean(tb):7.1f} / {sum(tb):8.0f}"
        f"   ratio of totals {sum(tb) / max(sum(ta), 1e-9):.3f}"
    )
kinds = sorted({r["kind"] for r in a.values()})
print("\nper kind, last round, sum of all stages (ms): median / mean")
for k in kinds:
    ta = [sum(r["timings"][-1][s] for s in stages) for r in a.values() if r["kind"] == k]
    tb = [sum(r["timings"][-1][s] for s in stages) for r in b.values() if r["kind"] == k]
    print(f"  {k:5s} n={len(ta):3d}  {la}: {statistics.median(ta):7.1f} / {statistics.mean(ta):7.1f}   {lb}: {statistics.median(tb):7.1f} / {statistics.mean(tb):7.1f}")
