# Web V2: the remaining screens

Date: 2026-12-25. Branch: `web-v2`. Mockups: `docs/design-proposals/web-v2-screens-2026-12.html`.

## Intent

Home and the title page are already in V2. Every other viewer screen should use the same design
language: glass surfaces, pill buttons and chips, rounded posters and the focus rail.

## Filters: approaches

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | Language chips above the grid; genre, more languages and sort in a slide-in sheet | Posters keep the full width; genre options are one click away |
| B | Glass side panel with every option and count | Counts always visible; about two fewer poster columns |

The user chose A.

## Screens

**1. Movies, Series, `/browse`**
- Remove the checkbox sidebar. Keep the multi-select filters, live counts and URL parameters.
- Language row: "All", the most common languages with counts, "More languages" (opens the sheet).
- "Genre" opens the sheet; sort stays a dropdown, styled as a pill.
- Sheet: language search box, language chips, genre chips, sort, "Show N movies", "Clear".
  Right-hand panel on desktop, bottom sheet on a phone. Escape and the scrim close it.
- `/browse` also needs the Type filter in the sheet.
- "Just added" focus rail: the first seven titles, only when no filter is set and the sort is
  "Recently added". The grid continues after them.
- Picked filters show as removable chips with "Clear all".

**2. Search**
- Before typing: recent searches, language tiles, genre chips, trending titles.
- Results: type chips (All, Movies, Series, Channels), the top result as an open rail slice, then
  the grid.

**3. Player**
- One glass control bar. Subtitles, quality and speed show their current value and open one panel.
- Next-episode card gains a still; countdown behaviour is unchanged.
- Live: a channel strip inside the player.
- Gestures and keyboard shortcuts are unchanged.

**4. Live, My list, Person**
- Live: a featured channel, category chips, a channel grid; the guide with rounded cells and a now line.
- My list: title "My list", All/Movies/Series chips.
- Person: larger header, focus rail then grid. Under the name, job types only, no character names.

## New behaviour (beyond restyling)

- Subtitle timing: shift the active track in 0.5 s steps, per track, with reset. Client only.
- Channel switching in the live player, from the existing channel list.
- Recent searches, stored on the device only.
- Search type chips, filtering the results already returned.

## Non-goals

Admin, login, device linking, the TV and mobile apps. No new filters (year, rating). No scrub
thumbnails. No API changes are planned; if a screen turns out to need one, stop and raise it.

## Build order

Each step ends with tests, typecheck, build and a look at desktop and phone width.

1. Browse screens and the filter sheet.
2. Search.
3. Player.
4. Live, My list, Person.

## Left to the builder

Component boundaries, how many languages fit in the row, and how to get the episode still for the
next-episode card from data the client already has.
