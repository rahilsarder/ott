'use client';

import { useQuery } from '@tanstack/react-query';
import type { AndroidAppInfo } from '@ott/shared';
import { api, ApiError } from '@/lib/api';
import { TabBar, TopNav } from '@/projection/shell';
import { Button } from '@/projection/ui';

const BRAND_NAME = process.env.NEXT_PUBLIC_BRAND_NAME ?? 'Streamly';

/** Public download page for this box's Android app. Deliberately not behind AuthGate: people open it before they have signed in on the phone. */
export default function AndroidAppPage() {
  const { data, error, isLoading } = useQuery({
    queryKey: ['mobile-app-android'],
    queryFn: () => api<AndroidAppInfo>('/mobile-app/android'),
    retry: false,
  });

  return (
    <div className="min-h-dvh bg-night pb-24 font-projection text-bone md:pb-16">
      <TopNav />

      <main className="px-4 pt-8 pb-16 md:px-12">
        {isLoading && <div className="h-48 max-w-xl animate-pulse rounded-2xl bg-night-2" />}

        {error && (
          <p className="text-sm text-ash">
            {error instanceof ApiError && error.status === 404
              ? "The Android app isn't available yet."
              : "Couldn't check for the Android app. Try again later."}
          </p>
        )}

        {data && (
          <div className="flex max-w-xl flex-col gap-4">
            <h1 className="text-xl font-semibold tracking-[-0.015em] md:text-2xl">
              Download the {BRAND_NAME} app
            </h1>
            <p className="text-sm text-ash">
              Version {data.versionName} · {(data.sizeBytes / 1_048_576).toFixed(1)} MB
            </p>
            <a href={data.downloadUrl} download className="w-fit max-md:w-full">
              <Button className="max-md:min-h-12 max-md:w-full">Download for Android</Button>
            </a>
            <ol className="list-decimal space-y-1.5 pl-5 text-sm text-ash">
              <li>Open the downloaded file.</li>
              <li>If your phone asks, allow installing apps from this source.</li>
              <li>Tap Install, then open the app and sign in.</li>
            </ol>
          </div>
        )}
      </main>

      <TabBar />
    </div>
  );
}
