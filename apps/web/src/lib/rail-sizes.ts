/**
 * next/image `sizes` hints for the shelf cards' artwork. The card widths grow
 * with the window (see `.shelf-row` in projection/theme.css), so the hint has to
 * follow the same formula or a large screen is handed an image sized for a small
 * one and stretches it. rail-sizes.test.ts keeps the two in step.
 */
export const RAIL_ART_TALL_SIZES = '(min-width: 1440px) calc(12.5vw - 47px), 148px';
export const RAIL_ART_WIDE_SIZES = '(min-width: 1440px) calc(28.75vw - 108px), 340px';
