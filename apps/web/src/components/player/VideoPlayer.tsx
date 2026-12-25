'use client';

import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useRouter } from 'next/navigation';
import { useQuery } from '@tanstack/react-query';
import type { ChannelGroup, PlaybackSession } from '@ott/shared';
import { api } from '@/lib/api';
import { cn, formatClock } from '@/lib/format';
import { getLocalProgress, saveLocalProgress } from '@/lib/local-progress';
import { createLatestValueSender, getNativeDeviceControls, type DeviceState } from '@/lib/native-device';
import type { GestureAction, SwipeSide } from '@/lib/player-gestures';
import { useSession } from '@/lib/session';
import { useHlsPlayer } from '@/lib/use-hls-player';
import { PHONE_SIDEWAYS, PHONE_UPRIGHT, useMedia } from '@/lib/use-media';
import { useSubtitleTracks } from '@/lib/use-subtitle-tracks';
import { ChannelStrip } from './ChannelStrip';
import { GestureLayer } from './GestureLayer';
import { PlayerControls } from './PlayerControls';
import { PhoneDetails } from './PhoneDetails';
import { NextEpisodeCard } from './NextEpisodeCard';

const HEARTBEAT_INTERVAL_MS = 15_000;
const CONTROLS_IDLE_MS = 3000;
const SEEK_STEP_SEC = 10;
const HOLD_RATE = 2;
const METER_HIDE_MS = 600;
const clamp01 = (v: number) => Math.min(1, Math.max(0, v));
/** Used when a series has no admin-set creditsLeadSec — see PlaybackSession.creditsLeadSec. */
const DEFAULT_CREDITS_LEAD_SEC = 60;

