import Image from 'next/image';
import Link from 'next/link';

/** A tappable line with a small picture: how a phone lists search results, channels and credits. */
export function MediaRow({
  href,
  image,
  title,
  detail,
  aside,
}: {
  href: string;
  image?: string | null;
  title: string;
  detail?: React.ReactNode;
  aside?: React.ReactNode;
}) {
  return (
    <Link href={href} className="focus-brass flex min-h-15 items-center gap-3 rounded-xl py-1.5 no-underline">
      <span className="relative h-13 w-22 shrink-0 overflow-hidden rounded-lg bg-night-3">
        {image && <Image src={image} alt="" fill sizes="88px" className="object-cover" />}
      </span>
      <span className="min-w-0 flex-1">
        <strong className="line-clamp-2 text-sm font-medium">{title}</strong>
        {detail && <span className="block truncate text-xs text-ash">{detail}</span>}
      </span>
      {aside && <span className="shrink-0 text-xs text-brass-hot">{aside}</span>}
    </Link>
  );
}
