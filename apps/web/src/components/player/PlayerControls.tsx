'use client';

import { useEffect, useRef, useState } from 'react';
import type { PlaybackSession } from '@ott/shared';
import type { HlsQuality } from '@/lib/use-hls-player';
import type { SubtitleOption } from '@/lib/use-subtitle-tracks';
import { cn, formatClock } from '@/lib/format';
import { timeFromPointer } from '@/lib/scrub';
import { formatOffset } from '@/lib/subtitle-offset';
import { Sheet } from '@/projection/Sheet';
import { LiveDot } from '@/projection/ui';
import {
  ArrowLeftIcon,
  BackTenIcon,
  ForwardTenIcon,
  FullscreenExitIcon,
  FullscreenIcon,
  MuteIcon,
  NextEpisodeIcon,
  PauseIcon,
  PlayIcon,
  PreviousEpisodeIcon,
  SettingsIcon,
  VolumeIcon,
} from '@/components/icons';

const PLAYBACK_RATES = [1, 1.25, 1.5, 1.75, 2];
const OFFSET_STEP_SEC = 0.5;

interface Props {
  /** `stacked`: an upright phone. `line`: a phone turned sideways. `full`: everything wider. */
  layout: 'full' | 'stacked' | 'line';
  /** A jump or stall is loading: the big play button gives way to the spinner. */
  loading: boolean;
  session: PlaybackSession;
  visible: boolean;
  playing: boolean;
  currentTime: number;
  duration: number;
  volume: number;
  muted: boolean;
  playbackRate: number;
  fullscreen: boolean;
  qualities: HlsQuality[];
  currentQuality: number;
  subtitleOptions: SubtitleOption[];
  activeSubtitle: number | null;
  subtitleOffset: number;
  onSubtitleOffset: (seconds: number) => void;
  /** Live only: the channel strip, when there is more than one channel. */
  channelStrip: React.ReactNode;
  onTogglePlay: () => void;
  onSeek: (value: number) => void;
  onSeekBy: (delta: number) => void;
  onEpisode: (id: string) => void;
  onScrubbingChange: (active: boolean) => void;
  onVolume: (value: number) => void;
  onToggleMute: () => void;
  onPlaybackRate: (rate: number) => void;
  onToggleFullscreen: () => void;
  onQuality: (index: number) => void;
  onSubtitleSelect: (index: number | null) => void;
  onBack: () => void;
}

