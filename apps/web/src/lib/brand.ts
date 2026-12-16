/**
 * The web app is shared by every customer box; each sets NEXT_PUBLIC_BRAND_NAME
 * at build time. The iHub logo and favicon are shown only on iHub's own boxes.
 */
export const IHUB_LOGO_SRC = '/brand/ihub/logo.png';
export const IHUB_FAVICON_SRC = '/brand/ihub/favicon.ico';

export function isIhubBrand(name: string | undefined = process.env.NEXT_PUBLIC_BRAND_NAME): boolean {
  return name?.trim().toLowerCase() === 'ihub';
}
