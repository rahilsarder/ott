import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';
import { RAIL_ART_TALL_SIZES, RAIL_ART_WIDE_SIZES } from './rail-sizes';

const css = readFileSync(fileURLToPath(new URL('../projection/theme.css', import.meta.url)), 'utf8');

/** The calc(...) a .shelf-row variable grows by, e.g. `calc(12.5vw - 47px)`. */
function growth(variable: string): string {
  const m = css.match(new RegExp(`${variable}:\\s*clamp\\([^,]+,\\s*(calc\\([^)]*\\))`));
  if (!m) throw new Error(`${variable} not found in theme.css`);
  return m[1];
}

describe('rail image sizes hints', () => {
  it('follow the card width so large screens are not served upscaled art', () => {
    expect(RAIL_ART_TALL_SIZES).toContain(growth('--card-rest'));
    expect(RAIL_ART_WIDE_SIZES).toContain(growth('--card-wide'));
  });
});
