/**
 * next/image `sizes` hints for the Home rails' artwork. The cards grow with the
 * window (see `--poster-w` and `--slice-wide` in projection/theme.css), so each
 * hint has to follow the same figure or a large screen is handed an image sized
 * for a small one and stretches it. rail-sizes.test.ts keeps the two in step.
 */
export const POSTER_SIZES = '(min-width: 1016px) 13vw, 132px';
export const SLICE_WIDE_SIZES = '(min-width: 750px) 40vw, 82vw';
