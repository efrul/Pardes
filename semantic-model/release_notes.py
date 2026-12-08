"""The title and notes of a semantic pack's release on GitHub, from the pack's manifest (package_pack.py's
pardes-semantic.tar.zst.manifest.json): semantic-release.yml publishes a new pack with them, and semantic-notes.yml
writes them again on a pack already released, after a change here. The user reads them: they say "the files of the
search by meaning" and their version, never "a pack".

    python release_notes.py pack/pardes-semantic.tar.zst.manifest.json > notes.md
    python release_notes.py --title pack/pardes-semantic.tar.zst.manifest.json
    python release_notes.py --desktop 1.1.0 --android 0.10.0 pack/pardes-semantic.tar.zst.manifest.json > notes.md
    python release_notes.py --trial pack/pardes-semantic.tar.zst.manifest.json > notes.md

A pack whose model is past format 1 (the manifest's modelFormat) is read only by the Pardes that knows the format: its
notes say from which versions, --desktop and --android, and are refused without them. Before those versions are out,
such a pack may be released for a testers' build (--trial): the released apps do not see its tag, and its title and
notes say it is a trial. A pack whose model brings a passage table (the manifest's passageTable) says what it gives,
and a pack that comes as a small update to one who holds an earlier pack (the manifest's updates, package_pack.py
--update-from) says to whom, how small, and how to take it.
The models the pack's model
started from (the manifest's bases, Dicta's neodictabert-bilingual-embed when it names none) are each credited with
their licence, as pardes-model/NOTICE.md credits them. A pack packed from 2026-12-07 on names the licence it is released
under (the manifest's license: CC BY-NC 4.0, for no commercial use), and its notes say it first. A pack that names
none is from before, released under its bases' licences: by the user's decision of 2026-12-08 it is offered under
that licence too, and its notes say so, under which licence it was released before, that its files still name the
earlier one, and that one who received them under it keeps it.
"""

import argparse
import json
import sys

TITLE = "קובצי החיפוש לפי משמעות, גרסה {pack}"
TITLE_TRIAL = "קובצי החיפוש לפי משמעות, גרסה {pack} (ניסיון)"

# The models a pack's model starts from, by their names on the Hub: the name, the licence, its link, and the licence's
# text that travels with the model when the licence asks for a copy (pardes-semantic's pardes_semantic/bases.py)
DICTA = "dicta-il/neodictabert-bilingual-embed"
BASES = {
    DICTA: ("neodictabert-bilingual-embed", "CC BY 4.0", "https://creativecommons.org/licenses/by/4.0/", None),
    "dicta-il/BEREL_3.0": ("BEREL_3.0", "Apache 2.0", "https://www.apache.org/licenses/LICENSE-2.0",
                           "LICENSE-Apache-2.0.txt"),
}

# The licences Pardes releases a pack under, by the manifest's license: the name, its link, and its text in pardes-model
# (pardes-semantic's pardes_semantic/bases.py, OURS)
OWN = {"CC-BY-NC-4.0": ("CC BY-NC 4.0", "https://creativecommons.org/licenses/by-nc/4.0/", "LICENSE-CC-BY-NC-4.0.txt")}
# The licence a pack from before, whose manifest names none, is offered under too, and the day that was decided
# (pardes-semantic's pardes_semantic/bases.py, EARLIER)
OURS = "CC-BY-NC-4.0"
EARLIER = "8 בדצמבר 2026"

