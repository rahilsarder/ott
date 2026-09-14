# Android TV Browse (Movies/Series) — Design Spec

**Milestone:** 5 (follows Milestone 4, Player, complete and verified on-device)

## Context

The left nav rail's Movies and Series destinations (`Destination.Movies`/`Destination.Series`, already wired in `MainScaffold.kt`) currently render a placeholder `StubScreen`. This milestone replaces both with a real grid-based browse screen — the first grid UI in the TV app, everything else so far being rail-based (`LazyRow`) or a single detail page. Modeled on the web app's `apps/web/src/projection/BrowseView.tsx`, adapted for D-pad navigation instead of a mouse/sidebar.

## Scope

Full filter parity with web: genre, language, and sort (recent/title/year). Type is locked per-screen (Movies → `MOVIE`, Series → `SERIES`) rather than user-selectable, since that's already decided by which nav item was pressed. Search (`Destination.Search`) stays a stub — explicitly out of scope, a separate future milestone.

## Architecture & data flow

One shared `BrowseScreen(lockedType: TitleType)` composable backing both destinations — mirrors web's `BrowseView` + `lockedType` prop exactly, since the two screens are otherwise identical. `Destination.Movies` passes `"MOVIE"`, `Destination.Series` passes `"SERIES"`.

**New model**, `data/model/BrowseModels.kt`, mirroring `packages/shared/src/browse.ts`:

```kotlin
@Serializable
data class FacetBucket(val value: String, val label: String, val count: Int)

@Serializable
data class BrowseFacets(
    val type: List<FacetBucket> = emptyList(),
    val genre: List<FacetBucket> = emptyList(),
    val language: List<FacetBucket> = emptyList(),
)

@Serializable
data class BrowseResponse(
    val items: List<TitleCard>,
    val nextCursor: String? = null,
    val total: Int,
    val facets: BrowseFacets,
)
```

`TitleCard` and `Genre` are reused as-is from `CatalogModels.kt` — no changes needed there.

**New API call**, added to `ApiService.kt`, hitting the modern cursor-paginated endpoint (not the legacy `catalog/titles` the app currently uses for "More like this" — that stays untouched):

```kotlin
@GET("catalog/browse")
suspend fun browse(
    @Query("type") type: String,
    @Query("genre") genre: String? = null,
    @Query("language") language: String? = null,
    @Query("sort") sort: String = "recent",
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 36,
): BrowseResponse
```

**`BrowseViewModel`**: holds the current filters (`genre: String?`, `language: String?`, `sort: String`) and the accumulated item list in `BrowseUiState.Loaded`. Changing any filter clears the list and refetches from `cursor = null`. `loadMore()` appends using the last response's `nextCursor`, and is a no-op once `nextCursor` is null. Same `Loading`/`Loaded`/`Error` sealed-interface pattern as every other screen, with `Loaded` also carrying the latest `BrowseFacets` so filter menus always reflect what's actually available for the current selection.

## Screen layout & filters

- **Filter bar**: a row of three buttons — Genre, Language, Sort — below the screen title ("Movies"/"Series"). Each shows its current value as a label (e.g. "Genre: Comedy", "Sort: Newest") so the active filter is visible without opening anything. Default label when unset: "Genre: All", "Language: All", "Sort: Newest".
- Pressing a filter button opens a popup list reusing the **exact `NavigableMenu` component built for the Player's Subtitles/Speed menus** (`ui/player/components/PlayerOverlay.kt`) — moved to a shared location (`ui/components/NavigableMenu.kt`) since it's no longer player-specific. Same visuals, same explicit-index Up/Down focus driving (the only pattern proven to work reliably for D-pad list navigation in this app), same Back-to-dismiss. Genre and Language menus list `facets.genre`/`facets.language` from the latest response (each entry "label (count)"); Sort is a fixed 3-item list.
- Selecting a value closes the menu, updates that filter, and triggers a refetch from scratch with a loading state over the grid.
- **Grid**: `LazyVerticalGrid(columns = GridCells.Fixed(5))` of portrait `TitleCard`s, reusing the existing rail card visuals. Pressing Center on a card navigates to Title Detail, matching every other title card in the app.
- **Empty state**: "No titles match these filters" with a focused "Clear filters" button (resets genre/language to null, keeps sort).

## Focus & pagination

- Initial focus lands on the first grid item, via the same `FocusRequester` + `LaunchedEffect(Unit)` pattern used elsewhere (Home hero, Player's Play/Pause). Up from the first row moves to the filter bar.
- **2D grid focus is being verified live as this is built**, not assumed — the Player milestone found that `tv-material3`'s focus-scale animations can break Compose's default directional search even in a simple horizontal row, so the grid needs the same on-device scrutiny before being trusted. If default search proves unreliable here too, the fallback is the same proven fix: explicit index-tracked navigation via a single `onPreviewKeyEvent` at the grid's container level, keyed by `(row, column)` instead of a flat index.
- Pagination auto-loads: a `LaunchedEffect` keyed on the focused/visible item index (via `LazyGridState.layoutInfo`) calls `loadMore()` once the user is within ~2 rows of the end and `nextCursor != null`. No explicit "Load more" tile.

## Error handling

Standard focused-retry error screen (matching `TitleDetailScreen`/`PlayerError`) for a failed browse request — full-screen "Couldn't load titles" + retry button. A failed `loadMore()` (as opposed to the initial load) is silent-fail-with-retry-on-next-scroll rather than replacing the whole screen, so a transient blip mid-scroll doesn't nuke content already on screen.

## Testing

`BrowseViewModelTest` unit tests, following the established `FakeApiService` pattern: initial load success/failure, filter change resets pagination and refetches, `loadMore` appends and stops once `nextCursor` is null, empty-result state. Per the standing gotcha from every prior milestone: adding `browse()` to `ApiService` means **every** existing `FakeApiService` across the test suite (`HomeViewModelTest`, `TitleDetailViewModelTest`, `PlayerViewModelTest`) needs the new override added, not just the new test file's own fake.
