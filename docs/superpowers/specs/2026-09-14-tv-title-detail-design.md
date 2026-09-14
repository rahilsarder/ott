# Android TV Title Detail — Design Spec

**Milestone:** 3 (follows Milestone 2, Home + Navigation, complete and verified on-device)

## Context

`apps/tv`'s nav shell (`MainScaffold.kt`) already routes `title/{slug}` to `TitleStubScreen`, which just renders the slug and "Coming soon". Every poster card, continue-watching card, channel card, and the Home hero's "More info" button already navigate there — this milestone replaces the stub with a real screen, modeled on the web app's `apps/web/src/app/title/[slug]/page.tsx`.

No Player screen exists yet (Media3 is an unused dependency, reserved for its own future milestone). This milestone introduces a minimal `PlayerStub` so Play buttons — on Home's hero, on Title Detail, and on individual episodes — have somewhere real to go and the resume-resolution logic can be proven end-to-end, without building actual playback.

## Scope

Full parity with the web page's sections: hero (no autoplay trailer — same static-hero precedent as Home), cast, crew, seasons/episodes for series, watchlist toggle, and a "more like this" rail. Person cards (cast/crew) are **display-only** — no person-detail screen exists in this app, so they are not focusable/clickable.

## Data flow

**New API calls**, added to `ApiService.kt` (existing file — no other endpoints exist there for catalog/watchlist today):

```kotlin
@GET("catalog/titles/{slug}")
suspend fun titleDetail(@Path("slug") slug: String): TitleDetail

@GET("catalog/titles")
suspend fun browseByGenre(
    @Query("genre") genre: String,
    @Query("perPage") perPage: Int = 12,
): Paginated<TitleCard>

@POST("watchlist")
suspend fun addToWatchlist(@Body body: WatchlistRequest): Response<Unit>

@DELETE("watchlist/{titleId}")
suspend fun removeFromWatchlist(@Path("titleId") titleId: String): Response<Unit>
```

`browseByGenre`/`addToWatchlist`/`removeFromWatchlist` return shapes are confirmed from the live API: `GET catalog/titles` returns `Paginated<TitleCard>` (`{items, page, perPage, total, totalPages}`), not a bare array; `POST`/`DELETE /watchlist` both return `204 No Content`. The watchlist endpoints require a profile-selected access token (the API reads `pid` off the JWT via `@CurrentProfileId()`, throwing 400 if absent) — the TV app already only reaches any screen that can call these after profile selection, via the existing `AuthInterceptor`, so no new auth plumbing is needed.

**New models**, in a new file `data/model/TitleDetailModels.kt` (kept separate from the growing `CatalogModels.kt`), mirroring `packages/shared/src/catalog.ts` and `tmdb.ts` verbatim:

```kotlin
@Serializable
data class SeasonSummary(val id: String, val number: Int, val name: String, val episodes: List<EpisodeSummary>)

@Serializable
data class EpisodeSummary(
    val id: String, val number: Int, val name: String, val synopsis: String,
    val stillUrl: String? = null, val durationSec: Int? = null,
    val progressSec: Int? = null, val playable: Boolean = false,
)

@Serializable
data class CreditSummary(
    val personId: String, val tmdbId: Int, val name: String,
    val role: String, val profileUrl: String? = null, val kind: String,
)

@Serializable
data class Resume(val kind: String, val id: String, val positionSec: Int, val label: String)

@Serializable
data class TitleDetail(
    val id: String, val type: String, val slug: String, val name: String,
    val year: Int? = null, val rating: String? = null, val durationSec: Int? = null,
    val posterUrl: String? = null, val backdropUrl: String? = null, val logoUrl: String? = null,
    val synopsis: String = "", val genres: List<Genre> = emptyList(),
    val isPublished: Boolean = false, val trailerYoutubeId: String? = null, val streamPath: String? = null,
    val seasons: List<SeasonSummary> = emptyList(), val inWatchlist: Boolean = false,
    val resume: Resume? = null,
    val cast: List<CreditSummary> = emptyList(), val crew: List<CreditSummary> = emptyList(),
)

@Serializable
data class Paginated<T>(val items: List<T>, val page: Int, val perPage: Int, val total: Int, val totalPages: Int)

@Serializable
data class WatchlistRequest(val titleId: String)
```

**`TitleDetailViewModel`** (new, Hilt), same shape as `HomeViewModel`:

```kotlin
sealed interface TitleDetailUiState {
    data object Loading : TitleDetailUiState
    data class Loaded(val detail: TitleDetail, val moreLikeThis: List<TitleCard>, val inWatchlist: Boolean) : TitleDetailUiState
    data class Error(val message: String) : TitleDetailUiState
}
```

Reads `slug` from `SavedStateHandle` (standard Hilt+Navigation pattern — the nav graph already puts `slug` in the back stack entry's arguments). `load()` fetches `titleDetail(slug)`, then — if `detail.genres` is non-empty — fetches `browseByGenre(detail.genres.first().slug)`, filters out the title itself, caps at 8 (matching web's `MoreLikeThis`). `toggleWatchlist()` optimistically flips the `inWatchlist` state in `Loaded`, fires the add/remove call, and reverts on failure.

## Screen layout

Same top-to-bottom `LazyColumn`-of-sections pattern as `HomeScreen`, in a new `TitleDetailScreen.kt`:

