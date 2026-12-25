import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';
import { POSTER_SIZES, SLICE_WIDE_SIZES } from './rail-sizes';

const css = readFileSync(fileURLToPath(new URL('../projection/theme.css', import.meta.url)), 'utf8');

/** The value a CSS variable in theme.css scales by, e.g. `13vw`. */
function growth(variable: string): string {
  const m = css.match(new RegExp(`${variable}:\\s*clamp\\([^,]+,\\s*([\\d.]+vw)`));
  if (!m) throw new Error(`${variable} not found in theme.css`);
  return m[1];
}

describe('rail image sizes hints', () => {
  it('follow the card width so large screens are not served upscaled art', () => {
    expect(POSTER_SIZES).toContain(growth('--poster-w'));
    expect(SLICE_WIDE_SIZES).toContain(growth('--slice-wide'));
  });
});
