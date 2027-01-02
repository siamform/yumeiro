# :core-source-model

Responsibility: the pure-Kotlin model of reading sources (no Android). Restructure P2-26c, moved unchanged from `:app`
(the sources contract in the rebuild's features/sources.md, step 1), same package, so no caller changed an import.

- `MangaModels.kt` (package `dev.asfakul.yumeiro.sources.manga`): `MangaItem`, `MangaListPage`, `MangaDetails`,
  `MangaChapter`, `MangaPageRef`, `MangaImage`, and `MangaWeb.join` (a title's web address from the source's address).
  Split out of `MangaProvider.kt` in P2-26b; the `MangaProvider` interface stays in `:app` because it names the Mihon
  `FilterList` (in `:app`) and androidx `PreferenceScreen` (rebuild ERR-014).
- `MangaChapterOrder`: a chapter's number from its name, and the reading order. It compiles patterns when it loads, so it
  stays in `:app`'s `SourcesPatternHolders` with its `-keepnames` line (app/proguard-pattern-holders.pro).
- `MangaChapterNav`: the previous / next chapter and the chapters after the current one.
- `MangaPagePlan`: how a page image is sampled and cut into bands within a memory budget.

Next (P2-26d): the novel set (`NovelModels`, `NovelBackend`) and `MiniYaml`, with kotlinx-serialization-json.

Dependencies: none (Kotlin stdlib). Tests: JUnit 4 (`MangaChapterNavTest`, `MangaPagePlanTest`, moved from `:app`).
