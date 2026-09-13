# Android TV — Home screen and navigation (Milestone 2)

## Context

`apps/tv` currently contains Milestone 1 only: device-pairing QR sign-in and the
profile picker. There is no catalog data layer and no screen past profile
selection — `NavGraph.kt:30` passes `onProfileSelected = { /* M2: navigate into
Home once it exists */ }`, an empty callback, so selecting a profile is a
deliberate dead end.

This milestone builds the Home screen and the navigation shell around it,
modelled on `apps/web`'s home page. It is the first of four screens the TV app
needs (Home → Title Detail → Player → Live TV); the other three are separate
specs.

Verified on a real device during design: the app runs on a Xiaomi Mi Box 3
(Android 9), reaches the dev API over the LAN, and completes pairing and profile
selection end to end.

## Decisions taken

| Decision | Choice | Why |
| --- | --- | --- |
| Build order | Home first | Everything else navigates *from* Home |
| Navigation | Left rail, expands on focus | Idiomatic for D-pad; scales to more destinations |
| Drawer type | Modal (overlays content) | Standard reflows content mid-navigation — disorienting when navigating by position |
| Hero | Static backdrop | YouTube playback is not available on Android TV (see below) |
| Scope boundary | Home real, everything else navigable stubs | Nothing swallows a keypress; stubs are replaced one-for-one later |

### Why the hero is static

The web hero autoplays a trailer via the YouTube IFrame API using
`trailerYoutubeId`. That path does not exist on Android TV — the YouTube Android
Player API has been deprecated and access-restricted for years, and ExoPlayer
cannot legitimately play YouTube content.

The alternative considered was autoplaying the title's own Flussonic stream as a
preview (as Netflix does). Rejected for this milestone: the data model has no
separate preview clip, so it would mean playing the real feature, which requires
minting a playback token on the Home screen and pulls all of Player's complexity
forward. `HeroSection` is therefore built as a self-contained composable so a
preview can be added later as an addition rather than a rewrite.

## Architecture

### Navigation gate

`SessionRepository` already tracks and persists the active profile
(`tokenStore.activeProfileId`, restored on boot via `restoreActiveProfile()`),
so the gate is a four-way branch on session state:

```
!ready          → LoadingScreen
user == null    → PairingScreen
profile == null → ProfilePickerScreen
else            → MainScaffold
```

`ProfilePickerScreen`'s `onProfileSelected` parameter is **removed**, not
filled in. `ProfilePickerViewModel.select()` already calls
`session.selectProfile()`, which updates `SessionState.profile`; the
recomposition alone moves the user into the app. No navigation call is needed,
and adding one would introduce a second source of truth.

The gate stays a `when` expression. Only the signed-in branch gets a `NavHost`.

### Navigation shell

`MainScaffold` wraps `androidx.tv.material3.ModalNavigationDrawer` around a
`NavHost`. Destinations mirror the web nav, with the profile avatar last:

| Route | State |
| --- | --- |
| `home` | Real |
| `live` | Stub |
| `movies` | Stub |
| `series` | Stub |
| `search` | Stub |
| `title/{slug}` | Stub (name + backdrop) |

The profile avatar sits below the destinations in the rail. In this milestone it
is focusable but inert — profile switching and sign-out belong to a later
settings pass. It is included now so the rail's final layout does not change
when those land.

`home` is the start destination, so BACK from a stub returns to Home and BACK at
Home exits the app. BACK deliberately does not return to the profile picker —
switching profiles is a settings action, not a back action.

### Data layer

`GET /home` returns the entire screen in one call — `{ billboard, rails[] }`,
each rail carrying `titles`, `continueItems`, or `channels` depending on `kind`.
No other endpoint is needed.

- `data/model/CatalogModels.kt` — `TitleCard`, `Genre`, `ContinueItem`,
  `Channel`, `Rail`, `HomeResponse`, mirroring `packages/shared/src/rails.ts`
  and `catalog.ts`. Every optional field gets a Kotlin default so a missing key
  does not throw at deserialization.
- `ApiService` — one added method: `@GET("home") suspend fun home(): HomeResponse`
- `data/catalog/CatalogRepository.kt` — `safeCall(json) { api.home() }`, same
  shape as `SessionRepository`.

Auth needs no work: `AuthInterceptor` and `TokenAuthenticator` already attach
and refresh tokens at the OkHttp layer.

### UI layer

`HomeViewModel` follows `ProfilePickerViewModel` exactly — a sealed
`HomeUiState` of `Loading` / `Loaded` / `Error`, `init { load() }`, and a public
`load()` reused for retry.

`HomeScreen` composes `HeroSection` above a `TvLazyColumn` of rails. Card type
is keyed off `rail.kind`:

- `continue` → card with a brass progress bar, matching the web treatment
- `live` → channel card
- everything else → poster card

Split into focused files rather than one large screen file: `HeroSection.kt`,
`RailRow.kt`, `PosterCard.kt`, `ContinueCard.kt`, `ChannelCard.kt`.

`HeroSection` renders the backdrop through Coil, the `logoUrl` image when
present and the name otherwise, a metadata row (rating · year · duration or
season count · genres), and Play / More Info actions.

Both hero actions and every rail card navigate to the same place this milestone:
the `title/{slug}` stub. Play cannot do anything else until Player exists, and
routing it anywhere else now would mean building a throwaway path. When Title
Detail and Player land, Play re-targets the player and More Info keeps the
detail route.

### Focus behaviour

This is what separates a working TV app from a broken one:

- The first card of the first rail takes focus on load, via `FocusRequester`.
- A focused card scales to roughly 1.08 with a brass border, mirroring the web's
  hover treatment.
- The column scrolls vertically to keep the focused rail visible; rows scroll
  horizontally as focus moves along them.
- Returning to Home from a stub restores the previously focused card.

### States

- **Loading** — skeleton rails (flat grey blocks), not a spinner, matching the
  web title page's approach.
- **Error** — centred message plus a Try again button that **explicitly requests
  focus on appear**. The pairing error screen already shipped this bug: the
  button renders but never receives focus, so a D-pad press does nothing and the
  screen is unrecoverable. Designed out here rather than repeated.
- **Empty** — a real message, never a blank screen.

## Testing

- `HomeViewModel` state transitions (loading → loaded, loading → error, retry)
  get unit tests against a fake repository. `junit` and
  `kotlinx-coroutines-test` are already declared; the module currently has zero
  tests, so this establishes the pattern.
- Focus behaviour, layout, and rail scrolling are verified on the Mi Box through
  `scrcpy`. No automated coverage is claimed for these.

## Dependencies

None added. `navigation-compose`, `coil-compose`, `tv-material`, and
`tv-foundation` are already declared in `app/build.gradle.kts`.

## Out of scope

Title Detail beyond a stub, Player, Live guide, Search, My List, Person, hero
preview playback, rail pagination, and offline caching.
