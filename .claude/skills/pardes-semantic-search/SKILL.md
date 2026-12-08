---
name: pardes-semantic-search
description: Pardes desktop's open semantic search (one of Dicta's open models, BEREL_3.0 since pack 8 and neodictabert-bilingual-embed before, fine-tuned on the library's links, ONNX int8 + Lucene HNSW + RRF) and its model pipeline in the efrul/pardes-semantic repository (export, benchmark, fine-tuning, distillation, Kaggle runs, vector index). Use for any task on semantic or hybrid search, the embedding model, ONNX, the tokenizer parity, the benchmark or an outside evaluation set (crfh1672/search-queries), training or distilling, Kaggle or Colab GPU runs, pardes.vec.lucene, "smart find", or the common sources line above the search results (שורת מקורות משותפים), even when the request doesn't name them (e.g. "the search doesn't find by meaning", "train the model again", "why is the vector index ignored").
---

# Pardes semantic search

Read `SEMANTIC_SEARCH.md` (app side), and pardes-semantic's `README.md` (pipeline) and `BENCHMARK.md` (numbers)
first. Since 2026-11-05 the model is its own repository, https://github.com/efrul/pardes-semantic: its pipeline,
evaluations and Kaggle runs, and the trained models as its releases (`models.yml`). It holds this repository as its
`pardes` submodule, for the tools that check the model against the app's code. Add it to the session (`add_repo`)
for any model work; the paths of the model's scripts below are in it. Here, `semantic-model/` keeps only `NOTICE.md`
and the packs' `release_notes.py`. Read `docs/COMMON_SOURCES_PLAN.md` before building the common sources line above the results. Its parts are open: Dicta's models (CC BY 4.0, and Apache 2.0 for BEREL), ONNX Runtime, Lucene. What Pardes makes of them and releases (the trained models, the packs) is CC BY-NC 4.0, for no commercial use, since 2026-12-07 (the user's decision; pardes-semantic's `CLAUDE.md`, The models' licences): a pack names it in its manifest (`license`). Since 2026-12-08 (the user's decision) what was released before is offered under it too: `release_notes.py` writes the notes of a pack that names none, one from before, as offered under it, with the licence it was released under and that a copy received under that one keeps it (`semantic-notes.yml` with `all` writes every pack's notes again, a trial staying a trial), and pardes-semantic's `model-licence.yml` issues an earlier model again. Never say an earlier licence was taken back. Never use Zayit's semantic package or its
model for Pardes; the app loads the legacy model only when `SEFORIM_MODEL_DIR` points at it, for a local comparison.

The app side lives in Zayit's code, so the `zayit-fidelity` skill's rules hold for every change: written as the
code around it, the smallest hook in Zayit's files, and every file added or changed here (`features/search/semantic/`,
what is left of `semantic-model/`, their tests) described in `docs/ZAYIT_CHANGE_MAP.md` in the same commit.

## Invariants (break one and search silently returns wrong lines)

- **Query and corpus share the cleaner and tokenizer.** `pardes_semantic/clean.py` = `OpenModelCleaner.kt`;
  the tokenizers library = `HfTokenizer.kt`. After touching either, regenerate the fixtures
  (`make_parity_fixtures.py --db ...`, base books only: the fixtures are committed) and run `HfTokenizerParityTest`.
  A cleaner change is a new `CLEANER_ID` and a re-embedded corpus.
