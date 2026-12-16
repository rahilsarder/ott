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
