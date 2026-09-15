# TV Profiles Section + Watchlist Nav Item — Design

## Context

The TV app's (`apps/tv`) left nav rail has five real destinations (Home, Movies, Series, Search — Live is a stub) plus an inert "Profile" row at the bottom, present only for layout stability (see `MainScaffold.kt`'s comment: "profile switching and sign-out belong to a later settings pass"). There is also no way, once inside the app, to see the saved/watchlisted titles a viewer has added from Title Detail — `ApiService` has `addToWatchlist`/`removeFromWatchlist` but no way to list them.

This design wires up both gaps: a minimal Profiles section (switch profile, sign out — no create/edit/delete, confirmed with the user) and a new Watchlist nav destination.

## Profiles section

- `Destination.Profile` becomes a real enum entry (route `"profile"`, `Icons.Filled.Person`), rendered by the same `Destination.entries.forEach` loop in `NavRail` as every other destination. The hardcoded, special-cased `NavigationDrawerItem` block for "Profile" at the bottom of `NavRail` is deleted — the loop already provides selection-highlighting and close-on-click for free, which that block had to reimplement by hand.
- New `ui/profiles/ProfileScreen.kt` + `ProfileViewModel`. Shows the current profile (avatar circle + initial, reusing the same rendering `ProfilePickerScreen.ProfileTile`/`avatarColor` already does) and two actions:
  - **Switch Profile** → `SessionRepository.clearProfile()` (new method: sets `SessionState.profile = null`, keeping `user` and tokens intact — distinct from `signOut()`, which clears everything). `OttNavGraph`'s root gate already renders `ProfilePickerScreen` whenever `profile == null`, so no navigation call is needed from the button itself.
  - **Sign Out** → the already-fully-implemented `SessionRepository.signOut()`.
- `ProfileViewModel` reads the current profile from `SessionRepository.state` (a `StateFlow`), so it updates live if the profile ever changes without needing a reload.

## Watchlist nav item

- `Destination.Watchlist` (route `"watchlist"`, `Icons.Filled.Bookmark`), positioned after Series and before Search.
- `ApiService` gains `@GET("watchlist") suspend fun watchlist(): List<TitleCard>` — the API (`GET /watchlist`) and web app already support this; TV only has add/remove today. All four `FakeApiService` test doubles (`BrowseViewModelTest`, `HomeViewModelTest`, `TitleDetailViewModelTest`, `PlayerViewModelTest`) need a `TODO("unused")` stub added, same as every prior new `ApiService` method this project has added.
- New `ui/watchlist/WatchlistScreen.kt` + `WatchlistViewModel`. States: `Loading`, `Loaded(titles: List<TitleCard>)` (empty list renders "Nothing saved yet."), `Error(message)`. Loads once on entry via `viewModel.load()` in a `LaunchedEffect(Unit)`, same pattern as `BrowseViewModel`/`TitleDetailViewModel`.
- Reuses a shared grid rather than duplicating one: `SearchResultsGrid.kt` (`ui/search/components/`) is moved and renamed to `ui/components/TitleGrid.kt` — its existing shape (flat `List<TitleCard>`, non-paginated `LazyVerticalGrid`, 3 columns, `PosterCard` per item, no forced initial focus) is exactly what Watchlist also needs, and the plan that introduced `SearchResultsGrid` was explicit that it exists as a separate thing *from* `BrowseGrid` only because Search's needs (no pagination, no forced initial focus) differ from Browse's — Watchlist's needs are identical to Search's, so this is the one place reuse is the right call rather than a third near-duplicate grid. `SearchScreen.kt` updates its import accordingly; no behavior change there.

## Files

- Modify: `Destinations.kt`, `MainScaffold.kt`, `SessionRepository.kt`, `ApiService.kt`, `SearchScreen.kt` (import only), the 4 `FakeApiService` test doubles
- Create: `ui/profiles/ProfileScreen.kt`, `ui/profiles/ProfileViewModel.kt`, `ui/watchlist/WatchlistScreen.kt`, `ui/watchlist/WatchlistViewModel.kt`, `ui/components/TitleGrid.kt`
- Delete: `ui/search/components/SearchResultsGrid.kt` (moved)
- Tests: `ProfileViewModelTest`, `WatchlistViewModelTest`, following the existing `SearchViewModelTest`/`BrowseViewModelTest` shape (local `FakeApiService`, `MainDispatcherRule`, `runTest`/`advanceUntilIdle`)

## Out of scope (confirmed with user)

- Create/edit/delete profile, avatar picker, kids-mode toggle.
- Showing the active profile's avatar/name in the collapsed rail itself.
- Any change to `apps/web` or `apps/api` — both already support everything this needs.