NOTES = """\
הקבצים של החיפוש לפי משמעות בפרדס, גרסה {pack}: המודל ואינדקס הווקטורים של כל הספרייה. מורידים אותם פעם אחת, בנפרד מהיישום ומהספרייה, והם מתאימים לכל גרסה של הספרייה. {readers}

**התקנה מתוך פרדס**
בהגדרות › ניהול נתונים › חיפוש לפי משמעות לוחצים **הורדה והתקנה**. פרדס מוריד את הקבצים, בודק אותם, והחיפוש לפי משמעות פועל מההפעלה הבאה.

**בלי חיבור ל־GitHub מתוך פרדס**
מורידים בדפדפן, גם במחשב אחר, רק את שני קובצי ה־zip: `pardes-model.zip` ו־`pardes.vec.lucene.zip`. באותו מסך לוחצים **ייבוא מקבצים…** ובוחרים אחד מהם. שאר הקבצים כאן הם בשביל ההורדה מתוך פרדס.

{updates}**התקנה ידנית**
1. סוגרים את פרדס.
2. מוחקים מתיקיית הספרייה את התיקיות הישנות `pardes-model` ו־`pardes.vec.lucene`, אם יש. מחליפים את שתיהן יחד: מודל ואינדקס מגרסאות שונות לא עובדים זה עם זה.
3. פורסים את שני קובצי ה־zip לתיקיית הספרייה, ליד `seforim.db`. הגדרות › ניהול נתונים › מיקום הספרייה מראה איפה היא.
4. פותחים את פרדס.

**מה יש כאן**
- `pardes-model`: {models} ONNX int8, ‏{dimension} ממדים (`{model}`).
{table}- `pardes.vec.lucene`: אינדקס הווקטורים של הספרייה כולה, {lines} שורות. נבנה על הספרייה מגרסת SeforimLibrary ‏`{library}`, ומתאים גם לגרסאות האחרות שלה.

**רישיון**
{licence} מי שמעביר אותם הלאה מעביר גם את {travels}. דיקטה אינה ממליצה על פרדס.

פרדס מבוסס על [זית](https://github.com/kdroidFilter/Zayit) מאת אליהו גמבש ואינו מטעמו: הוא לא יצר אותו, אינו אחראי לו ואינו נותן לו תמיכה. המודל והאינדקס הם של פרדס, ואינם באים מהחיפוש הסמנטי של זית.
"""

# A pack whose model brings a passage table (the manifest's passageTable, pardes-semantic's highlight_table.py)
TABLE = ("- טבלת קטעים (`passage-table.bin`, בתוך `pardes-model`): בעזרתה ההדגשה לפי משמעות מופיעה יחד עם התוצאות בשורות "
         "שהטבלה בטוחה בהן, והמודל משלים אחריה את שאר השורות. גרסה של פרדס שלא מכירה את הטבלה מתעלמת ממנה.\n")

# A pack that comes as a small update to one who holds an earlier pack (the manifest's updates): only the model's files
# that changed, the index stays the installed one
UPDATE = ("**מי שגרסה {base} של הקבצים כבר מותקנת אצלו**\n"
          "פרדס מוריד רק עדכון קטן, {size}, במקום כל הקבצים: באותו מסך לוחצים **עדכון לגרסה {pack}**. בלי חיבור ל־GitHub "
          "מתוך פרדס מורידים בדפדפן רק את `{file}`, ובוחרים אותו ב**ייבוא מקבצים…**. גרסה של פרדס שעוד לא מכירה עדכונים "
          "קטנים מורידה את כל הקבצים.\n\n")

READERS = "לפרדס למחשב ולפרדס לאנדרואיד 0.6.0 ומעלה."
READERS_FROM = ("לפרדס למחשב {desktop} ומעלה ולפרדס לאנדרואיד {android} ומעלה. גרסה ישנה יותר של פרדס לא קוראת את הקבצים "
                "האלה: מעדכנים קודם את פרדס.")
READERS_TRIAL = ("**גרסת ניסיון:** בינתיים רק גרסת ניסיון של פרדס למחשב קוראת את הקבצים האלה. הגרסאות של פרדס שכבר יצאו "
                 "לא רואות אותם ולא קוראות אותם, וממשיכות עם הגרסה הקודמת של הקבצים.")


def link(base: str) -> str:
    return f"[{BASES[base][0]}](https://huggingface.co/{base})"


def models(bases: list[str]) -> str:
    """What pardes-model holds, by the models it started from."""
    if len(bases) == 1:
        return f"המודל לשאילתות, נגזר מ־{link(bases[0])} של דיקטה, מאומן לספרייה."
    names = " ומ־".join(link(base) for base in bases)
    count = "שני" if len(bases) == 2 else str(len(bases))
    return (f"{count} מודלים לשאילתות, שהווקטורים שלהם מחוברים לווקטור אחד. הם נגזרים מ־{names} של דיקטה, "
            "ומאומנים לספרייה.")


