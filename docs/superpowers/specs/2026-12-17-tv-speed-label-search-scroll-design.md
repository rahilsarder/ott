# TV: speed shown as a number, Search results open at the top — design

Short design (small change). Requested 2026-12-17.

## Intent

1. **Player speed button.** The speed button in the player's control row shows a speedometer
   icon. The owner wants it to show the current speed instead: `1x` at normal speed, `2x` after
   choosing 2x, and so on. The viewer then sees the speed without opening the menu.
2. **Search opens mid-list.** While typing in Search (for example "money" for Money Heist),
   the results grid on the right often opens partway down. The best matches are at the top of the
   list, above what is visible, and the viewer has to scroll up to find them. Fix it so each new
   result list shows its first row.

## What causes the Search bug

`TitleGrid` is a `LazyVerticalGrid` keyed by title id. A keyed lazy grid keeps its first
visible item in place when its data changes. Typing "mo" puts "Mo" at the top. Typing on to
"money" returns a list where "Mo" is near the end. The grid scrolls down to keep "Mo" in view,
so Money, Moneyball, Money Plane and Money Heist are all above the viewport.

Reproduced on the Mi Box. The API order for "money" begins Money, Moneyball, Money Plane,
Money Train, Money Heist.

## Decisions

### Speed label
- The button stays the same circular `IconButton` in the same place, with the same focus
  behaviour. Only its content changes, from the icon to text.
- Text: the selected speed's label from the existing `PLAYBACK_SPEEDS` list (`1x`, `1.25x`,
  `1.5x`, `1.75x`, `2x`). If the speed is not in the list, show it formatted with `Locale.ROOT`
  and trailing zeros dropped (0.5 → `0.5x`), so a comma-decimal locale never shows `1,25x`.
- Style: 13 sp, SemiBold, inheriting the button's content colour so it stays readable when
  focused. 13 sp is chosen so `1.75x` fits the 40 dp button.
- Accessibility label: `Playback speed, <label>`.
- The speed menu itself does not change.

### Search scroll
- Each new result list starts scrolled to the top.
- **Exception:** if the viewer has already moved into the grid when a slower search response
  arrives, their position is left alone. Resetting under them would scroll the focused card out
  of view.
- Approaches considered:
  - **Rebuild the grid for every new result list** (`key(titles)`). Rejected: it disposes the
    focused card, so focus is lost if a response lands while the viewer is in the grid.
  - **`requestScrollToItem(0)` before the new list is measured.** Not available: that needs
    Compose foundation 1.7, and this app is on the 2024.06 BOM (foundation 1.6).
  - **Chosen:** Search owns the grid's `LazyGridState` and calls `scrollToItem(0)` when the titles
    change, unless the grid has focus. The cost is that, for one frame, the old scroll position
    may show before the jump. That is acceptable.
- Watchlist also uses `TitleGrid`. It keeps its current behaviour: the new `state` parameter
  defaults to a grid-owned state.

## Non-goals
- Search result ranking (the server already returns the best matches first).
- A wider "pill" speed button, or any change to the speed menu.

## Left to the builder
- Exact placement of the focus tracking around the grid in `SearchScreen`.
