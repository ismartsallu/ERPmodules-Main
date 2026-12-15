import { useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { AGING_BUCKETS } from '@/features/payables/inquiry/ap-shared';
import { useAuth } from '@/lib/auth';
import { http } from '@/lib/api-client';
import { UiIcon, fmtNumber } from '@/components/ui';
import { GROUP_ICONS, store, visibleMenu } from './shell';

const STATUSES = [
  { key: 'Draft', label: 'Draft', color: '#94a3b8' },
  { key: 'PendingApproval', label: 'Pending', color: '#f59e0b' },
  { key: 'Approved', label: 'Approved', color: '#0ea5e9' },
  { key: 'Posted', label: 'Posted', color: '#2563eb' },
  { key: 'Rejected', label: 'Rejected', color: '#ef4444' },
];
const TONES = ['#2563eb', '#7c3aed', '#059669', '#ea580c', '#0891b2', '#db2777', '#4f46e5', '#ca8a04'];
const PAGE_ICONS = [
  [/^new /i, 'plus-circle'], [/hold/i, 'pause'], [/approv|workflow|inbox/i, 'check-square'], [/upload|import/i, 'upload'], [/invoice|memo|bill/i, 'file'],
  [/budget|fund/i, 'wallet'], [/payment|payroll|salar|loan|wps|pay /i, 'wallet'], [/receipt|receiv|inbound/i, 'inbox'],
  [/supplier|customer|employee|user|people|org chart|role/i, 'users'], [/period|calendar|leave|time|attendance|overtime|shift|holiday/i, 'calendar'],
  [/report|aging|analy|dashboard|inquiry|balance|statement|performance|register|history|position/i, 'chart-bar'],
  [/setup|setting|type|rule|config|sequence|lookup|field|grade|component|structure/i, 'cog'], [/order|requisition|rfq|quot|agreement|blanket/i, 'file-edit'],
  [/item|stock|on-hand|on hand|lot|serial|count|physical|min-max|cost|uom/i, 'box'], [/journal|ledger|account|chart/i, 'book'],
  [/transfer|ship|move|transaction/i, 'send'], [/bank|cash/i, 'building'], [/tax|vat|wht|zatca/i, 'percentage'], [/price|discount/i, 'tag'],
  [/revaluation|rate|currenc/i, 'globe'], [/close/i, 'lock'], [/collection|dunning|dispute/i, 'clock'], [/settlement|eosb/i, 'flag'],
];

/** Home: the user's applications (menu groups) with their pages, key figures and two charts. */
export function Home() {
  const auth = useAuth();
  const stripRef = useRef(null);

  const [counts, setCounts] = useState(null);
  const [approvals, setApprovals] = useState(null);
  const [onHold, setOnHold] = useState(null);
  const [openPos, setOpenPos] = useState(null);
  const [aging, setAging] = useState(null);
  const [ar, setAr] = useState(null);
  const [picked, setPicked] = useState(() => store.get('home.app') ?? '');
  const [q, setQ] = useState('');
  const [hideInsight, setHideInsight] = useState(false);

  const total = useMemo(() => Object.values(counts ?? {}).reduce((a, b) => a + b, 0), [counts]);
  const max = useMemo(() => Math.max(0, ...Object.values(counts ?? {})), [counts]);
  const chartLabel = useMemo(
    () => 'Journals by status: ' + STATUSES.map(s => `${s.label} ${counts?.[s.key] ?? 0}`).join(', '),
    [counts],
  );

  const apps = useMemo(
    () =>
      visibleMenu(auth)
        .flatMap(s => s.groups.filter(g => g.label !== 'Help' && g.label !== 'My Account').map(g => ({ g, section: s.label })))
        .map(({ g, section }, i) => ({
          key: g.label,
          label: g.label,
          section,
          icon: g.icon ?? GROUP_ICONS[g.label] ?? 'folder',
          tone: TONES[i % TONES.length],
          items: g.items,
        })),
    [auth],
  );

  const app = useMemo(() => apps.find(a => a.key === picked) ?? apps[0] ?? null, [apps, picked]);
  const pages = useMemo(() => {
    const t = q.trim().toLowerCase();
    return (app?.items ?? []).filter(i => !t || i.label.toLowerCase().includes(t));
  }, [app, q]);

  const kpis = useMemo(
    () =>
      [
        ...(auth.can('WF.USE') ? [{ label: 'My approvals', value: approvals, hint: 'Waiting for you', icon: 'inbox', tone: '#2563eb', link: '/workflow/inbox' }] : []),
        ...(auth.can('GL.VIEW')
          ? [{
              label: 'Journals pending',
              value: counts ? (counts['PendingApproval'] ?? 0) + (counts['Draft'] ?? 0) : null,
              hint: 'Draft or awaiting approval',
              icon: 'book',
              tone: '#d97706',
              link: '/gl/journals',
            }]
          : []),
        ...(auth.can('PO.VIEW')
          ? [{ label: 'Open purchase orders', value: openPos, hint: 'Approved, not yet closed', icon: 'file-edit', tone: '#059669', link: '/po/orders' }]
          : []),
        ...(auth.can('AP.VIEW')
          ? [{ label: 'Invoices on hold', value: onHold, hint: 'Need release before payment', icon: 'exclamation-circle', tone: '#dc2626', link: '/ap/holds' }]
          : []),
        ...(auth.can('AR.VIEW')
          ? [{
              label: 'Open receivables',
              value: ar ? Math.round(ar.openAr) : null,
              hint: ar ? `${ar.overduePct}% overdue, DSO ${ar.dso} days` : 'Customer balances',
              icon: 'chart-bar',
              tone: '#0891b2',
              link: '/ar/dashboard',
            }]
          : []),
      ].slice(0, 3),
    [auth, approvals, counts, openPos, onHold, ar],
  );

  const insight = useMemo(() => {
    if (hideInsight) return null;
    if (ar && ar.overduePct >= 20) {
      return { text: `${ar.overduePct}% of open receivables are overdue; days sales outstanding is ${ar.dso}.`, link: '/ar/dashboard' };
    }
    const late = aging ? aging.buckets.slice(1).reduce((x, y) => x + y, 0) : 0;
    if (aging && aging.total > 0 && late > 0) {
      return { text: `${Math.round((late / aging.total) * 100)}% of the open supplier balance is past due.`, link: '/ap/aging' };
    }
    if (onHold) {
      return {
        text: `${onHold} supplier invoice${onHold === 1 ? ' is' : 's are'} on hold and cannot be paid until released.`,
        link: '/ap/holds',
      };
    }
    return null;
  }, [hideInsight, ar, aging, onHold]);

  useEffect(() => {
    if (auth.can('GL.VIEW')) {
      http
        .get('/api/gl/journals')
        .then(rows => {
          const c = {};
          for (const r of rows) c[r.status] = (c[r.status] ?? 0) + 1;
          setCounts(c);
        })
        .catch(() => {});
    }
    if (auth.can('WF.USE')) http.get('/api/workflow/my-tasks').then(t => setApprovals(t.length)).catch(() => {});
    if (auth.can('AP.VIEW')) {
      http.get('/api/ap/invoices', { params: { onHold: 'true', pageSize: '1' } }).then(r => setOnHold(r.total)).catch(() => {});
      http.get('/api/ap/aging').then(r => setAging(r.totals)).catch(() => {});
    }
    if (auth.can('PO.VIEW')) http.get('/api/po/purchase-orders', { params: { status: 'Approved', pageSize: '1' } }).then(r => setOpenPos(r.total)).catch(() => {});
    if (auth.can('AR.VIEW')) http.get('/api/ar/analytics/summary').then(r => setAr(r)).catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const scroll = dir => {
    const el = stripRef.current;
    if (!el) return;
    el.scrollBy({ left: dir * (getComputedStyle(el).direction === 'rtl' ? -1 : 1) * el.clientWidth * 0.8 });
  };
  const pick = key => {
    setPicked(key);
    setQ('');
    store.set('home.app', key);
  };
  const icon = (i, a) => PAGE_ICONS.find(([re]) => re.test(i.label))?.[1] ?? a.icon;
  const tint = c => `color-mix(in srgb, ${c} 13%, transparent)`;

  return (
    <div className="home-page">
      <style>{`
        .home-page .card { border: 1px solid var(--ui-border); background: var(--ui-surface); border-radius: 16px; padding: 20px 22px; margin-bottom: 20px; }
        .home-page .card-h { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; }
        .home-page .card-h :is(h1, h2) { margin: 0; font-size: 17px; font-weight: 700; }
        .home-page .apps { display: flex; gap: 8px; overflow-x: auto; scroll-snap-type: x proximity; scroll-behavior: smooth; padding-bottom: 6px; }
        .home-page .apps > .app { flex: 0 0 116px; scroll-snap-align: start; }
        .home-page .app { display: flex; flex-direction: column; align-items: center; gap: 10px; padding: 14px 6px 14px; border: 1px solid transparent; border-radius: 14px;
          background: none; color: var(--ui-text); font: 500 13px/1.25 var(--font); text-align: center; cursor: pointer; position: relative; }
        .home-page .app:hover { background: var(--ui-hover); }
        .home-page .app:focus-visible { outline: none; box-shadow: var(--ui-focus-ring); }
        .home-page .app[aria-pressed='true'] { background: var(--ui-primary-soft); border-color: color-mix(in srgb, var(--ui-primary) 25%, transparent); }
        .home-page .app[aria-pressed='true']::after { content: ''; position: absolute; inset-block-end: 5px; inset-inline: 32%; height: 3px; border-radius: 3px; background: var(--ui-primary); }
        .home-page .nav-btn { display: grid; place-items: center; width: 32px; height: 32px; border: 1px solid var(--ui-border); border-radius: 999px; background: var(--ui-surface); color: var(--ui-text); cursor: pointer; }
        .home-page .nav-btn:hover { background: var(--ui-hover); }
        .home-page .nav-btn:focus-visible { outline: none; box-shadow: var(--ui-focus-ring); }
        .home-page .ico { display: grid; place-items: center; width: 52px; height: 52px; border-radius: 14px; font-size: 24px; flex: none; }
        .home-page .ico.sm { width: 34px; height: 34px; border-radius: 10px; font-size: 17px; }
        .home-page .mod { display: grid; grid-template-columns: 220px minmax(0, 1fr); gap: 20px; }
        .home-page .side { display: flex; flex-direction: column; gap: 2px; border-inline-end: 1px solid var(--ui-border); padding-inline-end: 14px; }
        .home-page .side a { display: flex; align-items: center; gap: 10px; padding: 7px 10px; border-radius: 8px; color: var(--ui-text); font-size: 13.5px; }
        .home-page .side a:hover { background: var(--ui-hover); text-decoration: none; }
        .home-page .side a .ui-icon { color: var(--ui-text-muted); }
        .home-page .pages { display: grid; gap: 12px; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); align-content: start; }
        .home-page .page { display: flex; flex-direction: column; align-items: center; gap: 10px; padding: 18px 10px 14px; border: 1px solid var(--ui-border); border-radius: 14px;
          color: var(--ui-text); font-size: 13px; font-weight: 500; text-align: center; transition: border-color .15s, box-shadow .15s, transform .15s; }
        .home-page .page:hover { border-color: color-mix(in srgb, var(--ui-primary) 45%, transparent); box-shadow: var(--ui-shadow-md); transform: translateY(-1px); text-decoration: none; }
        .home-page .find { display: flex; align-items: center; gap: 8px; margin-inline-start: auto; width: min(280px, 100%); height: 36px; padding: 0 12px; border-radius: 999px;
          background: var(--ui-field); color: var(--ui-text-muted); }
        .home-page .find input { flex: 1; min-width: 0; border: 0; background: none; outline: none; color: var(--ui-text); font: inherit; font-size: 13px; }
        .home-page .kpis { display: grid; gap: 16px; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); margin-bottom: 20px; }
        .home-page .kpi { display: flex; flex-direction: column; gap: 10px; padding: 18px 20px; border: 1px solid var(--ui-border); border-radius: 16px; background: var(--ui-surface); color: var(--ui-text); }
        .home-page a.kpi:hover { border-color: var(--ui-primary); text-decoration: none; }
        .home-page .insight { background: color-mix(in srgb, var(--ui-primary) 7%, var(--ui-surface)); border-color: color-mix(in srgb, var(--ui-primary) 22%, transparent); }
        @media (max-width: 900px) { .home-page .mod { grid-template-columns: minmax(0, 1fr); } .home-page .side { display: none; } }
      `}</style>

      {apps.length > 0 && (
        <section className="card" aria-labelledby="apps-h">
          <div className="card-h">
            <h1 id="apps-h">My applications</h1>
            <span className="ms-auto flex gap-1">
              <button type="button" className="nav-btn" aria-label="Scroll applications left" onClick={() => scroll(-1)}>
                <UiIcon name="chevron-left" />
              </button>
              <button type="button" className="nav-btn" aria-label="Scroll applications right" onClick={() => scroll(1)}>
                <UiIcon name="chevron-right" />
              </button>
            </span>
          </div>
          <div ref={stripRef} className="apps" role="group" aria-label="Applications">
            {apps.map(a => (
              <button key={a.key} type="button" className="app" aria-pressed={a.key === app?.key} onClick={() => pick(a.key)}>
                <span className="ico" style={{ color: a.tone, background: tint(a.tone) }}>
                  <UiIcon name={a.icon} />
                </span>
                {a.label}
              </button>
            ))}
          </div>
        </section>
      )}

      {app && (
        <section className="card" aria-label={app.label}>
          <div className="card-h flex-wrap">
            <span className="ico sm" style={{ color: app.tone, background: tint(app.tone) }}>
              <UiIcon name={app.icon} />
            </span>
            <div>
              <h2>{app.label}</h2>
              <div className="text-[12.5px] text-muted">
                {app.section} · {app.items.length} page{app.items.length === 1 ? '' : 's'}
              </div>
            </div>
            <label className="find">
              <UiIcon name="search" />
              <input
                type="search"
                placeholder={`Search ${app.label}…`}
                aria-label={`Search ${app.label}`}
                value={q}
                onChange={e => setQ(e.target.value)}
              />
            </label>
          </div>
          <div className="mod">
            <nav className="side" aria-label={`${app.label} pages`}>
              {app.items.map(i => (
                <Link key={i.link} to={i.link}>
                  <UiIcon name={icon(i, app)} />
                  {i.label}
                </Link>
              ))}
            </nav>
            <div className="pages">
              {pages.length === 0 ? (
                <p className="m-0 text-muted">No page matches “{q}”.</p>
              ) : (
                pages.map(i => (
                  <Link key={i.link} className="page" to={i.link}>
                    <span className="ico" style={{ color: app.tone, background: tint(app.tone) }}>
                      <UiIcon name={icon(i, app)} />
                    </span>
                    {i.label}
                  </Link>
                ))
              )}
            </div>
          </div>
        </section>
      )}

      {(kpis.length > 0 || insight) && (
        <section className="kpis" aria-label="Key figures">
          {kpis.map(k => (
            <Link key={k.label} to={k.link} className="kpi">
              <span className="flex items-center gap-2 text-[13.5px] font-semibold">
                <span className="ico sm" style={{ color: k.tone, background: tint(k.tone) }}>
                  <UiIcon name={k.icon} />
                </span>
                {k.label}
              </span>
              <span className="text-[30px] font-bold leading-none tracking-tight tabular-nums">
                {k.value === null ? '–' : fmtNumber(k.value)}
              </span>
              <span className="text-[12.5px] text-muted">{k.hint}</span>
            </Link>
          ))}
          {insight && (
            <div className="kpi insight" role="note">
              <span className="flex items-center gap-2 text-[13.5px] font-semibold">
                <span className="ico sm text-primary" style={{ background: tint('#2563eb') }}>
                  <UiIcon name="bolt" />
                </span>
                Quick insight
                <button
                  type="button"
                  className="ms-auto grid size-7 cursor-pointer place-items-center rounded-md border-0 bg-transparent text-muted hover:bg-hover"
                  aria-label="Dismiss insight"
                  onClick={() => setHideInsight(true)}
                >
                  <UiIcon name="times" />
                </button>
              </span>
              <span className="text-[13.5px]">{insight.text}</span>
              <Link to={insight.link} className="inline-flex items-center gap-1 text-[13px] font-medium">
                View details
                <UiIcon name="arrow-right" />
              </Link>
            </div>
          )}
        </section>
      )}

      <div className="grid gap-5 lg:grid-cols-2">
        {counts && (
          <section className="card !mb-0">
            <div className="mb-5 flex items-baseline justify-between">
              <h3 className="m-0">Journals by status</h3>
              <span className="text-[13px] text-muted">{total} total</span>
            </div>
            <div className="flex h-44 items-end gap-[clamp(12px,4vw,36px)]" role="img" aria-label={chartLabel}>
              {STATUSES.map(s => (
                <div key={s.key} className="flex h-full max-w-[84px] flex-1 flex-col items-center justify-end gap-2">
                  <span className="text-[13px] font-semibold tabular-nums">{counts[s.key] ?? 0}</span>
                  <div
                    className="w-full rounded-t-lg rounded-b-sm transition-[height] duration-500"
                    style={{
                      height: `${max ? ((counts[s.key] ?? 0) / max) * 100 : 0}%`,
                      minHeight: 4,
                      background: s.color,
                    }}
                  ></div>
                  <span className="text-[12px] text-muted">{s.label}</span>
                </div>
              ))}
            </div>
          </section>
        )}
        {aging && (
          <section className="card !mb-0">
            <div className="mb-4 flex items-baseline justify-between">
              <h3 className="m-0">Payables aging</h3>
              <Link to="/ap/aging" className="text-[13px]">
                Open aging
              </Link>
            </div>
            <div className="text-[26px] font-bold tracking-tight tabular-nums">{fmtNumber(aging.total, '1.2-2')}</div>
            <div className="mb-4 text-[12.5px] text-muted">Open supplier balance, functional currency</div>
            <div className="flex h-3 overflow-hidden rounded-full bg-field">
              {AGING_BUCKETS.map((b, i) => (
                <div
                  key={b.label}
                  style={{ width: `${aging.total ? (aging.buckets[i] / aging.total) * 100 : 0}%`, background: b.color }}
                  title={b.label}
                ></div>
              ))}
            </div>
            <div className="mt-4 grid grid-cols-5 gap-2 max-sm:grid-cols-2">
              {AGING_BUCKETS.map((b, i) => (
                <div key={b.label}>
                  <div className="flex items-center gap-1.5 text-[12px] text-muted">
                    <span className="size-2 rounded-full" style={{ background: b.color }}></span>
                    {b.label}
                  </div>
                  <div className="text-[13px] font-semibold tabular-nums">{fmtNumber(aging.buckets[i], '1.0-0')}</div>
                </div>
              ))}
            </div>
          </section>
        )}
      </div>
    </div>
  );
}
