# Web rail size and iHub logo — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Home rail cards grow with the screen like the Movies and Series grids do. iHub-branded boxes show the iHub logo in the header and the iHub favicon.

**Architecture:**
- Three CSS custom properties in `theme.css` change from capped `clamp`s to a formula that tracks the browse grid's column width.
- A tiny `lib/brand.ts` decides whether the brand is iHub. The header and the root layout's `metadata.icons` read it.

**Tech Stack:** Next.js 15 (app router), Tailwind v4 with plain CSS in `theme.css`, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-17-web-rail-size-ihub-logo-design.md`

## Global Constraints

- **Repo rules:**
  - Work on `main`. Stage files by explicit path only.
  - Never commit `apps/tv/app/src/main/kotlin/com/ott/tv/data/api/NetworkConfig.kt`, `.claude/launch.json`, `apps/tv/app/src/debug/`, or `docs/superpowers/plans/2026-09-15-tv-browse.md`.
  - Do not touch `ops/`, do not push, and do not deploy.
- **Leave alone:** other uncommitted work in the tree is not this plan's and must be neither committed nor reverted. That is the TV logo work under `apps/tv/app/src/main/res/` and `MainScaffold.kt`, plus `apps/mobile/branding/`.
- **Rail values, verbatim:**
  - `--card-rest: clamp(112px, calc(12.5vw - 47px), 440px);`
  - `--card-h: clamp(168px, calc(18.75vw - 70.5px), 660px);`
  - `--card-wide: clamp(240px, calc(28.75vw - 108px), 1012px);`
- **Brand check:** `process.env.NEXT_PUBLIC_BRAND_NAME`, trimmed and lower-cased, equals `ihub`. With no value set, the brand is not iHub.
- **Assets:**
  - `apps/web/public/brand/ihub/logo.png`, copied from `apps/tv/app/src/main/res/drawable-nodpi/ihub_logo.png` (608×168).
  - `apps/web/public/brand/ihub/favicon.ico`, copied byte-for-byte from `/Users/rahil/Downloads/ihub-favicon (1).ico`.
- **Header logo:** 28 px tall (`h-7 w-auto`), `alt="iHub"`, inside the existing `<Link href="/">` with its existing `focus-brass` class.
- **Web tests:** `pnpm --filter @ott/web test` (Vitest, node environment, `src/**/*.test.ts`).
- **Dev server:** `preview_start` with the `web` config (port 3001). It calls `NEXT_PUBLIC_API_URL` from `apps/web/.env`.
- **Commit trailer:** `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`.

## Review Focus

1. **Phones and laptops (window ≤ 1440 px).** Expected: rail cards stay within a few px of today's sizes (rest 112 at 375, 113 at 1280, 133 at 1440). Measured in Task 1.
2. **The expanded anchor card and hover expansion at 2560.** Expected: they still animate between rest and wide, and the row does not jump vertically, because the height is constant per viewport. Checked in Task 1.
3. **Live-channel rail on Home.** Expected: channel cards scale with `--card-h` / `--card-wide` and still line up with poster rows. Checked in Task 1 if a live rail is present.
4. **A non-iHub brand** (`NEXT_PUBLIC_BRAND_NAME` unset or "Streamly"). Expected: the header shows today's text wordmark, and no favicon link is added. Covered by the `brand.test.ts` cases in Task 2, and by a dev-server check with the variable unset.
5. **Brand spelled "Ihub", " iHub ", or "IHUB".** Expected: all count as iHub. Covered by `brand.test.ts` in Task 2.

---

### Task 1: Home rail cards follow the grid's size

**Files:**
- Modify: `apps/web/src/projection/theme.css`. Change the three variables in `.shelf-row` at about lines 99-103, and update the comment block above them at about lines 88-98, so it explains that the width tracks the browse grid's column (`(100vw − 212 sidebar − 48 padding − 70 gaps − ~17 scrollbar) / 8 ≈ 12.5vw − 43px`, set a few px smaller) instead of being capped at 148 px.

This is a pure CSS sizing change, so there is no unit test. The failing test is a measurement taken before the change.

- [ ] **Step 1: Measure the current state (RED).**
  - Run `preview_start` with the `web` config.
  - For each viewport, `resize_window` to the custom sizes 1280×800, 1440×900, 1920×1080 and 2560×1440.
    - On `/`, use `javascript_tool` to read the width and height of the first non-anchor `.shelf-card` (`document.querySelector('.shelf-row .shelf-card:not(.is-anchor)').getBoundingClientRect()`) and of the `.shelf-card.is-anchor`.
    - On `/movies`, read the width of the first grid poster: the first child of the `xl:grid-cols-8` grid. Skeleton cards count if there is no data.
  - Record a table in the ledger.
  - Expected (the bug): at 1920 and 2560, the Home rest width (148) is far below the Movies poster width (about 190 / 270).

- [ ] **Step 2: Implement.** Replace the three values with the Global Constraints values verbatim, and update the comment.

- [ ] **Step 3: Measure again (GREEN).** Repeat Step 1 at all four widths.
  - At 1920 and 2560, the Home rest width is within ±10% of the Movies poster width.
  - At 1280 and 1440, rest, height and wide are within ±10 px of the Step 1 values.
  - Height equals rest × 1.5 (±1 px) at every width.
  - Then `resize_window` with `preset: "mobile"` and reload. The rest width is 112, and the anchor width is 240.
  - Reset with `preset: "desktop"` afterwards.

- [ ] **Step 4: Check visually at 2560×1440.**
  - Take a screenshot of `/` and one of `/movies`. Posters on Home are about the same size as on Movies.
  - Hover a non-anchor card. It expands to the wide size and the anchor collapses, with no vertical jump of the row.
  - If a live-channel rail is present, its cards are as tall as the poster cards.

- [ ] **Step 5: Run the tests.**
  - Run: `pnpm --filter @ott/web test`
  - Expected: all pass. The suite is unchanged.

- [ ] **Step 6: Commit** `theme.css` with the message `fix(web): let Home rail cards grow with large screens like the Movies grid`.

### Task 2: iHub logo and favicon on iHub boxes

**Files:**
- Create: `apps/web/src/lib/brand.ts`
- Create: `apps/web/src/lib/brand.test.ts`
- Create: `apps/web/public/brand/ihub/logo.png` and `apps/web/public/brand/ihub/favicon.ico` (see Global Constraints)
- Modify: `apps/web/src/projection/shell.tsx`, the header `<Link href="/">` at about lines 61-63
- Modify: `apps/web/src/app/layout.tsx`, `metadata`

**Interfaces:**
- Produces: `export function isIhubBrand(name: string | undefined = process.env.NEXT_PUBLIC_BRAND_NAME): boolean`, and `export const IHUB_LOGO_SRC = '/brand/ihub/logo.png'`, `export const IHUB_FAVICON_SRC = '/brand/ihub/favicon.ico'`.

- [ ] **Step 1: Write the failing test** `brand.test.ts`:

```ts
import { describe, expect, it } from 'vitest';
import { isIhubBrand } from './brand';

