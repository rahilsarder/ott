'use client';

import { useSyncExternalStore } from 'react';

function subscribe(onChange: () => void) {
  window.addEventListener('online', onChange);
  window.addEventListener('offline', onChange);
  return () => {
    window.removeEventListener('online', onChange);
    window.removeEventListener('offline', onChange);
  };
}

/** Says why nothing is loading. Sits above the tab bar and goes away by itself. */
export function OfflineNotice() {
  const online = useSyncExternalStore(subscribe, () => navigator.onLine, () => true);
  if (online) return null;
  return (
    <p
      role="status"
      className="glass fixed inset-x-4 bottom-20 z-60 rounded-2xl px-4 py-3 text-center text-sm text-bone md:inset-x-auto md:right-6 md:bottom-6"
    >
      No connection. Check your internet and try again.
    </p>
  );
}