- **Index and model share the id** (`pardes-model.json` `id` = the index's commit `pardes.model`); the app refuses a
  mismatch. The id covers the weights and the cleaner, not the quantization.
- **int8 with `reduce_range`.** Full-range int8 saturates on x86 without VNNI (Kaggle's CPU: cosine 0.78). The export
  checks int8 against PyTorch and fails below min 0.97 / mean 0.985; before failing it leaves in fp32 the one
  feed-forward output that drifts most, when that passes (tune14: the third layer's `ffn/w3`, 0.939 → 0.993, 8 MB
  more), and `pardes-model.json`'s `quantization` names it.
- **Mean pooling and L2 are in the ONNX graph**; output `sentence_embedding` [batch, dim]. Queries get `"query: "`.
- **A passage table is its model's** (`passage-table.bin` beside the model, named in its `pardes-model.json` under
  `passageTable`): its header names the id of the model it was learnt from, the app refuses any other (and then weighs
  every passage by the model, as without a table), and the installer checks its sha256. A new model, tokenizer or
  cleaner is a new table: `highlight_table.py passages`, `train`, `export`, then `fixtures` into
  `SeforimApp/src/jvmTest/resources/semantic/` (a model on BEREL: `semantic/berel/`, beside BEREL's tokenizer) and
  `PassageTableParityTest` or `BerelPassageTableParityTest` (desktop, and Android on a device).
  - **A table has a row for a piece's id, not for its place in the vocabulary:** BEREL's tokenizer names 127,998 pieces
    by ids up to 127,999 (ids 24 and 473 name none), and a table sized by the count had no row for the last
    (`highlight_table.py train` sizes it by the largest id since 2026-12-07; `PassageTable.kt` takes the size from
    the file). Nearly every piece of BEREL's vocabulary is in the library (121,379, against 63,958 of Dicta's), so
    its table is 47 MB against tune14's 25. The same rule (0.15, 5) fits it: pardes-semantic's
    `eval-pool/results-single.md`, section 5.

## Pitfalls already solved

- NeoBERT's `onnx_eager` attention multiplies scores by the mask (padding leaks into batches): export the SDPA path,
  with `nn.RMSNorm` swapped for an eager one (opset 17, the app's ONNX Runtime 1.17).
- Java's Unicode `\w` includes the joiners (U+200C/D); Oniguruma's doesn't: `HfTokenizer.onigWordClass`.
- ktlint (CLI 1.5.0, the repo's `.editorconfig`, *not* `android_studio`) rewrites `\uXXXX` escapes into invisible
  characters: write regex escapes (`"\\u00A0"`).
- Kaggle: `/kaggle/src` is read-only (unpack to /tmp); GPU and internet need a phone-verified account; a run cut off
  by the session loses its output (`--deadline`); child output is buffered unless `PYTHONUNBUFFERED`; the distillation
  ran out of GPU memory until the student was cut on the CPU; a full-model checkpoint with optimizer is ~4.4 GB.
- Meaning highlights (`Passages`, `IndependentSemanticSearch.bestPassages`): passages are verbatim ranges of the line,
  since `SearchEngine.highlights` finds them again with `indexOf`; they are embedded as documents (`documentPrefix`),
  the query with its prefix. A results snippet's text is HTML-escaped (`&amp;`, `&nbsp;`, `SnippetSources.clean`;
  quotes stay `"`): the cutter must not end a sentence at an entity's `;`. Check a change with the real model on
  the whole library: a page of 25 is refined in 0.8 s on average (1.5 s p90) on 4 CPUs, a line already embedded
  (the preview, the reader) in under 1 ms.
- **The passage table** (2026-12-01; `PassageTable`, `PassagePicks`, pardes-semantic's `highlight_table.py` and
  `eval-pool/results-static-highlights.md`): a row of int8 for each piece of the vocabulary, a passage's vector the sum
  of its pieces' rows. The model reads only the passages within `gap` of the table's closest, `top` at most (0.15 and
  5: a third of the passages), and none where one stands alone. A page comes with bold only where no model is needed
  (`HybridSearchEngine.resolvePage`, `quickPassages`): the lines the table decides alone and those of one passage, 43%
  of the lines of real searches; `refinedSnippets` then gives the model's pick for the others.
  - **A highlight shown never moves** (the user's decision, 2026-12-01): the first trial bolded the table's closest in
    every line at once, and in a quarter of the lines the model then moved it. Don't bring that back.
  - **The int8 model's vector of a passage depends on the run it is in** (dynamic quantization takes its ranges from
    the whole batch): the model's own pick changes with the batch in 5% of the lines, and the app's int8 pick is the
    fp32 model's in 93.5%. Measure a change of the highlights on the same vectors (`highlight_table.py measure`: 95.9%
    with the rule), and read the app's own number (`PassagesBench`: 93.2%, against a model run in other batches)
    beside that bound; against fp32 the rule gives 91.0%.
  - **Tried, and worse or no better:** rows of unit length (the index's quantization: 4% lost; one scale for the whole
    table loses nothing); fewer dimensions by PCA (192: 0.8 points lost); the table fitted to the model's choice among a
    line's passages, with pseudo-queries (72% alone became 65%); the query's words in a passage added to the table's
    score; always the table's first three (never above 94% of the model's picks, for 40% of its work).
  - **The tokenizer, not the table, is the cost:** 0.1 ms a passage in Kotlin (the pre-tokenizer's long alternation)
    against 5 µs to weigh it, so `PassagePicks` keeps the last passages' pieces. The file is mapped (0.5 MB of heap);
    `PassageTable.open` reads it whole where a runtime maps no file.
  - **Android's unit tests did not compile on 2026-12-01**, before this change: three of desktop's tests copied there
    name what Android's variants lack (`SessionViews`, `PendingSemanticPack.renameWaiting`,
    `SemanticPackReleases.infoOf`). To run the others, leave those three out of `syncDesktopSemanticTests` for the run.
    Android's `PendingSemanticPack` also drops a staged pack that can't go in, where desktop keeps it for the next
    start: the cases of desktop's `PendingSemanticPackTest` that assert the keeping can't pass there.
    - **One of the others fails there, and is no sign of a new fault** (2026-12-07: 66 tests on `main`, 1 failed):
      `MeaningFacetsTest`'s case of `meaningHits`, which Android's `HybridSearchEngine` does not have
      (`MeaningFacets`'s default answers nothing). Run the tests on the base too before blaming a change.
    - **They need no emulator:** the SDK's `platform-tools`, `platforms;android-36` and `build-tools;36.0.0` (480 MB;
      the build fetches the NDK itself), then `./gradlew :app:testDebugUnitTest --tests "*features.search.semantic*"`
      in `androidApp/`, with a UTF-8 locale and a `gh` that fails first on `PATH`, as `gradle.sh` gives desktop.