def licence(bases: list[str], own: str | None = None) -> str:
    """The pack's licence: its own ([own], the manifest's license) and then its bases'. A pack that names none is
    from before: the licence it is offered under since EARLIER, and its bases', which it was released under."""
    by = "של דיקטה: המרכז הישראלי לניתוח טקסטים"
    if len(bases) == 1:
        name, title, url, _ = BASES[bases[0]]
        derived = f"המודל נגזר מ־{name} {by}, שמופץ לפי [{title}]({url})."
        before, kept = f"לפי [{title}]({url}), הרישיון של המודל שממנו המודל נגזר", "הרישיון ההוא מחזיק בהם לפיו"
    else:
        each = " ומ־".join(f"{BASES[base][0]} (לפי [{BASES[base][1]}]({BASES[base][2]}))" for base in bases)
        derived = f"המודל נגזר מ־{each}, שניהם {by}." if len(bases) == 2 else f"המודל נגזר מ־{each}, כולם {by}."
        before, kept = "לפי הרישיונות של המודלים שמהם המודל נגזר", "הרישיונות ההם מחזיק בהם לפיהם"
    may = "מותר להשתמש בהם, לשתף אותם ולשנות אותם, עם קרדיט לפרדס, לכל שימוש שאינו מסחרי"
    if own:
        title, url, _ = OWN[own]
        return f"הקבצים האלה מופצים לפי [{title}]({url}): {may}. {derived}"
    title, url, _ = OWN[OURS]
    return (f"בהחלטת פרדס מ־{EARLIER}, גם הקבצים האלה מופצים מכאן לפי [{title}]({url}): {may}. לפני כן הם הופצו כאן "
            f"{before}, וכך עוד כתוב בקבצים עצמם (`pardes-model/NOTICE.md`, `pardes-model/pardes-model.json`). מי "
            f"שקיבל אותם לפי {kept}. {derived}")


def travels(bases: list[str], own: str | None = None) -> str:
    """What goes on with the files: the notice and the licences' texts in pardes-model, and for a pack from before,
    which holds no text of the licence it is offered under now, the licence's name and link."""
    names = ["NOTICE.md"] + ([OWN[own][2]] if own else []) + [BASES[base][3] for base in bases if BASES[base][3]]
    files = " ואת ".join(f"`pardes-model/{name}`" for name in names)
    return files if own else f"{files}, ומציין את הרישיון שלמעלה עם הקישור אליו"


def megabytes(size: int) -> str:
    return f"{max(1, round(size / 1e6))}MB"


def updates(manifest: dict) -> str:
    """How one who holds an earlier pack takes this one, for each update the manifest lists."""
    return "".join(UPDATE.format(base=update["from"], size=megabytes(update["size"]), pack=manifest["pack"],
                                 file=update["file"]) for update in manifest.get("updates", []))


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("manifest", help="the pack's pardes-semantic.tar.zst.manifest.json")
    ap.add_argument("--title", action="store_true", help="the release's title instead of its notes")
    ap.add_argument("--desktop", default="", help="the first Pardes for desktop that reads a pack past format 1")
    ap.add_argument("--android", default="", help="the first Pardes for Android that reads a pack past format 1")
    ap.add_argument("--trial", action="store_true", help="a pack past format 1 released for a testers' build")
    args = ap.parse_args()
    with open(args.manifest, encoding="utf-8") as f:
        manifest = json.load(f)
    past = manifest.get("modelFormat", 1) > 1
    if args.trial and not past:
        sys.exit("A pack of format 1 is offered to every Pardes: it cannot be a trial")
    if args.title:
        print((TITLE_TRIAL if args.trial else TITLE).format(pack=manifest["pack"]))
        return
    bases = manifest.get("bases") or [DICTA]
    unknown = [base for base in bases if base not in BASES]
    if unknown:
        sys.exit(f"No credit here for {', '.join(unknown)}: BASES first")
    own = manifest.get("license")
    if own and own not in OWN:
        sys.exit(f"No licence here for {own}: OWN first")
    readers = READERS
    if args.trial:
        readers = READERS_TRIAL
    elif past:
        if not args.desktop or not args.android:
            sys.exit("A pack past format 1: say from which Pardes it is read, --desktop and --android")
        readers = READERS_FROM.format(desktop=args.desktop, android=args.android)
    values = {"pack": manifest["pack"], "model": manifest["model"], "dimension": manifest["dimension"],
              "library": manifest["library"], "lines": f"{manifest['lines']:,}", "readers": readers,
              "models": models(bases), "licence": licence(bases, own), "travels": travels(bases, own),
              "table": TABLE if manifest.get("passageTable") else "", "updates": updates(manifest)}
    print(NOTES.format(**values), end="")


if __name__ == "__main__":
    main()
