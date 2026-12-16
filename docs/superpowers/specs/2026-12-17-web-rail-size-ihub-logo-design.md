# Web: Home rails sized for large screens, iHub logo and favicon — design

Short design (small change). Requested 2026-12-17, with photos of revera.ihub.live on a 2K monitor.

## Intent

1. **Home rails on large screens.** On a 2K or 4K screen, the Home page's rail posters and their titles are very
   small and the rows look cluttered. The Movies and Series grids look right at the same size. Home should look
   like those grids on big screens.
2. **iHub branding.** Show the iHub logo in the web header and use the iHub favicon (`ihub-favicon.ico`, 16 and
   32 px), on iHub's boxes only.

## Cause of the rail problem

Rail cards are fixed-size, from `apps/web/src/projection/theme.css` (`.shelf-row`):

```
--card-rest: clamp(112px, 9vw, 148px);
--card-wide: clamp(240px, 21vw, 340px);
--card-h:    clamp(168px, 13.5vw, 222px);
```

The 148 px cap is reached at about a 1650 px window, and the cards stop growing after that. The Movies and Series
grids use `xl:grid-cols-8` across `100vw − 212px sidebar − padding`, so their posters keep growing: about 190 px
wide at 1920 and about 270 px at 2560. On a 2K screen a Home poster is roughly half the width of a Movies poster.
Its 13 px title therefore sits on a much smaller card, and many more cards fit in a row, which is the cluttered
look.

## Decisions

### Rail size

The rail's resting poster width follows the Movies grid's column width. The other two sizes stay in their
current proportion to it: height 1.5× (2:3 poster) and the expanded "wide" card 2.3×.

```
--card-rest: clamp(112px, calc(12.5vw - 47px), 440px);
--card-h:    clamp(168px, calc(18.75vw - 70.5px), 660px);
--card-wide: clamp(240px, calc(28.75vw - 108px), 1012px);
```

- `12.5vw − 47px` is one eighth of the grid's track: `(100vw − 212px sidebar − 48px padding − 7 × 10px gaps − ~17px scrollbar) / 8 ≈ 12.5vw − 43px`, rounded a few px smaller so a rail card never outgrows a grid poster.
- **Up to about 1440 px wide** the result matches today's sizes within a few pixels:

  | Window width | Rest (now → new) | Height (now → new) | Wide (now → new) |
  |---|---|---|---|
  | 1280 | 115 → 113 | 173 → 170 | 269 → 260 |
  | 1440 | 130 → 133 | — | — |

  So laptops and phones look the same as now.
- **Above 1440 px** the cards keep growing, as the grid does.
- The caps (440 / 660 / 1012) only stop absurd sizes on ultra-wide windows. They fall beyond a 4K window at 100%
  zoom.
- Live-channel cards on Home use `--card-h` and `--card-wide`, so they scale the same way. That is intended.
- Text sizes do not change. The Movies grid uses the same 13 px title, and it looks right there because its
  posters are larger.

### iHub logo and favicon (only for the iHub brand)

- The web app is shared by every customer box, and each box sets `NEXT_PUBLIC_BRAND_NAME` at build time.
  revera's value is "Ihub", per the browser tab title.
- **The owner chose:** show the iHub logo and favicon only when the brand name, trimmed and compared
  case-insensitively, is `ihub`. Other boxes are unchanged.
- **Logo:** `apps/web/public/brand/ihub/logo.png`. This is the 608×168 smoothed upscale already made for the TV
  app (`apps/tv/app/src/main/res/drawable-nodpi/ihub_logo.png`). It replaces the text wordmark in the header,
  28 px tall, with alt text "iHub".
- **Favicon:** `apps/web/public/brand/ihub/favicon.ico`, copied as-is from the attached file, and set through
  `metadata.icons` in the root layout.
- **Other brands:** the header keeps today's text wordmark exactly as it is, and the favicon stays as now (none).
- **Approaches rejected:**
  - Changing it for every box. That would brand other customers as iHub.
  - A new per-box `NEXT_PUBLIC_BRAND_LOGO` setting. That needs `ops/deploy.sh` or each box's `.env` changed
    before revera shows anything.
- **Noted, not changed:** today's header wordmark is hardcoded "iHub" text for every brand, not the brand name.
  That is out of scope here.

## Non-goals

- Changes to the Movies and Series grids.
- Rail layout changes other than size (for example, number of rows, or hover behaviour).
- The TV and phone apps (already done).

## Left to the builder

- Using a plain `<img>` or `next/image` for the logo. There is no ESLint config, so `<img>` is fine.