- Gradle runs in the cloud container since `pardes-desktop-run`'s `setup.sh` gives it a mirror of Maven Central: run
  ktlint, detekt's source-set tasks and the tests through its `gradle.sh` before a push (`zayit-fidelity`, rule 4; on
  2026-12-07, from a cold build on 4 CPUs, `ktlintCheck` took 11 minutes and `:SeforimApp:jvmTest` 5 after it).
  pardes-semantic's harness still compiles the semantic package with a standalone kotlinc (`search-order/build.sh`:
  `kotlin-compiler-embeddable` from Maven Central plus SeforimLibrary's `search/` types), which needs no Gradle.
- A new index: `check_vectors.py`, then `eval-100/harness/IndexCheck.kt` + `check_index.py`, then every evaluation
  through `Eval.kt`/`Cands.kt` and `eval-real/level_order.py` (BENCHMARK.md, section 7). The HNSW graph misses about a
  quarter of the exact first ten in searches over all books with short queries (0.99 over the base books): known, not
  fixed by a larger k, `SeededKnnVectorQuery` or M 32. An ideal index (`ExactCands.kt`) does not improve the judged
  pages, and finds 2% more of the held-out questions' targets. A cause found on 2026-11-04: identical lines (a heading
  repeated hundreds of times, "הפרדס לרש"י הלכ' שבת" in קובץ שיטות קמאי, "סעיף קטן נח" in כף החיים) share one vector,
  each the others' neighbors, and a walk that enters such a cluster can't leave it: `vec` returns 33 of 150 for "שבת",
  "יין נסך" and "חמץ בפסח" (all identical). With a books filter Lucene then falls back to an exact search of the whole
  filter (0.4 to 1 s in תלמוד or הלכה). The fix is an index with each text once (SEMANTIC_SEARCH.md, known limitations).
  Until a pack has one, the app gets out of the trap itself (`49574d08`, 2026-11-10): the dense search walks the
  graph on its own, and a walk that comes back short starts again from the words' first 64 hits (4 seeds stayed
  trapped; seeds in base books are not in the `vec` graph). 150 lines in 20 to 30 ms, the Talmud's first page in 56 to
  82 ms where it took 272 to 326; only a search the words find nothing for still scores a whole scope. Lucene 10.5's
  `searchNearestVectors` takes `AcceptDocs`, not `Bits`. `DenseTrapTest` asserts three in four of the exact
  neighbours, which is what the walk reaches.
- **Measure a search by scope on a real library before and after** (`ScopeSearchBench`, run alone; a debug line in the
  log times each stage of a search): the query's vector about 10 ms (the last queries' vectors are kept), the dense
  side 1 to 36 ms, the words 20 to 80, the facets 2 to 22. The slow parts found were around the search, not in it: the
  results' tree read each book from the database (0.2 to 0.8 s the first time in a tab; from the catalog now, 5 to
  58 ms), and the bar's categories read the commentary links at the first letter typed (1.2 s; at start now).
- **Measure what the reader waits for with the app's own view model** (`ScopeFlowBench`, docs/scope-search-speed:
  `SearchResultViewModel` on the app's engines, the screen's flows collected, a tab and "all" after the search, at a
  reader's pace of 300 ms; `tools/bench.init.gradle` runs it, with a JFR recording on demand). A tab waited 0.9 to
  1.8 s (2026-11-12) though the search itself took 25 to 220 ms: every page's passages by meaning (a second and more
  of the model on 4 CPUs) held a thread of the default dispatcher, none stopped when its page was replaced, and the
  tab's code queued behind them; the JFR profile showed no CPU in it. The passages now run one request at a time
  (`passageWork`) and a closed session's stop between the model's runs (`Refining`, `keepGoing`). A bench that waits
  for each page's bold passages before the next click, or one that closes the engine while they run (SIGSEGV in
  onnxruntime), measures something else.