export function PlayerControls(props: Props) {
  const {
    session,
    visible,
    playing,
    currentTime,
    duration,
    volume,
    muted,
    playbackRate,
    fullscreen,
    qualities,
    currentQuality,
    subtitleOptions,
    activeSubtitle,
    subtitleOffset,
    channelStrip,
    layout,
  } = props;
  const stacked = layout === 'stacked';
  const line = layout === 'line';
  const phone = stacked || line;

  const [panelOpen, setPanelOpen] = useState(false);
  const [stripOpen, setStripOpen] = useState(true);
  const trackRef = useRef<HTMLDivElement>(null);
  // Where the finger is on the timeline while dragging; null when not scrubbing. The video itself
  // only seeks on release, so dragging never makes the HLS player reload dozens of times.
  const [scrubTime, setScrubTime] = useState<number | null>(null);
  const [hovering, setHovering] = useState(false);
  const scrubbing = scrubTime !== null;
  const shownTime = scrubTime ?? currentTime;
  const progress = duration > 0 ? Math.min(100, (shownTime / duration) * 100) : 0;
  const timeAt = (clientX: number) =>
    timeFromPointer(clientX, trackRef.current?.getBoundingClientRect() ?? { left: 0, width: 0 }, duration);

  const subtitleLabel = subtitleOptions.find((t) => t.index === activeSubtitle)?.label ?? 'Off';
  const height = qualities.find((q) => q.index === currentQuality)?.height;
  const qualityLabel = height ? `${height}p` : 'Auto';

  // The controls must not fade out from under an open panel, and Escape closes it
  // before it leaves the player (captured, so the player never sees the key).
  const { onScrubbingChange } = props;
  useEffect(() => {
    if (!panelOpen) return;
    onScrubbingChange(true);
    const onKey = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return;
      event.stopImmediatePropagation();
      setPanelOpen(false);
    };
    window.addEventListener('keydown', onKey, true);
    return () => {
      window.removeEventListener('keydown', onKey, true);
      onScrubbingChange(false);
    };
  }, [panelOpen, onScrubbingChange]);

  // A tap on the picture hides the controls; the panel goes with them.
  useEffect(() => {
    if (!visible) setPanelOpen(false);
  }, [visible]);

  const playButton = (
    <ControlButton onClick={props.onTogglePlay} label={playing ? 'Pause' : 'Play'}>
      {playing ? <PauseIcon className="h-6 w-6 md:h-7 md:w-7" /> : <PlayIcon className="h-6 w-6 md:h-7 md:w-7" />}
    </ControlButton>
  );
  const previousButton = (
    <ControlButton
      onClick={() => session.previousEpisodeId && props.onEpisode(session.previousEpisodeId)}
      label="Previous episode"
      disabled={!session.previousEpisodeId}
    >
      <PreviousEpisodeIcon className="h-5 w-5 md:h-6 md:w-6" />
    </ControlButton>
  );
  const nextButton = (
    <ControlButton
      onClick={() => session.nextEpisodeId && props.onEpisode(session.nextEpisodeId)}
      label="Next episode"
      disabled={!session.nextEpisodeId}
    >
      <NextEpisodeIcon className="h-5 w-5 md:h-6 md:w-6" />
    </ControlButton>
  );
  const episodeButtons = session.kind === 'episode' && (
    <>
      {previousButton}
      {nextButton}
    </>
  );

  const timeline = (
    <div
      ref={trackRef}
      role="slider"
      tabIndex={0}
      aria-label="Seek"
      aria-valuemin={0}
      aria-valuemax={Math.round(duration)}
      aria-valuenow={Math.round(shownTime)}
      aria-valuetext={`${formatClock(shownTime)} of ${formatClock(duration)}`}
      className={cn(
        'relative flex h-8 cursor-pointer touch-none items-center',
        line ? 'min-w-0 flex-1' : 'mb-1',
        visible && 'pointer-events-auto',
      )}
      onPointerEnter={() => setHovering(true)}
      onPointerLeave={() => setHovering(false)}
      onPointerDown={(e) => {
        try {
          e.currentTarget.setPointerCapture(e.pointerId);
        } catch {
          /* pointer already gone */
        }
        setScrubTime(timeAt(e.clientX));
        props.onScrubbingChange(true);
      }}
      onPointerMove={(e) => {
        if (e.currentTarget.hasPointerCapture(e.pointerId)) setScrubTime(timeAt(e.clientX));
      }}
      onPointerUp={(e) => {
        if (!e.currentTarget.hasPointerCapture(e.pointerId)) return;
        const target = timeAt(e.clientX);
        setScrubTime(null);
        props.onScrubbingChange(false);
        props.onSeek(target);
      }}
      onPointerCancel={() => {
        setScrubTime(null);
        props.onScrubbingChange(false);
      }}
    >
      <div
        className={cn(
          'w-full overflow-hidden rounded-full bg-bone/20 transition-[height] duration-150',
          scrubbing || hovering ? 'h-2' : 'h-1',
        )}
      >
        <div className="h-full rounded-full bg-brass-hot" style={{ width: `${progress}%` }} />
      </div>
      <div
        className={cn(
          'pointer-events-none absolute top-1/2 -translate-x-1/2 -translate-y-1/2 rounded-full bg-brass-hot shadow transition-[width,height,opacity] duration-150',
          scrubbing ? 'h-5 w-5 opacity-100' : hovering ? 'h-3.5 w-3.5 opacity-100' : 'h-3.5 w-3.5 opacity-0',
        )}
        style={{ left: `${progress}%` }}
      />
      {scrubbing && (
        <div
          className="label-mono pointer-events-none absolute bottom-full mb-1 -translate-x-1/2 bg-night/90 px-2.5 py-1 text-sm tabular-nums text-bone"
          style={{ left: `${Math.min(96, Math.max(4, progress))}%` }}
        >
          {formatClock(shownTime)}
        </div>
      )}
    </div>
  );

  const settings = (
    <>
      {subtitleOptions.length > 0 && (
        <div className="flex min-w-48 flex-col">
          <PanelHead>Subtitles</PanelHead>
          <Option label="Off" active={activeSubtitle === null} onClick={() => props.onSubtitleSelect(null)} />
          {subtitleOptions.map((t) => (
            <Option
              key={t.index}
              label={t.label}
              active={activeSubtitle === t.index}
              onClick={() => props.onSubtitleSelect(t.index)}
            />
          ))}
          {activeSubtitle !== null && (
            <>
              <PanelHead className="mt-3">Timing</PanelHead>
              <div className="flex items-center gap-2">
                <Step
                  label="Show subtitles sooner"
                  onClick={() => props.onSubtitleOffset(subtitleOffset - OFFSET_STEP_SEC)}
                >
                  −
                </Step>
                <span className="min-w-16 text-center tabular-nums" aria-live="polite">
                  {formatOffset(subtitleOffset)}
                </span>
                <Step
                  label="Show subtitles later"
                  onClick={() => props.onSubtitleOffset(subtitleOffset + OFFSET_STEP_SEC)}
                >
                  +
                </Step>
                {subtitleOffset !== 0 && (
                  <button
                    onClick={() => props.onSubtitleOffset(0)}
                    className="focus-brass rounded-full px-2 py-1 text-brass"
                  >
                    Reset
                  </button>
                )}
              </div>
            </>
          )}
        </div>
      )}

      {qualities.length > 1 && (
        <div className="flex min-w-24 flex-col">
          <PanelHead>Quality</PanelHead>
          <Option label="Auto" active={currentQuality === -1} onClick={() => props.onQuality(-1)} />
          {qualities.map((q) => (
            <Option
              key={q.index}
              label={`${q.height}p`}
              active={currentQuality === q.index}
              onClick={() => props.onQuality(q.index)}
            />
          ))}
        </div>
      )}

      {!session.isLive && (
        <div className="flex min-w-24 flex-col">
          <PanelHead>Speed</PanelHead>
          {PLAYBACK_RATES.map((rate) => (
            <Option
              key={rate}
              label={`${rate}×`}
              active={playbackRate === rate}
              onClick={() => props.onPlaybackRate(rate)}
            />
          ))}
        </div>
      )}
    </>
  );

  return (
    /*
     * The root spans the whole player but must never receive pointer events:
     * it sits above the video and the error overlay, and would otherwise
     * swallow every click aimed at them. Only the two bars are interactive.
     */
    <div
      className={cn(
        'pointer-events-none absolute inset-0 z-20 flex flex-col justify-between transition-opacity duration-300',
        visible ? 'opacity-100' : 'opacity-0',
      )}
    >
      <header className={cn('flex items-start gap-4', phone ? 'p-2' : 'p-5 md:p-7')}>
        <button
          onClick={props.onBack}
          aria-label="Back"
          className={cn(
            'focus-brass glass rounded-full p-2.5 transition hover:text-brass-hot',
            visible && 'pointer-events-auto',
          )}
        >
          <ArrowLeftIcon className="h-6 w-6" />
        </button>
        <div className={cn('min-w-0 pt-1', stacked && 'hidden')}>
          <h1 className="truncate text-lg font-medium tracking-[-0.025em] text-bone drop-shadow md:text-2xl">{session.title}</h1>
          {session.subtitle && <p className="truncate text-sm text-ash">{session.subtitle}</p>}
        </div>
        {session.isLive && !stacked && (
          <span className="glass ml-auto flex shrink-0 items-center gap-1.5 rounded-full px-3 py-1.5 text-xs text-brass-hot">
            <LiveDot />
            Live
          </span>
        )}
      </header>

      {/* Only the timeline and the button row take touches. The gradient padding around them must
          stay transparent to pointer events, or on a landscape phone it would swallow most of the
          screen and double-tap/hold/swipe would only work in a thin middle band while controls show. */}
      <div
        className={cn(
          'flex min-h-0 flex-col justify-end gap-3 bg-gradient-to-t from-night/80 to-transparent',
          stacked ? 'gap-0 px-3' : 'p-3 pt-10 md:p-6 md:pt-16',
        )}
      >
        {panelOpen && !phone && (
          <div
            role="group"
            aria-label="Playback settings"
            className={cn(
              'glass no-scrollbar flex max-w-full flex-wrap gap-x-8 gap-y-4 self-end overflow-y-auto rounded-2xl p-5 text-sm',
              visible && 'pointer-events-auto',
            )}
          >
            {settings}
          </div>
        )}
        {panelOpen && phone && (
          <Sheet label="Subtitles and speed" onClose={() => setPanelOpen(false)} className="pointer-events-auto">
            <div className="flex flex-wrap gap-x-8 gap-y-4 pb-2 text-sm [&_button[aria-pressed]]:min-h-11">{settings}</div>
          </Sheet>
        )}

        {channelStrip && stripOpen && !stacked && !panelOpen && (
          <div className={cn('min-w-0', visible && 'pointer-events-auto')}>{channelStrip}</div>
        )}

        {stacked ? (
          <div className={cn(visible && 'pointer-events-auto')}>
            <div className="flex items-center gap-1">
              <span className="mr-auto text-[0.6875rem] tabular-nums text-bone/90 drop-shadow">
                {session.isLive ? 'Live' : `${formatClock(shownTime)} / ${formatClock(duration)}`}
              </span>
              <ControlButton onClick={() => setPanelOpen(true)} label="Subtitles and speed">
                <SettingsIcon className="h-5 w-5" />
              </ControlButton>
              <ControlButton onClick={props.onToggleFullscreen} label="Fullscreen">
                <FullscreenIcon className="h-5 w-5" />
              </ControlButton>
            </div>
            {!session.isLive && timeline}
          </div>
        ) : line ? (
          <div className={cn('flex min-w-0 items-center gap-2', visible && 'pointer-events-auto')}>
            {playButton}
            {episodeButtons}
            {session.isLive ? (
              <span className="mr-auto text-xs text-[#b8afa3]">Live</span>
            ) : (
              <>
                <span className="shrink-0 text-xs tabular-nums">{formatClock(shownTime)}</span>
                {timeline}
                <span className="shrink-0 text-xs tabular-nums text-[#b8afa3]">{formatClock(duration)}</span>
              </>
            )}
            {channelStrip && (
              <Pill on={stripOpen} onClick={() => setStripOpen((open) => !open)}>
                Channels
              </Pill>
            )}
            <ControlButton onClick={() => setPanelOpen(true)} label="Subtitles and speed">
              <SettingsIcon className="h-5 w-5" />
            </ControlButton>
            <ControlButton onClick={props.onToggleFullscreen} label="Fullscreen">
              {fullscreen ? <FullscreenExitIcon className="h-5 w-5" /> : <FullscreenIcon className="h-5 w-5" />}
            </ControlButton>
          </div>
        ) : (
        <div className={cn('glass rounded-2xl px-3 py-2.5 md:px-5 md:py-3.5', visible && 'pointer-events-auto')}>
        {!session.isLive && timeline}

        <div className={cn('flex min-w-0 items-center gap-1.5 sm:gap-3 md:gap-5', visible && 'pointer-events-auto')}>
          {playButton}
          {episodeButtons}

          {/* On a phone, double-tapping either side of the picture replaces these two. */}
          {!session.isLive && (
            <div className="hidden items-center gap-3 sm:flex md:gap-5">
              <ControlButton onClick={() => props.onSeekBy(-10)} label="Back 10 seconds">
                <BackTenIcon className="h-5 w-5 md:h-6 md:w-6" />
              </ControlButton>
              <ControlButton onClick={() => props.onSeekBy(10)} label="Forward 10 seconds">
                <ForwardTenIcon className="h-5 w-5 md:h-6 md:w-6" />
              </ControlButton>
            </div>
          )}

          {/* Volume slider needs hover to reveal and is fiddly on a touchscreen anyway — hardware
              volume buttons already control it there, so only the mute toggle shows below sm. */}
          <div className="group/vol flex items-center gap-2">
            <ControlButton onClick={props.onToggleMute} label={muted ? 'Unmute' : 'Mute'}>
              {muted || volume === 0 ? (
                <MuteIcon className="h-5 w-5 md:h-6 md:w-6" />
              ) : (
                <VolumeIcon className="h-5 w-5 md:h-6 md:w-6" />
              )}
            </ControlButton>
            <input
              type="range"
              className="scrubber hidden h-1 w-0 rounded-full bg-bone/25 opacity-0 transition-all duration-200 sm:block group-hover/vol:w-24 group-hover/vol:opacity-100 focus:w-24 focus:opacity-100"
              min={0}
              max={1}
              step={0.05}
              value={muted ? 0 : volume}
              onChange={(e) => props.onVolume(Number(e.target.value))}
              onPointerUp={(e) => e.currentTarget.blur()}
              aria-label="Volume"
            />
          </div>

          <span className="shrink-0 text-xs tabular-nums text-[#b8afa3]">
            {session.isLive ? 'Live' : `${formatClock(currentTime)} / ${formatClock(duration)}`}
          </span>

          <div className="ml-auto flex shrink-0 items-center gap-1.5 md:gap-2">
            {channelStrip && (
              <Pill on={stripOpen} onClick={() => setStripOpen((open) => !open)}>
                Channels
              </Pill>
            )}
            {/* Each names its current value; a phone has room for one button only. */}
            <div className="hidden items-center gap-2 sm:flex">
              {subtitleOptions.length > 0 && (
                <Pill on={panelOpen} onClick={() => setPanelOpen((open) => !open)}>
                  Subtitles: {subtitleLabel}
                </Pill>
              )}
              {qualities.length > 1 && (
                <Pill on={panelOpen} onClick={() => setPanelOpen((open) => !open)}>
                  {qualityLabel}
                </Pill>
              )}
              {!session.isLive && (
                <Pill on={panelOpen} onClick={() => setPanelOpen((open) => !open)}>
                  {playbackRate}×
                </Pill>
              )}
            </div>
            <div className="sm:hidden">
              <ControlButton onClick={() => setPanelOpen((open) => !open)} label="Settings">
                <SettingsIcon className="h-5 w-5" />
              </ControlButton>
            </div>

            <ControlButton onClick={props.onToggleFullscreen} label="Fullscreen">
              {fullscreen ? (
                <FullscreenExitIcon className="h-5 w-5 md:h-6 md:w-6" />
              ) : (
                <FullscreenIcon className="h-5 w-5 md:h-6 md:w-6" />
              )}
            </ControlButton>
          </div>
        </div>
        </div>
        )}
      </div>

      {stacked && !props.loading && (
        <div className={cn('absolute inset-x-0 top-1/2 flex -translate-y-1/2 items-center justify-center gap-5', visible && 'pointer-events-auto')}>
          {session.kind === 'episode' && previousButton}
          {!session.isLive && (
            <ControlButton onClick={() => props.onSeekBy(-10)} label="Back 10 seconds">
              <BackTenIcon className="h-7 w-7" />
            </ControlButton>
          )}
          <span className="rounded-full bg-night/60 p-1.5">{playButton}</span>
          {!session.isLive && (
            <ControlButton onClick={() => props.onSeekBy(10)} label="Forward 10 seconds">
              <ForwardTenIcon className="h-7 w-7" />
            </ControlButton>
          )}
          {session.kind === 'episode' && nextButton}
        </div>
      )}
    </div>
  );
}