describe('isIhubBrand', () => {
  it('accepts any casing and surrounding space', () => {
    for (const name of ['iHub', 'Ihub', 'IHUB', ' ihub ']) expect(isIhubBrand(name)).toBe(true);
  });
  it('rejects other brands and a missing name', () => {
    for (const name of ['Streamly', 'iHub TV', '', undefined]) expect(isIhubBrand(name)).toBe(false);
  });
});
```

  Note: `isIhubBrand(undefined)` with an explicit `undefined` takes the default parameter, which is the environment variable. In the Vitest environment `NEXT_PUBLIC_BRAND_NAME` is unset, so that case expects false. If the variable is set in your shell, unset it for the test run.

- [ ] **Step 2: Run it.**
  - Run: `pnpm --filter @ott/web test -- src/lib/brand.test.ts`
  - Expected: FAIL, because `./brand` cannot be resolved.

- [ ] **Step 3: Implement `brand.ts`.** Then copy the two assets.

- [ ] **Step 4: Run the tests.**
  - Run: `pnpm --filter @ott/web test`
  - Expected: PASS, the full suite.

- [ ] **Step 5: Wire it in.**
  - `shell.tsx`: when `isIhubBrand()`, render `<img src={IHUB_LOGO_SRC} alt="iHub" className="h-7 w-auto" />` inside the existing Link. Otherwise keep the existing `i<span className="text-brass">Hub</span>` markup unchanged.
  - `layout.tsx`: add `icons: { icon: IHUB_FAVICON_SRC }` to `metadata` only when `isIhubBrand()`. Spread conditionally, so non-iHub output is identical to today.

- [ ] **Step 6: Check on the dev server.**
  - With `apps/web/.env`'s brand as it is: if it is not iHub, start the server with `NEXT_PUBLIC_BRAND_NAME=Ihub` for this check. You can add that `env` to the `web` launch entry temporarily, but do not commit `.claude/launch.json`, and restore it after.
  - The header shows the logo at 28 px tall, and the page `<head>` has `<link rel="icon" href="/brand/ihub/favicon.ico">`. Check with `javascript_tool`: `document.querySelector('link[rel~=icon]')?.getAttribute('href')`.
  - `/brand/ihub/favicon.ico` returns 200. Screenshot the header.
  - Restart without the iHub brand. The header shows the old text wordmark, and there is no icon link.

- [ ] **Step 7: Commit** `brand.ts`, `brand.test.ts`, the two assets, `shell.tsx` and `layout.tsx` with the message `feat(web): show the iHub logo and favicon on iHub-branded boxes`.

### Task 3: Final check and handoff

- [ ] **Step 1: Run the full suite.**
  - Run: `pnpm --filter @ott/web test`
  - Expected: all pass.
- [ ] **Step 2: Type-check.**
  - Run: `pnpm --filter @ott/web exec tsc --noEmit`
  - Expected: no errors.
- [ ] **Step 3: Check git.** `git status --porcelain` shows nothing of this plan uncommitted.
- [ ] **Step 4: Run the final review.**
  - Do the whole-branch review on the most capable model, with this plan's Review Focus verbatim. The merge base is the commit before Task 1.
  - Fix Critical and Important findings in one pass, and ledger the Minors.
- [ ] **Step 5: Tell the owner.** revera only shows this after its next redeploy, which is the owner's call. The deploy is still blocked on the SSH user for 172.16.80.62.
