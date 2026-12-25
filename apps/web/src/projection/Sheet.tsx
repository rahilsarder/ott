'use client';

import { useEffect, useRef } from 'react';
import { cn } from '@/lib/format';

const SWIPE_CLOSE_PX = 60;

/** Swiping down on the element these are spread on closes the sheet. */
export function useSwipeDown(onClose: () => void) {
  const startY = useRef<number | null>(null);
  return {
    onTouchStart: (event: React.TouchEvent) => {
      startY.current = event.touches[0].clientY;
    },
    onTouchEnd: (event: React.TouchEvent) => {
      if (startY.current !== null && event.changedTouches[0].clientY - startY.current > SWIPE_CLOSE_PX) onClose();
      startY.current = null;
    },
  };
}

/** A bottom sheet. A native modal dialog, for its focus trap and Escape. */
export function Sheet({
  label,
  onClose,
  className,
  children,
}: {
  label: string;
  onClose: () => void;
  className?: string;
  children: React.ReactNode;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const close = () => ref.current?.close();
  const swipe = useSwipeDown(close);

  useEffect(() => {
    // No close() on cleanup: it would fire onClose on React's extra development mount.
    ref.current?.showModal();
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      document.body.style.overflow = overflow;
    };
  }, []);

  return (
    <dialog
      ref={ref}
      aria-label={label}
      onClose={onClose}
      onClick={(event) => event.target === event.currentTarget && close()}
      className={cn(
        'glass fixed inset-x-0 top-auto bottom-0 m-0 max-h-[85dvh] w-full max-w-none rounded-t-3xl p-0 text-bone backdrop:bg-night/60',
        className,
      )}
    >
      <div className="flex max-h-[85dvh] flex-col pb-[max(1rem,env(safe-area-inset-bottom))]">
        <div {...swipe} className="flex shrink-0 touch-none justify-center py-3">
          <span aria-hidden className="h-1 w-9 rounded-full bg-ash-dim" />
        </div>
        <div className="no-scrollbar min-h-0 overflow-y-auto px-4">{children}</div>
      </div>
    </dialog>
  );
}