export function VideoPlayer({ session: initial }: { session: PlaybackSession }) {
  const router = useRouter();
  const { profile } = useSession();
  const videoRef = useRef<HTMLVideoElement>(null);
  const containerRef = useRef<HTMLDivElement>(null);
  const idleTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  // True while a finger is on the timeline: the controls must not fade out from under it.
  const scrubbingRef = useRef(false);
  // What a tap-and-hold has to put back on release.
  const holdRef = useRef<{ rate: number; paused: boolean } | null>(null);
  const swipeRef = useRef<{ side: SwipeSide; baseline: number } | null>(null);
  const meterTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const deviceRef = useRef<DeviceState>({ volume: 1, brightness: 0.5, volumeControllable: true });
  // Null in a browser or an app built before the DeviceControls plugin: the swipes are then off.
  const native = useMemo(() => getNativeDeviceControls(), []);
  const volumeSender = useMemo(() => (native ? createLatestValueSender((v) => native.setVolume(v)) : null), [native]);
  const brightnessSender = useMemo(
    () => (native ? createLatestValueSender((v) => native.setBrightness(v)) : null),
    [native],
  );

  const [session, setSession] = useState(initial);
  const [playing, setPlaying] = useState(false);
  const [currentTime, setCurrentTime] = useState(initial.startPositionSec);
  const [duration, setDuration] = useState(initial.durationSec ?? 0);
  const [volume, setVolume] = useState(1);
  const [muted, setMuted] = useState(false);
  const [playbackRate, setPlaybackRate] = useState(1);
  const [controlsVisible, setControlsVisible] = useState(true);
  // 'early' = still inside the credits-lead heuristic window (offer only, no forced
  // auto-advance); 'ended' = the video has genuinely finished (safe to auto-advance).
  const [nextCardTrigger, setNextCardTrigger] = useState<'early' | 'ended' | null>(null);
  const [fullscreen, setFullscreen] = useState(false);
  const [fastForwarding, setFastForwarding] = useState(false);
  const [meter, setMeter] = useState<{ side: SwipeSide; level: number } | null>(null);
  // Persists across a "Dismiss" click on the *early* offer for the rest of this episode —
  // otherwise the very next timeupdate tick (still inside the credits window) would immediately
  // re-show it. Does not suppress the true `ended` trigger — dismissing "skip now" just means
  // "let me watch the rest of this episode", not "never offer the next one at all". A full
  // remount (moving to a genuinely different episode) resets this along with everything else.
  const nextCardDismissedRef = useRef(false);

  const upright = useMedia(PHONE_UPRIGHT) && !fullscreen;
  const sideways = useMedia(PHONE_SIDEWAYS);
  // Where a jump is loading to, until the picture plays again.
  const [loadingAt, setLoadingAt] = useState<number | null>(null);

  /**
   * `router.back()` silently does nothing when the player was opened directly —
   * a shared link, a refresh, a redirect — leaving the viewer stranded on a
   * dead page. Rather than trust `history.length` (which counts entries that
   * are not ours), go back and confirm the URL actually changed, falling back
   * to home if it did not.
   */
  const goBack = useCallback(() => {
    if (window.history.length <= 1) {
      router.push('/');
      return;
    }
    const from = window.location.pathname;
    router.back();
    window.setTimeout(() => {
      if (window.location.pathname === from) router.push('/');
    }, 400);
  }, [router]);

  const remintToken = useCallback(async (): Promise<string | null> => {
    try {
      const fresh = await api<PlaybackSession>(`/playback/${session.kind}/${session.id}`, { method: 'POST' });
      setSession(fresh);
      return fresh.manifestUrl;
    } catch {
      return null;
    }
  }, [session.kind, session.id]);

  const player = useHlsPlayer(videoRef, {
    manifestUrl: session.manifestUrl,
    isLive: session.isLive,
    onTokenExpired: remintToken,
  });
  const subtitleTracks = useSubtitleTracks(videoRef);
  const { data: channels = [] } = useQuery({
    queryKey: ['channels'],
    queryFn: () => api<ChannelGroup[]>('/channels'),
    enabled: initial.kind === 'channel',
    select: (groups) => groups.flatMap((group) => group.channels),
  });

  /** Re-mint first, then force the player to re-attach even if the URL is unchanged. */
  const retry = useCallback(async () => {
    await remintToken();
    player.reload();
  }, [remintToken, player]);

  // Seek to the saved resume position once the media knows its own duration.
  // The server position wins when it has one; local storage is only consulted
  // when it doesn't (an anonymous viewer, who the server never tracks at all).
  useEffect(() => {
    const video = videoRef.current;
    if (!video || !player.ready || session.isLive) return;
    const resumeAt =
      session.startPositionSec > 0
        ? session.startPositionSec
        : (getLocalProgress(session.kind, session.id)?.positionSec ?? 0);
    if (resumeAt > 0 && Math.abs(video.currentTime - resumeAt) > 2) {
      video.currentTime = resumeAt;
    }
    void video.play().catch(() => undefined);
  }, [player.ready, session.startPositionSec, session.isLive, session.kind, session.id]);

  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;

    const onTime = () => {
      setCurrentTime(video.currentTime);

      // Offers "Play next episode" once the remaining time drops inside the credits window,
      // rather than waiting for the browser's `ended` event — there's no way to know where an
      // episode's credits actually start without real content analysis (audio fingerprinting
      // across a season, the way Plex/Jellyfin's intro-skip features work — a real background
      // pipeline, not something the player can do live), so this is a duration-based heuristic
      // instead: an admin-set per-series lead time when one exists, a fixed default otherwise.
      if (
        !nextCardDismissedRef.current &&
        session.nextEpisodeId &&
        !session.isLive &&
        Number.isFinite(video.duration) &&
        video.duration > 0
      ) {
        const leadSec = session.creditsLeadSec ?? DEFAULT_CREDITS_LEAD_SEC;
        if (video.duration - video.currentTime <= leadSec) setNextCardTrigger('early');
      }
    };
    const onDuration = () => setDuration(Number.isFinite(video.duration) ? video.duration : 0);
    const onPlay = () => setPlaying(true);
    const onPause = () => setPlaying(false);
    const onVolume = () => {
      setVolume(video.volume);
      setMuted(video.muted);
    };
    const onRateChange = () => setPlaybackRate(video.playbackRate);
    const onEnded = () => {
      // Always upgrades to 'ended' (unlike the early trigger, this ignores
      // nextCardDismissedRef) — dismissing the early offer, or a lead time short/zero enough that
      // it never fired at all, still gets the real prompt once the episode has truly finished.
      if (session.nextEpisodeId) setNextCardTrigger('ended');
    };

    const onSeeking = () => setLoadingAt(video.currentTime);
    const onReady = () => setLoadingAt(null);
    video.addEventListener('seeking', onSeeking);
    video.addEventListener('playing', onReady);
    video.addEventListener('canplay', onReady);

    video.addEventListener('timeupdate', onTime);
    video.addEventListener('durationchange', onDuration);
    video.addEventListener('play', onPlay);
    video.addEventListener('pause', onPause);
    video.addEventListener('volumechange', onVolume);
    video.addEventListener('ratechange', onRateChange);
    video.addEventListener('ended', onEnded);

    return () => {
      video.removeEventListener('seeking', onSeeking);
      video.removeEventListener('playing', onReady);
      video.removeEventListener('canplay', onReady);
      video.removeEventListener('timeupdate', onTime);
      video.removeEventListener('durationchange', onDuration);
      video.removeEventListener('play', onPlay);
      video.removeEventListener('pause', onPause);
      video.removeEventListener('volumechange', onVolume);
      video.removeEventListener('ratechange', onRateChange);
      video.removeEventListener('ended', onEnded);
    };
  }, [session.nextEpisodeId, session.creditsLeadSec, session.isLive]);

  // Progress heartbeat. Live has no meaningful resume position, so it is skipped.
  // The server call is still profile-scoped (anonymous viewers have no profile
  // to POST against — that'd just 401 every interval), but the local-storage
  // mirror always runs regardless of profile: it's the only persistence an
  // anonymous viewer gets, and every viewer gets an instant local fallback.
  useEffect(() => {
    if (session.isLive || session.kind === 'channel') return;

    /**
     * `keepalive` lets the request outlive the page, which sendBeacon would also
     * do — but sendBeacon cannot carry the Authorization header the API needs.
     */
    const report = (surviveUnload: boolean) => {
      const video = videoRef.current;
      if (!video || !video.duration || !Number.isFinite(video.duration)) return;

      const positionSec = Math.floor(video.currentTime);
      const durationSec = Math.floor(video.duration);
      saveLocalProgress(session.kind, session.id, positionSec, durationSec);

      if (!profile) return;
      void api<void>('/progress', {
        method: 'POST',
        keepalive: surviveUnload,
        body: { kind: session.kind as 'movie' | 'episode', id: session.id, positionSec, durationSec },
      }).catch(() => undefined);
    };

    const interval = setInterval(() => {
      if (!videoRef.current?.paused) report(false);
    }, HEARTBEAT_INTERVAL_MS);

    const onVisibility = () => {
      if (document.visibilityState === 'hidden') report(true);
    };
    const onPageHide = () => report(true);

    document.addEventListener('visibilitychange', onVisibility);
    window.addEventListener('pagehide', onPageHide);

    return () => {
      clearInterval(interval);
      document.removeEventListener('visibilitychange', onVisibility);
      window.removeEventListener('pagehide', onPageHide);
      report(true);
    };
  }, [session.kind, session.id, session.isLive, profile]);

  const nudgeControls = useCallback(() => {
    setControlsVisible(true);
    if (idleTimer.current) clearTimeout(idleTimer.current);
    idleTimer.current = setTimeout(() => {
      if (!videoRef.current?.paused && !scrubbingRef.current) setControlsVisible(false);
    }, CONTROLS_IDLE_MS);
  }, []);

  useEffect(() => {
    nudgeControls();
    return () => {
      if (idleTimer.current) clearTimeout(idleTimer.current);
    };
  }, [nudgeControls]);

  const togglePlay = useCallback(() => {
    const video = videoRef.current;
    if (!video) return;
    if (video.paused) void video.play().catch(() => undefined);
    else video.pause();
    nudgeControls();
  }, [nudgeControls]);

  const seekBy = useCallback(
    (delta: number, showControls = true) => {
      const video = videoRef.current;
      if (!video || session.isLive) return;
      video.currentTime = Math.max(0, Math.min(video.duration || 0, video.currentTime + delta));
      if (showControls) nudgeControls();
    },
    [session.isLive, nudgeControls],
  );

  const seekTo = useCallback(
    (value: number) => {
      const video = videoRef.current;
      if (!video || session.isLive) return;
      video.currentTime = value;
      setCurrentTime(value);
      nudgeControls();
    },
    [session.isLive, nudgeControls],
  );

  const changePlaybackRate = useCallback((rate: number) => {
    const video = videoRef.current;
    if (!video) return;
    video.playbackRate = rate;
    setPlaybackRate(rate);
  }, []);

  const changeVolume = useCallback((value: number) => {
    const video = videoRef.current;
    if (!video) return;
    video.volume = value;
    video.muted = value === 0;
  }, []);

  const toggleMute = useCallback(() => {
    const video = videoRef.current;
    if (!video) return;
    video.muted = !video.muted;
  }, []);

  const toggleFullscreen = useCallback(async () => {
    const el = containerRef.current;
    if (!el) return;
    if (document.fullscreenElement) {
      await document.exitFullscreen().catch(() => undefined);
      return;
    }
    if (el.requestFullscreen) {
      await el.requestFullscreen().catch(() => undefined);
      // A phone's fullscreen button means "turn it sideways". Refused outside Android.
      const orientation = screen.orientation as ScreenOrientation & { lock?: (to: string) => Promise<void> };
      if (window.matchMedia(PHONE_UPRIGHT).matches) await orientation.lock?.('landscape').catch(() => undefined);
      return;
    }
    // iOS Safari never implemented the Fullscreen API for arbitrary elements —
    // only <video> supports it, via this iOS-only method.
    const video = videoRef.current as (HTMLVideoElement & { webkitEnterFullscreen?: () => void }) | null;
    video?.webkitEnterFullscreen?.();
  }, []);

  useEffect(() => {
    const video = videoRef.current;
    const onChange = () => setFullscreen(Boolean(document.fullscreenElement));
    // The iOS fallback above enters native video fullscreen, which never fires
    // `fullscreenchange` — it fires these events on the video element instead.
    const onIosBegin = () => setFullscreen(true);
    const onIosEnd = () => setFullscreen(false);
    document.addEventListener('fullscreenchange', onChange);
    video?.addEventListener('webkitbeginfullscreen', onIosBegin);
    video?.addEventListener('webkitendfullscreen', onIosEnd);
    return () => {
      document.removeEventListener('fullscreenchange', onChange);
      video?.removeEventListener('webkitbeginfullscreen', onIosBegin);
      video?.removeEventListener('webkitendfullscreen', onIosEnd);
    };
  }, []);

  const onScrubbingChange = useCallback(
    (active: boolean) => {
      scrubbingRef.current = active;
      if (active) {
        if (idleTimer.current) clearTimeout(idleTimer.current);
        setControlsVisible(true);
      } else {
        nudgeControls();
      }
    },
    [nudgeControls],
  );

  // Phone volume/brightness as of now; the swipes start from these.
  useEffect(() => {
    let alive = true;
    void native?.getState().then((state) => {
      if (alive) deviceRef.current = state;
    });
    return () => {
      alive = false;
    };
  }, [native]);

  // Brightness is only ever overridden inside the player: put the system's back on the way out.
  // Unmount covers in-app navigation; pagehide covers a full page load (a refresh or shared link
  // as the way in), where React never gets to run its cleanup.
  useEffect(() => {
    const reset = () => void native?.resetBrightness();
    window.addEventListener('pagehide', reset);
    return () => {
      window.removeEventListener('pagehide', reset);
      if (meterTimer.current) clearTimeout(meterTimer.current);
      reset();
    };
  }, [native]);

  // The hardware keys and quick settings change these behind our back, so a swipe must start from
  // what the phone says now, not from what it said when the player opened.
  const refreshDevice = useCallback(() => {
    void native?.getState().then((state) => {
      if (!swipeRef.current) deviceRef.current = state;
    });
  }, [native]);

  const handleGesture = useCallback(
    (action: GestureAction) => {
      const video = videoRef.current;
      switch (action.type) {
        case 'toggleControls':
          if (controlsVisible) {
            if (idleTimer.current) clearTimeout(idleTimer.current);
            setControlsVisible(false);
          } else {
            nudgeControls();
          }
          break;
        case 'seek':
          seekBy(action.deltaSec, false);
          break;
        case 'holdStart':
          if (!video || session.isLive) break;
          holdRef.current = { rate: video.playbackRate, paused: video.paused };
          video.playbackRate = HOLD_RATE;
          void video.play().catch(() => undefined);
          if (idleTimer.current) clearTimeout(idleTimer.current);
          setControlsVisible(false);
          setFastForwarding(true);
          break;
        case 'holdEnd': {
          const held = holdRef.current;
          holdRef.current = null;
          setFastForwarding(false);
          if (!video || !held) break;
          video.playbackRate = held.rate;
          if (held.paused) video.pause();
          break;
        }
        case 'swipeStart': {
          if (!native) break;
          const state = deviceRef.current;
          if (action.side === 'right' && !state.volumeControllable) {
            swipeRef.current = null;
            break;
          }
          swipeRef.current = { side: action.side, baseline: action.side === 'left' ? state.brightness : state.volume };
          if (meterTimer.current) clearTimeout(meterTimer.current);
          break;
        }
        case 'swipeMove': {
          const swipe = swipeRef.current;
          if (!swipe || swipe.side !== action.side) break;
          const level = clamp01(swipe.baseline + action.deltaFraction);
          if (swipe.side === 'left') {
            brightnessSender?.(level);
            deviceRef.current = { ...deviceRef.current, brightness: level };
          } else {
            volumeSender?.(level);
            deviceRef.current = { ...deviceRef.current, volume: level };
          }
          setMeter({ side: swipe.side, level });
          break;
        }
        case 'swipeEnd':
          swipeRef.current = null;
          if (meterTimer.current) clearTimeout(meterTimer.current);
          meterTimer.current = setTimeout(() => setMeter(null), METER_HIDE_MS);
          break;
      }
    },
    [controlsVisible, nudgeControls, seekBy, session.isLive, native, volumeSender, brightnessSender],
  );

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      const target = event.target as HTMLElement | null;
      // The scrubber and volume control are <input type="range"> — real text
      // fields (INPUT of any other type, TEXTAREA, SELECT) still opt out, but
      // our own sliders shouldn't silently swallow every shortcut just
      // because the viewer last clicked one to seek or adjust volume.
      const isOwnSlider = target?.tagName === 'INPUT' && (target as HTMLInputElement).type === 'range';
      if (target && !isOwnSlider && ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)) return;

      switch (event.key) {
        case ' ':
        case 'k':
          event.preventDefault();
          togglePlay();
          break;
        case 'ArrowRight':
          event.preventDefault();
          seekBy(SEEK_STEP_SEC);
          break;
        case 'ArrowLeft':
          event.preventDefault();
          seekBy(-SEEK_STEP_SEC);
          break;
        case 'ArrowUp':
          event.preventDefault();
          changeVolume(Math.min(1, (videoRef.current?.volume ?? 1) + 0.1));
          break;
        case 'ArrowDown':
          event.preventDefault();
          changeVolume(Math.max(0, (videoRef.current?.volume ?? 1) - 0.1));
          break;
        case 'm':
          toggleMute();
          break;
        case 'f':
          void toggleFullscreen();
          break;
        case 'Escape':
          if (!document.fullscreenElement) goBack();
          break;
      }
      nudgeControls();
    };

    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [togglePlay, seekBy, changeVolume, toggleMute, toggleFullscreen, nudgeControls, goBack]);

  const loading = (player.buffering || loadingAt !== null) && !player.error;
  const nextCard = nextCardTrigger && session.nextEpisodeId && (
        <NextEpisodeCard
          inline={upright}
          autoAdvance={nextCardTrigger === 'ended'}
          episodeId={session.nextEpisodeId}
          fallbackImage={session.backdropUrl}
          onPlay={() => router.replace(`/watch/episode/${session.nextEpisodeId}`)}
          onDismiss={() => {
            nextCardDismissedRef.current = true;
            setNextCardTrigger(null);
          }}
        />
      );

  return (
    <div
      ref={containerRef}
      className={cn('font-projection relative h-dvh w-full text-bone', upright ? 'flex flex-col bg-night' : 'bg-black')}
      // Real mouse movement only: a touch tap also fires a compatibility mousemove, which would
      // re-show the controls an instant before the tap's own toggle hides them again.
      onPointerMove={(e) => {
        if (e.pointerType === 'mouse') nudgeControls();
      }}
      // Touches on the control bars keep them up; touches on the video are the gesture layer's.
      onPointerDown={(e) => {
        if (!(e.target as HTMLElement).closest('[data-gesture-layer]')) nudgeControls();
      }}
    >
      {/* The video's frame: the top of an upright phone, the whole screen otherwise. */}
      <div className={cn('relative w-full bg-black', upright ? 'aspect-video shrink-0' : 'h-full')}>
      <video
        ref={videoRef}
        className="h-full w-full object-contain"
        playsInline
        autoPlay
        crossOrigin="anonymous"
        poster={session.backdropUrl ?? undefined}
      >
        {session.subtitles.map((track) => (
          <track key={track.language} kind="subtitles" srcLang={track.language} label={track.label} src={track.url} />
        ))}
      </video>

      <GestureLayer
        isLive={session.isLive}
        swipesEnabled={native !== null}
        meter={meter}
        fastForwarding={fastForwarding}
        onGesture={handleGesture}
        onTouchDown={refreshDevice}
        onMouseClick={togglePlay}
      />

      {loading && (
        <div className="pointer-events-none absolute inset-0 grid place-content-center justify-items-center gap-2" role="status">
          <div className="h-14 w-14 animate-spin rounded-full border-4 border-bone/20 border-t-brass-hot" />
          {loadingAt !== null && !session.isLive && (
            <span className="text-xs font-semibold tabular-nums drop-shadow">Loading {formatClock(loadingAt)}</span>
          )}
        </div>
      )}

      {player.error && (
        <div className="absolute inset-0 z-30 grid place-items-center bg-night/90 px-6 text-center">
          <div className="max-w-md space-y-4">
            <h2 className="text-xl font-semibold text-bone">{player.error}</h2>
            <div className="flex justify-center gap-3">
              <button
                onClick={() => void retry()}
                className="focus-brass rounded-full bg-bone px-5 py-2 font-semibold text-night transition hover:bg-white"
              >
                Try again
              </button>
              <button
                onClick={goBack}
                className="focus-brass rounded-full bg-bone/10 px-5 py-2 font-semibold text-bone transition hover:bg-bone/20"
              >
                Go back
              </button>
            </div>
          </div>
        </div>
      )}

      {!upright && nextCard}

      <PlayerControls
        layout={upright ? 'stacked' : sideways ? 'line' : 'full'}
        loading={loading}
        session={session}
        visible={controlsVisible || !playing}
        playing={playing}
        currentTime={currentTime}
        duration={duration}
        volume={volume}
        muted={muted}
        playbackRate={playbackRate}
        fullscreen={fullscreen}
        qualities={player.qualities}
        currentQuality={player.currentQuality}
        subtitleOptions={subtitleTracks.options}
        activeSubtitle={subtitleTracks.active}
        subtitleOffset={subtitleTracks.offset}
        onSubtitleOffset={subtitleTracks.setOffset}
        channelStrip={
          session.kind === 'channel' && channels.length > 1 ? (
            <ChannelStrip
              channels={channels}
              currentId={session.id}
              onPick={(id) => router.replace(`/watch/channel/${id}`)}
            />
          ) : null
        }
        onTogglePlay={togglePlay}
        onSeek={seekTo}
        onSeekBy={seekBy}
        onEpisode={(id) => router.replace(`/watch/episode/${id}`)}
        onScrubbingChange={onScrubbingChange}
        onVolume={changeVolume}
        onToggleMute={toggleMute}
        onPlaybackRate={changePlaybackRate}
        onToggleFullscreen={() => void toggleFullscreen()}
        onQuality={player.setQuality}
        onSubtitleSelect={subtitleTracks.select}
        onBack={goBack}
      />

      <div
        className={cn(
          'pointer-events-none absolute inset-x-0 top-0 h-32 bg-gradient-to-b from-night/85 to-transparent transition-opacity',
          controlsVisible || !playing ? 'opacity-100' : 'opacity-0',
        )}
      />
      </div>

      {upright && (
        <>
          {nextCard}
          <PhoneDetails
            session={session}
            channels={channels}
            onEpisode={(id) => router.replace(`/watch/episode/${id}`)}
            onChannel={(id) => router.replace(`/watch/channel/${id}`)}
          />
        </>
      )}
    </div>
  );
}

export { formatClock };
