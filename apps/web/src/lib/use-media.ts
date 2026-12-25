'use client';

import { useSyncExternalStore } from 'react';

/** A phone held upright, and a phone turned sideways. A landscape phone is wider than `md`,
 *  so it is told apart by its height. */
export const PHONE_UPRIGHT = '(max-width: 767px) and (orientation: portrait)';
export const PHONE_SIDEWAYS = '(orientation: landscape) and (max-height: 500px)';
export const PHONE = '(max-width: 767px)';

export function useMedia(query: string): boolean {
  return useSyncExternalStore(
    (onChange) => {
      const list = window.matchMedia(query);
      list.addEventListener('change', onChange);
      return () => list.removeEventListener('change', onChange);
    },
    () => window.matchMedia(query).matches,
    () => false,
  );
}
