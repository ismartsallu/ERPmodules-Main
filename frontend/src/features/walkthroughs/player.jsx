import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { http } from '@/lib/api-client';
import { BrandLogo } from '@/components/layouts/brand';
import { UiIcon, UiSpinner } from '@/components/ui';

const MEDIA = '/videos/';
const WATCHED_KEY = 'erp.walkthroughs.watched';

function loadWatched() {
  try {
    return JSON.parse(localStorage.getItem(WATCHED_KEY) ?? '[]');
  } catch {
    return [];
  }
}

/** Narrated walkthrough videos grouped into role playlists. Public, so people can watch before they have an account. */
export function Walkthroughs() {
  const [searchParams, setSearchParams] = useSearchParams();
  const playerRef = useRef(null);
  const autoplayRef = useRef(false);

  const [manifest, setManifest] = useState(null);
  const [error, setError] = useState(false);
  const [playlistId, setPlaylistId] = useState('');
  const [videoId, setVideoId] = useState('');
  const [time, setTime] = useState(0);
  const [autoNext, setAutoNext] = useState(true);
  const [watched, setWatched] = useState(() => new Set(loadWatched()));

  const playlist = useMemo(
    () => manifest?.playlists.find(p => p.id === playlistId) ?? manifest?.playlists[0],
    [manifest, playlistId],
  );
  const list = useMemo(
    () => (playlist?.videos ?? []).map(id => manifest?.videos[id]).filter(Boolean),
    [playlist, manifest],
  );
  const current = useMemo(() => list.find(v => v.id === videoId) ?? list[0], [list, videoId]);
  const index = useMemo(() => list.indexOf(current), [list, current]);
  const chapter = useMemo(() => {
    const cs = current?.chapters ?? [];
    let i = 0;
    while (i + 1 < cs.length && cs[i + 1].t <= time + 0.2) i++;
    return i;
  }, [current, time]);
  const watchedCount = useMemo(() => list.filter(v => watched.has(v.id)).length, [list, watched]);
  const totalTime = useMemo(() => list.reduce((s, v) => s + v.duration, 0), [list]);

  useEffect(() => {
    let active = true;
    http
      .get(MEDIA + 'manifest.json')
      .then(m => {
        if (!active) return;
        const role = searchParams.get('role');
        const v = searchParams.get('v');
        const pid = m.playlists.some(p => p.id === role) ? role : m.playlists[0]?.id ?? '';
        const pl = m.playlists.find(p => p.id === pid) ?? m.playlists[0];
        const vidList = (pl?.videos ?? []).map(id => m.videos[id]).filter(Boolean);
        const vid = vidList.some(x => x.id === v) ? v : vidList[0]?.id ?? '';
        setManifest(m);
        setPlaylistId(pid);
        setVideoId(vid);
        setTimeout(() => document.querySelector('[aria-pressed=true]')?.scrollIntoView({ block: 'nearest', inline: 'center' }));
      })
      .catch(() => {
        if (active) setError(true);
      });
    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const syncUrl = (nextRole, nextVideo) => {
    const p = {};
    if (nextRole) p.role = nextRole;
    if (nextVideo) p.v = nextVideo;
    setSearchParams(p, { replace: true });
  };

  const choosePlaylist = id => {
    setPlaylistId(id);
    const nextPl = manifest?.playlists.find(p => p.id === id) ?? manifest?.playlists[0];
    const nextList = (nextPl?.videos ?? []).map(x => manifest?.videos[x]).filter(Boolean);
    const nextVid = nextList.some(v => v.id === videoId) ? videoId : nextList[0]?.id ?? '';
    setVideoId(nextVid);
    syncUrl(id, nextVid);
  };

  const open = (id, autoplay = true) => {
    if (id === current?.id) {
      playerRef.current?.play();
      return;
    }
    autoplayRef.current = autoplay;
    setTime(0);
    setVideoId(id);
    syncUrl(playlist?.id, id);
  };

  const step = by => {
    const next = list[index + by];
    if (next) open(next.id);
  };

  const seek = t => {
    const el = playerRef.current;
    if (!el) return;
    el.currentTime = t;
    el.play();
  };

  const onTime = () => setTime(playerRef.current?.currentTime ?? 0);

  const onLoaded = () => {
    if (autoplayRef.current) {
      playerRef.current?.play().catch(() => {});
    }
    autoplayRef.current = false;
  };

  const markWatched = id => {
    const s = new Set(watched);
    s.add(id);
    setWatched(s);
    try {
      localStorage.setItem(WATCHED_KEY, JSON.stringify([...s]));
    } catch {
      /* storage blocked */
    }
  };

  const onEnded = () => {
    if (current?.id) markWatched(current.id);
    if (autoNext) step(1);
  };

  const clock = s => {
    const m = Math.floor(s / 60);
    const sec = Math.floor(s % 60);
    return `${m}:${sec.toString().padStart(2, '0')}`;
  };

  return (
    <div className="walkthroughs-page min-h-screen bg-[var(--ui-background)] text-[var(--ui-text)]">
      <style>{`
        .walkthroughs-page .nav-btn { display: inline-flex; height: 36px; align-items: center; gap: 6px; padding: 0 12px; border-radius: 8px; cursor: pointer;
          border: 1px solid var(--ui-border); background: var(--ui-surface); color: var(--ui-text); font: 500 13px var(--font); }
        .walkthroughs-page .nav-btn:hover:not(:disabled) { background: var(--ui-hover); }
        .walkthroughs-page .nav-btn:disabled { opacity: .45; cursor: default; }
      `}</style>
      <header className="sticky top-0 z-10 border-b border-[var(--ui-border)] bg-[var(--ui-surface)]">
        <div className="mx-auto flex h-16 max-w-[1320px] items-center gap-4 px-4 sm:px-6">
          <Link to="/" className="hover:no-underline" aria-label="ERP Modules home">
            <BrandLogo size={22} />
          </Link>
          <span className="h-6 w-px bg-[var(--ui-border)] max-sm:hidden"></span>
          <span className="text-[15px] font-semibold max-sm:hidden">Walkthroughs</span>
          <Link
            to="/"
            className="ms-auto inline-flex h-9 items-center gap-2 rounded-lg border border-[var(--ui-border)] px-3 text-[13px] font-medium text-[var(--ui-text)] hover:bg-[var(--ui-hover)] hover:no-underline"
          >
            Open the ERP <UiIcon name="arrow-right" />
          </Link>
        </div>
      </header>

      {error ? (
        <p className="mx-auto max-w-[1320px] p-6 text-[var(--ui-danger-text)]" role="alert">
          The walkthrough list could not be loaded. Refresh the page to try again.
        </p>
      ) : !manifest ? (
        <div className="grid place-items-center p-16">
          <UiSpinner />
        </div>
      ) : (
        <main className="mx-auto max-w-[1320px] px-4 pb-16 pt-6 sm:px-6">
          <h1 className="m-0 text-[24px] font-bold tracking-tight">Walkthrough videos</h1>
          <p className="mb-4 mt-1 text-[14px] text-[var(--ui-text-muted)]">
            Pick your role to see the videos for your job. Each video has chapters and captions.
          </p>

          <div className="-mx-4 mb-6 overflow-x-auto px-4 sm:mx-0 sm:px-0" role="group" aria-label="Choose a role">
            <div className="flex w-max gap-2">
              {manifest.playlists.map(p => (
                <button
                  key={p.id}
                  type="button"
                  onClick={() => choosePlaylist(p.id)}
                  aria-pressed={p.id === playlist?.id}
                  className={`h-9 cursor-pointer whitespace-nowrap rounded-full border px-4 text-[13px] font-medium transition-colors ${
                    p.id === playlist?.id
                      ? 'border-[var(--ui-primary)] bg-[var(--ui-primary)] text-[var(--ui-primary-contrast)]'
                      : 'border-[var(--ui-border)] bg-[var(--ui-surface)] text-[var(--ui-text)] hover:bg-[var(--ui-hover)]'
                  }`}
                >
                  {p.role}
                </button>
              ))}
            </div>
          </div>

          <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_360px]">
            <section className="min-w-0">
              {current && (
                <>
                  <div className="overflow-hidden rounded-[var(--ui-radius-lg)] bg-black shadow-[var(--ui-shadow-md)]">
                    <video
                      ref={playerRef}
                      className="block aspect-video w-full"
                      controls
                      preload="metadata"
                      playsInline
                      crossOrigin="anonymous"
                      src={MEDIA + current.id + '.mp4'}
                      poster={MEDIA + current.id + '.jpg'}
                      onTimeUpdate={onTime}
                      onLoadedData={onLoaded}
                      onEnded={onEnded}
                    >
                      <track kind="captions" srcLang="en" label="English" src={MEDIA + current.id + '.vtt'} default />
                    </video>
                  </div>

                  <div className="mt-4 flex flex-wrap items-start gap-3">
                    <div className="min-w-0 flex-1">
                      <span className="text-[12px] font-semibold uppercase tracking-wide text-[var(--ui-primary)]">
                        {current.module}
                      </span>
                      <h2 className="m-0 mt-1 text-[20px] font-bold tracking-tight">{current.title}</h2>
                      <p className="mb-0 mt-1.5 text-[14px] leading-relaxed text-[var(--ui-text-muted)]">{current.summary}</p>
                    </div>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        className="nav-btn"
                        disabled={index <= 0}
                        onClick={() => step(-1)}
                        aria-label="Previous video"
                      >
                        <UiIcon name="chevron-left" /> Previous
                      </button>
                      <button
                        type="button"
                        className="nav-btn"
                        disabled={index >= list.length - 1}
                        onClick={() => step(1)}
                        aria-label="Next video"
                      >
                        Next <UiIcon name="chevron-right" />
                      </button>
                    </div>
                  </div>
                  <label className="mt-3 inline-flex cursor-pointer items-center gap-2 text-[13px] text-[var(--ui-text-muted)]">
                    <input type="checkbox" checked={autoNext} onChange={() => setAutoNext(!autoNext)} /> Play the next video
                    automatically
                  </label>

                  <h3 className="mb-2 mt-6 text-[14px] font-semibold">Chapters</h3>
                  <ol className="m-0 grid list-none gap-1 p-0 sm:grid-cols-2">
                    {current.chapters.map((c, i) => (
                      <li key={c.t}>
                        <button
                          type="button"
                          onClick={() => seek(c.t)}
                          aria-current={i === chapter ? 'true' : undefined}
                          className={`flex w-full cursor-pointer items-center gap-3 rounded-lg border-0 px-3 py-2 text-start text-[13px] transition-colors ${
                            i === chapter
                              ? 'bg-[var(--ui-primary-soft)] font-semibold text-[var(--ui-primary)]'
                              : 'bg-transparent text-[var(--ui-text)] hover:bg-[var(--ui-hover)]'
                          }`}
                        >
                          <span className="w-11 shrink-0 tabular-nums text-[var(--ui-text-muted)]">{clock(c.t)}</span>
                          <span className="min-w-0">{c.title}</span>
                        </button>
                      </li>
                    ))}
                  </ol>
                </>
              )}
            </section>

            <aside className="min-w-0 self-start rounded-[var(--ui-radius-lg)] border border-[var(--ui-border)] bg-[var(--ui-surface)] lg:sticky lg:top-24">
              <div className="border-b border-[var(--ui-border)] p-4">
                <h2 className="m-0 text-[15px] font-semibold">{playlist?.role} playlist</h2>
                <p className="mb-2 mt-1 text-[13px] text-[var(--ui-text-muted)]">{playlist?.description}</p>
                <p className="m-0 text-[12px] text-[var(--ui-text-muted)]">
                  {watchedCount} of {list.length} watched · {clock(totalTime)} in total
                </p>
              </div>
              <ol className="m-0 list-none p-2">
                {list.map((v, i) => (
                  <li key={v.id}>
                    <button
                      type="button"
                      onClick={() => open(v.id)}
                      aria-current={v.id === current?.id ? 'true' : undefined}
                      className={`flex w-full cursor-pointer items-center gap-3 rounded-lg border-0 p-2 text-start transition-colors ${
                        v.id === current?.id ? 'bg-[var(--ui-primary-soft)]' : 'bg-transparent hover:bg-[var(--ui-hover)]'
                      }`}
                    >
                      <span className="relative shrink-0">
                        <img
                          src={MEDIA + v.id + '.jpg'}
                          alt=""
                          width="112"
                          height="63"
                          loading="lazy"
                          className="block h-[63px] w-[112px] rounded-md object-cover"
                        />
                        <span className="absolute bottom-1 end-1 rounded bg-black/75 px-1 text-[11px] tabular-nums text-white">
                          {clock(v.duration)}
                        </span>
                      </span>
                      <span className="min-w-0 flex-1">
                        <span className="block text-[11.5px] text-[var(--ui-text-muted)]">
                          {i + 1} · {v.module}
                        </span>
                        <span className="block text-[13px] font-medium leading-snug text-[var(--ui-text)]">{v.title}</span>
                      </span>
                      {watched.has(v.id) && (
                        <UiIcon name="check-circle" className="shrink-0 text-[var(--ui-success)]" aria-label="Watched" />
                      )}
                    </button>
                  </li>
                ))}
              </ol>
            </aside>
          </div>
        </main>
      )}
    </div>
  );
}
