# TV app polish — steady Home rails, faster scrubbing, shorter language list, resolution badge

**Date:** 2026-12-17 · **Scope:** `apps/tv` only (no API, web or schema changes)

## Why

Four issues the owner saw on the Android TV app:

1. Scrolling a Home rail sideways makes the whole screen shake. It was first noticed on 4K TVs.
2. Getting to a point in a film is slow. The player only has ±10 s buttons.
3. The Movies/Series language filter is far too long: 55 languages for Movies and 28 for Series, most with only a handful of titles.
4. Viewers can't see a movie's resolution before pressing Play.

## What was found (investigation on the Mi Box, 192.168.10.180, 1920×1080)

- **The shake is real, and it isn't limited to 4K.** A frame-by-frame recording showed that every Right press in a Home rail moves the rails below it about 16 px up and back within about 300 ms.
  - **Cause:** each card zooms on focus with `Modifier.scale` (a graphics layer). Compose includes graphics-layer transforms in the bounds it uses to scroll a focused item into view. So while the zoom animates, the parent `LazyColumn` keeps re-aiming at a rectangle that is growing.
  - **Proof:** a throwaway build changed `PosterCard` to scale at **draw time only**. The heading below then stayed at exactly the same y in 129 of 129 frames on a rail that doesn't scroll, and in 238 of 238 frames over 8 presses on a rail that does. The original layer-based zoom moved it every time.
- **Resolution data already reaches the TV.** `GET /catalog/titles/{slug}` returns `streamPath` for movies (`TitleDetail.streamPath`). The file names are release names that carry a resolution tag.
  - A sample of 99 live movies, once URL-decoded, found mostly `1080p`, `2160p`/`4K`, `720p`, `480p` and `SDTV`/`DVD`. About a tenth had no tag at all.
  - Some paths are URL-encoded (`%20`), so they have to be decoded first.
- **The language list comes from the API facet** `facets.language`. It has no limit, is ordered by count, and labels each language in its own script (বাংলা, हिन्दी …).

## Decisions

| Item | Decision | Who |
|---|---|---|
| Shake | Cards zoom at draw time (`drawWithContent` + `scale`), not as a layer. The zoom looks the same and scrolling no longer sees it. Applies to every focus-zoomed card: Poster, Continue, Channel and Episode. | Me, after the spike proved the cause |
| Scrubbing | A hold-to-speed-up timeline in the Netflix style. The timeline becomes focusable, Left/Right move a marker with a time bubble, and holding the key speeds it up. The video jumps once, after you let go. While the controls are hidden, Left/Right open them straight into scrubbing. | Owner |
| Languages | A fixed shortlist in this order: Bangla, English, Hindi, Tamil, Telugu, Malayalam, Korean, Japanese. Each appears only if it has titles under the current filters. Everything else is dropped from the TV menu. | Owner |
| Resolution | A small badge on the Title page facts line for **movies**, read from the stream file name: **4K**, **1080p**, **720p** or **SD**. No badge if the name has no tag. | Me (labels and placement) |

## Approaches considered

- **Shake.** One option was a "dead-zone" scroll spec on the Home and Title `LazyColumn`s, which would ignore small scroll corrections. The other was to take the zoom out of the bounds that scrolling uses. I chose the second because it removes the cause, fixes every screen that shows these cards (Home, Title, Browse, Search, Watchlist), and leaves the existing vertical scroll behaviour alone. The dead-zone spec stays a fallback if the device check ever shows leftover movement.
- **Scrubbing.** The other options were a long press on the ±10 s buttons, or 5%-of-runtime jumps. The owner chose the timeline.
- **Languages.** The other options were "top 8 by count" and "top 8 plus a More… row". The owner chose the fixed list.
- **Resolution.** The other options were to probe the real stream (the Flussonic HLS master playlist or ffprobe), or to add a stored `resolution` column. Both need API and schema work and a backfill over about 16,000 titles. The file name is already on the device and right for about 90% of movies.
  - **Known limit:** the badge reports what the file name claims, not a measured value.

## Behaviour details

**Scrubbing**
- **Step size** grows with how long the key has been held:
  - under 1.5 s: 10 s
  - under 3 s: 30 s
  - under 5 s: 1 min
  - after that: 2 min
- **Speed while held:** key repeats move the marker at most once every 150 ms. Changing direction restarts the ramp.
- **Bounds:** the marker stays between 0 and the duration.
- **When the jump happens:** 700 ms after the last key press, or straight away on OK. Back cancels a pending scrub without seeking; a second Back leaves the player. Any other key commits the pending scrub first.
- **Playback** continues while you scrub.
- **Focus moves:**
  - Up from the button row moves to the timeline, and Up on the timeline hides the controls. Before this change, Up from the buttons hid them.
  - Down from the timeline goes to Play/Pause.
  - OK on the timeline with no pending scrub toggles play/pause.
- **No scrubbing** on live channels, or while the duration is still unknown. Keys behave exactly as they do today.
- **Looks:**
  - The focused timeline grows from 4 dp to 8 dp tall and shows a thumb.
  - While scrubbing, a lighter fill runs from the current position to the target, and a time bubble sits above the thumb.
  - The left time label shows the target.

**Badge**
- **Where:** at the end of the facts line (`2026 · 149 min · Action · Thriller  [1080p]`).
- **Style:** an outlined chip. 4K uses the brass accent; the others use ash.
- **Scope:** movies only. Series detail responses carry no stream path.

## Non-goals

- Thumbnail previews while scrubbing. There are no trickplay images.
- Episode resolution.
- Changing the web or API language facet.
- Testing on real 4K hardware. The available device is 1080p, but the fix removes the cause, which doesn't depend on resolution.

## Left to the builder

Exact colours or spacing within the existing theme, and the names of private helpers.