function Pill({ on, onClick, children }: { on: boolean; onClick: () => void; children: React.ReactNode }) {
  return (
    <button
      onClick={onClick}
      aria-expanded={on}
      className={cn(
        'focus-brass max-w-48 truncate rounded-full px-3.5 py-1.5 text-[0.8125rem] transition',
        on ? 'bg-bone text-night' : 'bg-bone/10 text-bone hover:bg-bone/20',
      )}
    >
      {children}
    </button>
  );
}

function PanelHead({ className, children }: { className?: string; children: React.ReactNode }) {
  return <h3 className={cn('mb-1 text-xs text-brass', className)}>{children}</h3>;
}

function Step({ label, onClick, children }: { label: string; onClick: () => void; children: React.ReactNode }) {
  return (
    <button
      onClick={onClick}
      aria-label={label}
      title={label}
      className="focus-brass grid size-9 place-items-center rounded-full bg-bone/10 text-base transition hover:bg-bone/20"
    >
      {children}
    </button>
  );
}

function ControlButton({
  onClick,
  label,
  disabled,
  children,
}: {
  onClick: () => void;
  label: string;
  disabled?: boolean;
  children: React.ReactNode;
}) {
  return (
    <button
      onClick={onClick}
      aria-label={label}
      title={label}
      disabled={disabled}
      className="focus-brass rounded-full p-1.5 text-bone/90 transition hover:scale-110 hover:text-brass-hot disabled:cursor-default disabled:opacity-40 disabled:hover:scale-100 disabled:hover:text-bone/90"
    >
      {children}
    </button>
  );
}

function Option({ label, active, onClick }: { label: string; active: boolean; onClick: () => void }) {
  return (
    <button
      onClick={onClick}
      aria-pressed={active}
      className={cn(
        'focus-brass flex items-center gap-2.5 rounded-full py-1 pr-2 text-left transition hover:text-bone',
        active ? 'text-bone' : 'text-[#b8afa3]',
      )}
    >
      <span
        aria-hidden
        className={cn('size-3 shrink-0 rounded-full border', active ? 'border-brass bg-brass' : 'border-ash-dim')}
      />
      {label}
    </button>
  );
}
