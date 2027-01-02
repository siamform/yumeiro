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

- `NovelModels.kt` (P2-26d, package `dev.asfakul.yumeiro.sources.novel`): `NovelPlugin` (saved in `plugins.json` with
  `toJson` / `from`, so its keys never change), `NovelItem`, `NovelChapter`, `NovelDetails`, and `NovelParse` (LNReader
  answers to the models, reading order).
- `NovelBackend.kt` (P2-26d): the `NovelBackend` interface every non-LNReader novel format implements in `:app`, and
  `NovelBackends` (the format names saved with each plugin, and `asHtml`). It compiles a pattern when it loads, so it
  stays in `SourcesPatternHolders` with its `-keepnames` line.
- `MiniYaml.kt` (P2-26a split it out of `MiruIndex.kt`, P2-26d moved it; package `dev.asfakul.yumeiro.sources.ecosystem`):
  the small YAML reader for MiruTime repo indexes, answering kotlinx-serialization-json elements.

Not here (they name `:app` types; rebuild features/sources.md): the `MangaProvider` interface, `DiscoverFilter`,
`RepoFormats`, `MiruIndexParser`, `HistoryRules`, the manga reader controls and the `MangaTl*` group.

Dependencies: kotlinx-serialization-json (api, P2-26d). Tests: JUnit 4 (`MangaChapterNavTest`, `MangaPagePlanTest`, moved from `:app`).