- **The tabs above the results are views of the list found** (`SessionViews`, `67e79fdd`): a hybrid search lists the
  first lines it finds, so searching a category again gave another list. A category with no line in the list is
  still searched. The tabs picked become the bar's chips, and a repeated search searches in them.
- **The library's order** (`CatalogOrderEngine`, `CatalogOrderSession`, `c7394579`): the books that have lines found
  (from the facets) are read a few at a time in the catalog's order, each group in one session of the words; the
  lines the meaning search alone found stand among them, only those that stand out of the dense side's candidates by
  2 standard deviations or more (`STANDOUT`, `HybridSearchEngine.standingOf`; decided 2026-11-12 after a fixed 10 was
  found wrong, docs/catalog-order); the others are counted in the status line ("ועוד N קרובות פחות").
- **Searches of other apps** reach the feedback packages since `e525a560` (an installed Zayit's and Otzaria's, each
  row with its `source`; Otzaria's with its `scope`, `bookTitle`, `heRef` and no line id). efrul/pardes-semantic's
  `feedback/collect.py` keeps the source, and places Otzaria's votes by book title and reference when they name
  exactly one line.
- A filtered search keeping few vectors (at most `EXACT_LIMIT` and one in `EXACT_SHARE` of the field's) is exact in
  `IndependentSemanticSearch.searchField`: Lucene's filtered graph search is slower there and misses some. Lucene's own
  exact search needs `--add-modules jdk.incubator.vector` for SIMD (3 to 5 times faster); the app's JVM doesn't pass it.
- The results list with the pack is the fused list alone, as Zayit's: the lexical side's first 150 and the dense side's
  150, its total its length (the user's decision, 2026-11-04, after `6a1aa27` had it go on past the candidates). Quoted
  queries and a TOC section are lexical, whole, as in Zayit; a search the dense side answers nothing for is lexical,
  whole (Zayit stops at 150 there). The facets' counts (the tree, "עוד N תוצאות מ...") stay lexical, as in Zayit.
- Java in the cloud container reads Hebrew command-line arguments as `?` (POSIX locale): give a harness its queries in a
  file, and `-Dstdout.encoding=UTF-8` for its output.
- The lexical side throws `TooManyNestedClauses` on some long queries (a 12-word Gemara quote, 5 held-out
  questions): `Cands.kt` and `ExactCands.kt` record it in `errors`; `Eval.kt` stops there.
- Publishing a pack: `package_pack.py` (SeforimLibrary's bundle format, so the app's `BundleManifest` and
  `ExtractUseCase` read it), upload its folder as a private Kaggle dataset, then the owner runs efrul/Pardes's
  `semantic-release.yml` (secret `KAGGLE_API_TOKEN`). Its title and notes are `release_notes.py`'s, which the user reads:
  "קובצי החיפוש לפי משמעות" and "גרסה N", never "חבילה"; after changing them, `semantic-notes.yml` writes them again on a
  pack already released. A cloud session cannot create releases itself ("not permitted
  for this session type"); it can start the workflow that creates one (`gh api -X POST
  repos/efrul/Pardes/actions/workflows/<id>/dispatches -f ref=main -f 'inputs[dataset]=<the dataset>'`), and does so
  only when the user says: so pack 8 went out on 2026-12-08, and its model from pardes-semantic's `models.yml` the same
  way (its `RUN6_PLAN.md`, "לסשן הבא", has both commands and what to check after each). Releases there are always
  `--latest=false` (the Android release is the Latest), and few: Android 0.3.0 to 0.4.1 reads only the 30 newest.
  The app installs a pack itself (Settings › ניהול נתונים, code in
  `features/search/semantic/pack/`): the newest `semantic-<pack>-<library>` release (of its builds, the installed
  library's when there is one: SeforimLibrary keeps a line's id from release to release, its DELTA_UPDATE_WORKFLOW.md, so a
  pack works on every library release and is never refused for another), downloaded or imported from the release's files, unpacked beside the library and swapped in at the next start; while
  none is in use, every start opens the settings on that card, which says how to install one (`SemanticPackPrompt`);
  `docs/SEMANTIC_PLAN.md` has the plan and its state.
- **A pack's small update** (2026-12-01; `PackUpdate`, `package_pack.py --update-from`): a pack that differs from an
  earlier one by files of its model alone, its index the same file for file, also brings
  `pardes-semantic.update-from-<N>.tar.zst`, listed in the manifest's `updates`: its description first
  (`pardes-update.json`), then the model's files that changed. An app that holds pack N downloads it in place of the
  bundle (pack 7 from pack 6: 16 MB of 1.93 GB), stages the model alone, from the model in use and the update over it,
  checks it against the index in use, and swaps the model's folder alone at the next start
  (`PendingSemanticPack.Request.folders`). An update that does not fit is refused, and the whole pack is offered: never
  download 1.9 GB behind a 16 MB offer.
  - To add one to a pack already released: `package_pack.py --verify <pack> --model … --index … --update-from <the
    earlier pack, unpacked as installed>`, upload the pack's folder to its dataset again, and run `semantic-release.yml`
    on the same dataset: it adds the update's file and the manifest to the release and writes the notes again, only
    when the bundle is the one released.
  - Before asking a user to download a pack again, compare it with the one they hold: pack 7 was announced as a 1.9 GB
    download for a 25 MB table, and the user had to ask why.
  - Kaggle unpacks `.zip`, `.tar` and `.tar.gz` uploads, not `.tar.zst`: an update is a `.tar.zst`, as the bundle.
  - The site's `semantic.json` lists only the files whose names start with `pardes-semantic.` (`android-site.yml`,
    which a `workflow_run` runs from `main`'s copy, so a change to it acts only once it is on `main`: the updates are
    listed there since the merge of 2026-12-02). An app that reads the site's list and finds no update's file in it is
    offered the whole pack.
- A pack whose model is past format 1 (the manifest's `modelFormat`, which `package_pack.py` takes from
  `pardes-model.json`) is tagged `semantic-f<format>-<pack>-<library>`. An app from before that format does not take
  such a tag for a pack's (`SemanticPack.parseTag`), so it keeps the newest pack it reads instead of downloading 2 GB it
  would refuse; every app offers the newest pack among those it reads (`OpenModelSpec.NEWEST_FORMAT`). So the app that
  reads a new format is released before the first pack of that format: `semantic-release.yml` takes the first versions
  that read it (`desktop`, `android`), refuses while either has no release, and `release_notes.py` names them in the
  notes, with a credit and a licence for every model the pack started from (the manifest's `bases`).
- **A pack of one model in format 1 goes out under the plain tag whatever its base, and the releases already out read
  it** (pack 8, BEREL_3.0 alone, 2026-12-08). `HfTokenizer` has read every part of BEREL's tokenizer since its first
  version (2026-10-28), and a release's `OpenModelSpec` and installer ask only for format 1, the cleaner's id, and the
  model's id, dimension and files' sha256.
  - **Before writing what a release does with a pack, run that release's code on it.** On 2026-12-07 pardes-semantic's
    plan said, from reading alone, that a Pardes from before pack 6 would download such a pack and refuse it. It was
    wrong. A release's semantic package compiles alone with pardes-semantic's `search-order/harness/OpenPack.kt`, which
    opens a pack's two folders as the app does and searches them (its `eval-pool/results-single.md`, section 7 and
    "לשחזור"): desktop 1.0.11 and the testers' 1.0.12-93 gave the same query vectors and the same 150 lines as `main`.
  - **What such a release lacks is what came after it:** under pack 8, the search without a Hebrew letter left to the
    words (`hebrewOnly`; without it the dense side answers with unrelated lines, first), and the pack's model in the
    conditions page. The credit and the licence travel in the pack itself and in its release's notes.
  - **The session's clone of this repository is shallow:** its history ends at 2026-11-13, where `git log` shows the
    boundary commit as if it had changed every file. Read a file's history from GitHub's API (`gh api -X GET
    repos/efrul/Pardes/commits -f path=<path>`).
  - **A testers' build can come from a branch `main` does not hold:** those of 2026-12-04 were built from one with
    107 commits `main` lacked, which itself lacked 12 of `main`'s, the fix among them, until it was merged into `main`
    on 2026-12-08. Fetch a tag's commit by name (`git fetch --no-tags --depth 1 origin refs/tags/<tag>`), and say
    which line a build comes from before saying what it holds.

## Android (Pardes for Android)

The same model and pack run on Android (`androidApp/`, since 2026-10-28): `androidApp/docs/DEVELOPMENT.md` › Semantic
search and `androidApp/docs/PARITY.md` › Pardes desktop's semantic search; the `zayit-android` skill covers the device.
Since 2026-12-02 Android compiles desktop's semantic files as they are (`syncDesktopSemantic`; the `zayit-android`
skill › Sharing desktop's code), `HybridSearchEngine.kt` and `OpenModelSpec.kt` among them: a change here reaches
Android with no port, so write it with what Android 8 has (no `Path.of`, `Files.readString` or org.json's `keySet()`;
`androidApp/tools/check-shared-api.sh` checks the shared classes against API 26). The one Android variant left is
`pack/SemanticPackInstaller.kt`, which follows desktop's: `androidApp/desktop-mirrors.tsv` names it, and the Android
build stops when desktop's file changes, until the change is brought over. Run the Android unit tests, which are
desktop's.
- ONNX Runtime is 1.22.0 there, the first whose JNI library is 16 KB-aligned too (1.20 and 1.21 align only
  `libonnxruntime.so`), 64-bit only; the model must stay loadable by it.
- Android's regex is ICU: no `Pattern.UNICODE_CHARACTER_CLASS` (it throws). `HfTokenizer` spells out Oniguruma's
  `\w`, `\s` and `\d` for both (`onigClasses`); a new tokenizer pattern class needs the same, and the parity tests run
  on a device (`androidInstrumentedTest`) with this repository's fixtures: `HfTokenizerParityTest` and
  `PassageTableParityTest`, and `BerelTokenizerParityTest` and `BerelPassageTableParityTest` for a model on BEREL alone.

## Running the GPU steps

`kaggle_run.py push train|tune|distill|embed|int8|pool` (token as `KAGGLE_API_TOKEN` or `~/.kaggle/access_token`, user in
`KAGGLE_USERNAME`), then `wait` / `output`; `kaggle kernels logs -f <user>/pardes-semantic-<stage>` shows a running log.
Or `colab.ipynb`. Measure every candidate with `embed_corpus.py --corpus` + `evaluate.py` (`--dense-weights 1,2,3`) on
the same benchmark, and on the real searches with `push pool` (`pardes-semantic/eval-pool/`), before choosing; export the
chosen one with its `--hybrid-dense-weight`.

The runs are planned, with their commands and what each decided, in pardes-semantic's `RUN<n>_PLAN.md`: read the
newest first (`RUN6_PLAN.md`, the week of 2026-12-05: one model on BEREL in 384 dimensions, pack 8, and its "לסשן הבא").
`eval-pool/kernel_spec.py` takes the last `pool.json` out of the pool kernel's script (`kaggle kernels pull`).

Kaggle pitfalls already met:
- The Kaggle account's name never goes into this public repository, its workflows or their logs (it was scrubbed from
  the history on 2026-10-28): name datasets and kernels without their owner (`pardes-semantic-pack-2`, `<user>/…` in
  commands). `semantic-release.yml` takes the owner from the token and masks it, since Kaggle prints it with every file.
- The library is 5,725,672 lines of 3 words or more: its float32 vectors are 8.8 GB; `push int8` makes them 2.2 GB
  before any download. Tokenizing them takes ~40 min on 4 CPUs, twice in `embed_corpus.py` (lengths, then batches).
- A **private** dataset has no whole-dataset download ("Data not available. This dataset may need its archive
  recreated"), only file by file; and Kaggle unpacks every uploaded `.zip`, nested ones too. Give a pack to a user as
  one zip named `<name>.zip.bin` (kept as is), downloaded from the file list, renamed to `.zip`.
- transformers warns of an "incorrect regex pattern" in the model's tokenizer: a false alarm here (52k library lines
  and the benchmark's queries tokenize identically to Dicta's `tokenizer.json`, which the app's queries use).
- **A run stuck in the queue** (every evening of the week of 2026-12-05): a run still queued ten minutes after its
  push, with a GPU place free, mostly never starts, and the same run pushed again starts within a minute. Delete it
  (`kaggle kernels delete -y <user>/<slug>`) and push again (one run took five pushes). Only the status Kaggle reports
  (`kaggle_run.py status`: queued or running) tells a queued run from one that started: a script that pushes a run
  again by itself asks for the status, and only until the run is running. One that took an empty log for a queued run
  deleted a push that, by the quota's count, had been running for 12 minutes. At most two GPU runs, queued ones
  included: a third push is refused.
- **`--quota-cap` sees only the hours already used:** Kaggle reports 0 hours held while runs are going. Before a push,
  add by hand the `--hours` of every run that is running or queued.
- **Asking for a run's status is rate limited** (429 after two hours of asking every three minutes; it answered again
  some hours later): ask every ten minutes at most, and no more once the run is running. `kaggle kernels files
  <user>/<slug> --page-size 200` answers when the status does not, and lists a finished run's output files (nothing
  while it runs). A run's log (`kaggle kernels logs <user>/<slug>`, or the `.log` file of its output) is JSON, a record
  for each line printed; for a run still going the command returned nothing on 2026-12-07, through the 46 minutes of
  a run. Its paths name the account, so mask every print of it, in Python too.
- **`kaggle kernels list --mine` prints the account's display name** (the `author` column), which masking the user
  name does not cover: cut that column, or don't run it.

## Saving the working data

A session's container is reclaimed when the session ends (it was also restarted twice in one night, 2026-11-25), and
the files no repository may hold (the private collection's pairs, the library's text, the lines a miner found) took GPU
and CPU hours to make. Every time a step writes such a file, save it in the account's private Kaggle dataset
`pardes-semantic-work`, with pardes-semantic's `save_work.py`, before going on:

```bash
python save_work.py build/train/<pairs>.jsonl build/train/<pairs>-test.jsonl -m "what they are, for which run"
python save_work.py build/kaggle-output/<kernel>/ranks-*.json --prefix <kernel>- -m "..."   # names that could clash
python save_work.py --list               # what it holds; its MANIFEST.tsv says where each file came from, and when
python save_work.py --restore build/work # every file, in a new container
```

- **What:** new pairs and their kept-out tests, with the `-cands.json` a test is ranked among; what `Mine.kt` found
  and the candidates a reranker read; the reranker's scores; the files a run learns (`--more`) once they have
  negatives; the evaluations' ranks and `test_rank.py`'s `.npz`.
- **Safe already:** each run's own data (the `pardes-semantic-<stage>-data` datasets) and its output (models, ranks)
  stay on Kaggle as long as no later run takes the kernel's name: give every run its own `--as`. What can be fetched
  again (the library's releases, the private collection with the user's token, Sefaria's dump) needs no copy.
- **Never:** a user's data (the feedback's inbox, histories and grades: `save_work.py` refuses them, and they can be
  fetched again from the service), nor the account's name in any file.
- **The private collection of questions and passages** (pardes-semantic's `build_collection_pairs.py`): its owner asked
  that his datasets not be shown publicly (2026-11-25). Its name, its link, its files' names and the names the code
  gives them are in the dataset's `collection-notes.md` only, never in a repository, a commit message, a model's
  `NOTICE` or a release.
- **How it works:** each save uploads every file of the dataset as its next version (Kaggle keeps the earlier ones),
  from `build/work-mirror`; a mirror that a new container lacks is downloaded first, file by file.

## Outside evaluation set: crfh1672/search-queries

[crfh1672/search-queries](https://github.com/crfh1672/search-queries) (as of 2026-11-01; check its branches again)
builds a test set for semantic search over Otzaria's books, to measure Otzaria's smart search against its regular one.
A JSONL record holds a query (`conceptual` or `short`), the correct quote and a near miss from the same book (heading
path, line), `split` and `verified_by_human`; each book pins its otzaria-library `.txt` by commit and SHA-256.
- **Its data:** none on `main`. 422 drafts are on two unmerged PR branches, `add-berakhot-chagiga` and
  `readd-existing-datasets` (`drafts/תלמוד בבלי/<tractate>/`): Berakhot 125, Megillah 106, Moed Katan 105, Chagiga 51,
  Taanit 35. All are `test`, none is human-verified (`verifiers.txt` names no one), and they are probably model-written
  (its `skill/` writes them: its rules, not ours). Questions in today's Hebrew on the Gemara's wording, median 8 words
  (the 36 `short` ones 4, as real searches); a quarter share no word with their quote.
- **Reading it:** it is public, so `add_repo` (read) answers that the proxy serves it. Clone with
  `GIT_LFS_SKIP_SMUDGE=1`, fetch each branch by name, and `git archive origin/<branch> drafts | tar -x` into the
  scratchpad.
- **For measuring only, never for training:** all `test`, unverified, and 422 beside 150k pairs. What it adds is the
  Hebrew → Aramaic bridge in the Bavli (`eval-v1` has 32 Bavli questions with a target), written outside this pipeline.
- **Held out of training by tractate** (2026-11-03): `train-v2/sample_targets.py`'s `OUTSIDE_SET_TRACTATES` (its five
  tractates) are left out whole by `build_chavruta_pairs.py`, `build_dictionary_pairs.py` and
  `train-v2/build_pairs.py --hold-outside` (11 questions). Otherwise its questions leak through Chavruta, whose Hebrew
  explanation of a Gemara line is nearly a question on it. Berakhot is a benchmark book (`build_eval_set.py`) besides.
  - The links' pairs don't read `held_out()` (`build_train_pairs.py` leaves out only the benchmark's books, and `tune`
    reuses the first `--links` of `train`'s file): 2% of them touch these tractates, so every model since the first
    teacher has met some of their lines. Fine for comparing models trained on the same links, not as a locked test.
- **Measuring it: `eval-crfh/`.** Its `*_line` numbers the physical lines of the pinned `.txt` (Sefaria's export), not
  ours: `map_lines.py` finds each quote in our tractate (its daf, then its words as a run, niqqud and tags off: all 844
  found; `lines.tsv`, ids only). `spec.py` writes pool searches whose candidates are the whole tractate (6,974 lines),
  merged into `pool.json` (`--merge`); `measure.py` gives the correct line's place, the near miss before it, and a
  paired McNemar test between models. Dicta's base model already has 365 of 422 in the first ten and 247 first, so
  the first place is the measure (`eval-crfh/results.md`). Over all books, only with graded judging
  (`eval-real/pool.py`, `eval-v1/score_graded.py`). Its near misses are unverified and some answer the question
  (`moedkatan-047`: "האם אבל נוהג ברגל" → "כל שהוא משום אבל — רגל מפסיקו").
- **No license file, and none asked for** (the user's decision, 2026-11-04): its questions stay out of efrul/Pardes.
  Fetch them for every measurement at the two commits `eval-crfh/README.md` pins (`git fetch origin <sha>` works), not
  the branches, so that every run is measured on the same questions; commit only their ids, our line ids and our
  results (as `eval-real` keeps the books' text out).

## Klei Kodesh's data (KitveiHakodesh)

[KleiKodesh/KleiKodeshProject](https://github.com/KleiKodesh/KleiKodeshProject) (AGPL v3) reads the same `seforim.db`.
Its owners allowed Pardes to use its material (2026-11-03); credit it as "Based on Klei Kodesh —
https://kleikodesh.github.io/" and in `TRAINING_PLAN.md`'s licence table. Their Aramaic-Hebrew dictionary is Torat
Emet's: by what Klei Kodesh's developer wrote (2026-11-04), Klei Kodesh received Torat Emet's permission long ago, a
permission given to Klei Kodesh and not said to extend to others, and the user decided to train on it (credit both,
`NOTICE.md`). Anything else they took from elsewhere keeps its source's licence, so check each in their
`sources.json`. `TRAINING_PLAN.md` › שלב 2 has the classification.
- **Reading it:** the GitHub API answers 403 for it here; `git clone --depth 1 --filter=blob:none --sparse` works. The two
  DBs are `KitveiHakodesh/CSharpBackend/KitveiHakodesh.Core/Dictionary/Dictionary.db` (built by the public
  `KleiKodesh/KitveiHakodeshDictionary`: TSVs in `source/`, `sources.json`) and
  `KitveiHakodesh/CSharpBackend/FtsLib-Csharp/SearchExpansion/expansion-routed.db` (built by the private
  `KleiKodesh/SearchExpansion`; its `meta` and `build_meta` tables list sources and licences). No `sqlite3` CLI in the
  container: use Python's `sqlite3` in read-only mode (`file:...?mode=ro`). Read them as data; run none of their scripts.
- **For training:** `build_dictionary_pairs.py --dictionary <a KitveiHakodeshDictionary clone>` (23,293 pairs on
  2026-11-03): their headword index (`source/seforim_headword.tsv`: source, their book id, line index in the book,
  headword; titles in `seforim_headword_book.tsv`; Aruch 8,611, Mikropedia Talmudit 3,907, Metzudat Tzion 20,541, Malbim
  Biur HaMilot 13,549, Machberet Menachem 1,607), their own work over our library's text, and the Aramaic-Hebrew
  dictionary (source_kind 1, 7,605 senses), Torat Emet's `FinalDictionary.txt` (our check, and Klei Kodesh's developer
  on 2026-11-04; their `sources.json` calls it an early Peshita list, yet it shares only 497 headwords and no sense with
  source_kind 11): by the user's decision (2026-11-04) its 13,507 `DICT-ARAMAIC` pairs go into run 3 (`--aramaic 0`
  leaves them out: 9,786 pairs instead of 23,293). A word is swapped for its meaning inside a library line, which stays
  the positive. Every model trained on these pairs carries the credit in `NOTICE.md`.
- **Not for training:** Otzaria's lists (9, 11, and the 1,050 `otzaria-aramaic` bridge rows of
  `expansion-routed.db`) are forbidden. `expansion-routed.db` is word level (folds, inflections, synonyms): query
  expansion, the regular search's session; BHSA in it is CC BY-NC.
