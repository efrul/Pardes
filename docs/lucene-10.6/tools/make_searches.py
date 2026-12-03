"""The trial's searches (searches.tsv, as LuceneAB.kt reads it), from evaluation sets already public.

    python3 make_searches.py PARDES_SEMANTIC_DIR searches.tsv

830 searches: eval-100's 100, eval-v1's 308 and eval-real's 155 (efrul/pardes-semantic) and fusion-compare's 157 source
searches, each in the app's own scope (kind auto); then some of them again over all books (eval-100's first 40), in the
Talmud (category 13: eval-v1's first 20 of the Talmud, 10 of them in Berakhot, book 103) and in halacha (eval-100's
group A: 20 in category 44, 10 in category 62, 10 in book 3243). Only queries and ids: no text of the library.
"""

import csv
import os
import sys


def rows(path):
    with open(path, encoding="utf-8") as f:
        return list(csv.DictReader(f, delimiter="\t"))


def main():
    semantic, out_path = sys.argv[1], sys.argv[2]
    here = os.path.dirname(os.path.abspath(__file__))
    e100 = rows(os.path.join(semantic, "eval-100", "queries.tsv"))
    v1 = rows(os.path.join(semantic, "eval-v1", "queries.tsv"))
    real = rows(os.path.join(semantic, "eval-real", "queries.tsv"))
    src = rows(os.path.join(here, "..", "..", "fusion-compare", "source_test", "queries.tsv"))
    out = []

    def add(search_id, query, kind, scope=""):
        query = " ".join(query.split())
        if query:
            out.append((search_id, query, kind, scope, "0"))

    for r in e100:
        add(f"e100-{r['id']}", r["query"], "auto")
    for r in v1:
        add(f"v1-{r['id']}", r["query"], "auto")
    for r in real:
        add(f"real-{r['id']}", r["query"], "auto")
    for r in src:
        add(f"src-{r['id']}", r["query"], "auto")
    for r in e100[:40]:
        add(f"all-e100-{r['id']}", r["query"], "all")
    talmud = [r for r in v1 if "talmud" in r["family"] or "bavli" in r["family"]][:20]
    for r in talmud:
        add(f"cat13-{r['id']}", r["query"], "cat", "13")
    for r in talmud[:10]:
        add(f"book103-{r['id']}", r["query"], "book", "103")
    halacha = [r for r in e100 if r["group"] == "A"][:20]
    for r in halacha:
        add(f"cat44-e100-{r['id']}", r["query"], "cat", "44")
    for r in halacha[:10]:
        add(f"cat62-e100-{r['id']}", r["query"], "cat", "62")
    for r in halacha[:10]:
        add(f"book3243-e100-{r['id']}", r["query"], "book", "3243")
    with open(out_path, "w", encoding="utf-8") as f:
        f.write("id\tquery\tkind\tscopeId\text\n")
        for row in out:
            f.write("\t".join(row) + "\n")
    print(f"{len(out)} searches in {out_path}")


if __name__ == "__main__":
    main()
