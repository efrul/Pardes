# Notice: the semantic search model

The semantic search model of Pardes is **neodictabert-bilingual-embed** by
[Dicta: The Israel Center for Text Analysis](https://dicta.org.il/),
<https://huggingface.co/dicta-il/neodictabert-bilingual-embed>, used under the
[Creative Commons Attribution 4.0 International licence (CC BY 4.0)](https://creativecommons.org/licenses/by/4.0/).

Models whose base model is **BEREL 3.0** (the `base_model` of their model card, or the `baseModel` of their
`pardes-model.json`), such as the teacher released as `tuned-f65e398`, are derived instead from BEREL 3.0 by
[Dicta: The Israel Center for Text Analysis](https://dicta.org.il/), <https://huggingface.co/dicta-il/BEREL_3.0>, used
under the [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0), whose text travels with them as
`LICENSE-Apache-2.0.txt`. BEREL: Avi Shmidman, Joshua Guedalia, Shaltiel Shmidman, Cheyn Shmuel Shmidman, Eli Handel
and Moshe Koppel, "Introducing BEREL: BERT Embeddings for Rabbinic-Encoded Language", 2022, arXiv:2208.01875. The
Pardes project trained it for search, with mean pooling, on the same pairs as its own models of the same date.

Changes by the Pardes project: when `pardes-model.json` says `"derived": true`, fine-tuned on the library's own texts
(passages its links pair, questions on its lines) and, for a model of fewer dimensions than Dicta's 768, distilled into
it; in every case converted to ONNX (mean pooling and L2 normalisation added to the graph) and its weights quantized to
int8. The vectors of the Pardes semantic index were computed with this model. A passage table that comes with a model
(`passage-table.bin`, named in its `pardes-model.json`) was learnt from that model alone, from its vectors of passages
of the library's lines.

What the Pardes project makes of these models and releases is released under the
[Creative Commons Attribution-NonCommercial 4.0 International licence (CC BY-NC 4.0)](https://creativecommons.org/licenses/by-nc/4.0/),
whose text travels with it as `LICENSE-CC-BY-NC-4.0.txt`: the models it trains (fine-tuned or distilled) and their
conversions to ONNX, a model's passage table, the vectors and the vector index of the library computed with a model,
and the packs that hold them. They may be used, shared and changed for any purpose that is not
commercial, with credit to the Pardes project, <https://github.com/efrul/Pardes>, and with this notice. A model names
the licence it is released under in its `pardes-model.json` (`license`) or in its model card, a pack in its manifest,
and a release in its notes.

Since 2026-12-07 that is the licence of everything the project releases, from pack 8 on. By its decision of
2026-12-08 it is also the licence the project offers its earlier releases under, the models released up to
`tuned-f65e398` and packs 2 to 7, from the day a release's notes say so. Those were first released under CC BY 4.0,
and under the Apache License 2.0 for what is derived from BEREL 3.0: a copy received under one of these keeps it, since
a licence that was given is not taken back. None of this changes the base models' licences: their credits above, and
the Apache License's text, travel with every model derived from them as before. The code that trains and runs the
models stays under Pardes's own licence, the GNU AGPL v3 with Zayit's additional attribution term.

Models trained from run 3 on also learn from pairs made from:
- Klei Kodesh's index of the library's reference works (Sefer HeAruch, Mikropedia Talmudit, Metzudat Tzion), their own
  work, used with its owners' permission. Based on Klei Kodesh — https://kleikodesh.github.io/
- the Aramaic-Hebrew dictionary of the Torat Emet (תורת אמת) software, as Klei Kodesh's dictionary carries it. By what
  Klei Kodesh's developer wrote (2026-11-04), Klei Kodesh received Torat Emet's permission long ago; that permission was
  given to Klei Kodesh.

Models trained from 2026-11-19 on also learn from the searches Pardes's users graded in the app and sent, with their
consent, to improve its search: the results they marked relevant and not relevant, sent without anything that
identifies them. Models trained from 2026-11-23 on also learn from searches those users sent without grading: the
results of these were graded for the project by a language model (Claude, by Anthropic), on the users' scale.

Models trained from 2026-11-24 on also learn from statements of Mikropedia Talmudit's entries, each with the passage of
the library that it cites.

Dicta does not endorse Pardes or this conversion. The model is provided as is, without warranties.

Pardes is based on Zayit by Elie (Elyahou) Gambache, who did not make Pardes and is not responsible for it. Neither
this model nor its index comes from Zayit or uses Zayit's semantic search package.