1. **Hero** (new `TitleDetailHero` component, `heightIn(min = 360.dp)` + `matchParentSize()` backdrop layers, `NavRailContentInset` leading padding — all reused verbatim from Home's `HeroSection` fixes). Shows backdrop, logo/name, facts row (rating · year · duration for movies, or rating · year · season/episode count for series · genres), 3-line synopsis, and a button row: **Play** (only rendered if `detail.resume != null`) + **Watchlist toggle** (icon + "+ Watchlist" / "✓ In List", always shown). Initial focus on Play if present, else on the watchlist toggle.

   `TitleDetailScreen` also reuses Home's scroll-pin fix: the hero's focused button reports its focus state up, and the screen's `LazyColumn` is held at scroll position zero for as long as that button holds focus. The root cause there (Compose's own "scroll the focused node into view" firing on a delay tied to the *window* gaining focus, not to this composable's own lifecycle) isn't proven to be scoped only to cold app launch — Detail can plausibly be the first screen focused after an activity resume too — so the same defense applies here rather than assuming it's a Home-only concern.
2. **Episodes** (series only — `if (detail.seasons.isNotEmpty())`): a horizontal row of season selector buttons (`SeasonSelector.kt`, simple `Button`-styled toggles, selected season highlighted) above a `LazyRow` of `EpisodeCard`s (`components/EpisodeCard.kt` — still image, name, duration, a progress bar reusing `ContinueCard`'s brass-fill pattern when `progressSec` is present) for the currently-selected season (`remember { mutableStateOf(detail.seasons.first().id) }`). Clicking an episode navigates to `watch/episode/{episodeId}` directly — independent of the hero's `resume`-driven Play button.
3. **Cast rail** (`if (detail.cast.isNotEmpty())`): horizontal `LazyRow` of new `PersonCard.kt` (profile image circle, name, role) — not focusable/clickable, rendered as plain (non-interactive) composables since there's nothing to navigate to.
4. **Crew rail** (`if (detail.crew.isNotEmpty())`): same `PersonCard`, separate rail.
5. **More like this** (`if (moreLikeThis.isNotEmpty())`): horizontal `LazyRow` reusing the existing `PosterCard` component; clicking navigates to `title/{slug}` for that title (chains through Detail → Detail, standard back-stack, no `popUpTo`).

**`TitleDetailSkeleton.kt`** (new) mirrors `HomeSkeleton`'s flat-block placeholder style, shaped like hero + one rail.

**`TitleDetailError`**: same focused-retry pattern as `HomeScreen`'s private `HomeError`.

## Play routing (Home + Detail + episodes)

- **Home hero Play** (`HomeScreen.kt` change): branches on `billboard.type`. `"MOVIE"` → navigate `watch/movie/{billboard.id}` directly (no Detail fetch — matches the web page exactly, which uses only fields already on the billboard card). `"SERIES"` → navigate `title/{slug}` (same destination as "More info"), since only the full `TitleDetail.resume` knows which episode to resume. Home's `HeroSection` component itself is unchanged — this is purely a change to the `onPlay` lambda HomeScreen passes in.
- **Title Detail's own Play button**: uses `detail.resume` directly — `resume.kind` is already `"movie"` or `"episode"`, so navigate `watch/{resume.kind}/{resume.id}`. Hidden entirely when `resume == null` (nothing playable).
- **Episode cards**: always navigate `watch/episode/{episode.id}` directly on click, regardless of resume state.
- **`PlayerStub`** (new, minimal — `ui/player/PlayerStubScreen.kt`): new route `watch/{kind}/{id}`, added to `MainScaffold.kt`'s `AppNavHost` alongside the existing routes. Renders `kind` and `id` (e.g., "Would play movie tt0110912") the same way `TitleStubScreen` renders a slug today — a real player is its own future milestone.

## Navigation wiring changes

- `MainScaffold.kt`: `composable(TITLE_ROUTE) { ... }` now renders `TitleDetailScreen` instead of `TitleStubScreen`; add `composable("watch/{kind}/{id}") { ... }` rendering `PlayerStubScreen`.
- `HomeScreen.kt`: gains an `onWatch: (kind: String, id: String) -> Unit` parameter (passed down from `MainScaffold`, navigating to the new watch route), used only by the hero's movie-Play branch.
- `TitleDetailScreen.kt`: takes `onWatch: (kind: String, id: String) -> Unit` and `onTitleClick: (String) -> Unit` (for more-like-this), both wired the same way at the `MainScaffold` call site.

## Focus & interaction

- Initial focus on Play (or Watchlist toggle if no Play). D-pad down moves through sections top to bottom — episodes → cast → crew → more-like-this — each section's own `LazyRow` handling left/right, identical to Home's rails.
- Back navigation is plain back-stack (no `popUpTo`) everywhere in this milestone, including `PlayerStub`.
- New card components (`EpisodeCard`, `PersonCard`) follow the established visual language from `ui/home/components/`: focus-scale animation via `animateFloatAsState`, brass border on focus, same `Night`/`Bone`/`Ash` color tokens.

## Testing

Unit tests for `TitleDetailViewModel` (`Loading → Loaded`/`Error` transitions, the second more-like-this fetch, watchlist optimistic-update-then-rollback-on-failure), using the same `MainDispatcherRule` pattern as `HomeViewModelTest`. No Compose UI tests — real-device verification on the Mi Box, matching how Milestone 2 was validated throughout.

## Deviations from a literal web port

- No autoplay YouTube trailer (already the established precedent from Home's hero — no Android TV equivalent).
- Cast/crew rows are not clickable (no person-detail screen exists in this app).
- No sticky mobile resume bar (that's a mobile-web-only affordance; TV's hero Play button already serves the same purpose, always on screen).
- No client-side localStorage progress fallback for anonymous viewers (web does this for anonymous episode progress; the TV app requires a signed-in, profile-selected session to reach any screen at all, so server-side `progressSec` is always authoritative).
