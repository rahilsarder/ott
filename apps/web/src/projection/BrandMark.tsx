import { IHUB_LOGO_SRC, isIhubBrand } from '@/lib/brand';
import { cn } from '@/lib/format';

/** The box's logo: iHub's artwork on iHub's boxes, the configured name elsewhere. */
export function BrandMark({ className }: { className?: string }) {
  return isIhubBrand() ? (
    // eslint-disable-next-line @next/next/no-img-element -- a small static logo
    <img src={IHUB_LOGO_SRC} alt="iHub" className={cn('h-8 w-auto', className)} />
  ) : (
    <span className={cn('text-2xl font-semibold tracking-[0.14em] uppercase', className)}>
      {process.env.NEXT_PUBLIC_BRAND_NAME ?? 'Streamly'}
    </span>
  );
}
