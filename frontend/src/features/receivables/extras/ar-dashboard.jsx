import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { ouOptions } from '@/features/payables/inquiry/ap-shared';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, StatCard, UiMessage, UiSelect, UiTableWrap, fmtNumber } from '@/components/ui';

const BUCKET_COLORS = ['var(--ui-success)', 'var(--ui-info)', 'var(--ui-warn)', 'var(--ui-red-400)', 'var(--ui-danger)', 'var(--ui-danger)'];

/** AR dashboard: KPI cards, aging bars, collections against invoicing for six months and the largest balances. Bars are plain CSS, as on the home dashboard. */
export function ArDashboard() {
  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [asOf, setAsOf] = useState(() => new Date().toISOString().slice(0, 10));
  const [a, setA] = useState(null);
  const [error, setError] = useState('');

  const agingMax = useMemo(() => Math.max(0, ...(a?.aging.totals ?? [])), [a]);
  const monthMax = useMemo(() => Math.max(0, ...(a?.months.flatMap(m => [m.invoiced, m.collected]) ?? [])), [a]);
  const agingLabel = useMemo(
    () => 'Aging: ' + (a?.aging.labels ?? []).map((l, i) => `${l} ${a.aging.totals[i]}`).join(', '),
    [a],
  );
  const monthsLabel = useMemo(
    () => 'Invoiced and collected by month: ' + (a?.months ?? []).map(m => `${m.month} ${m.invoiced} / ${m.collected}`).join(', '),
    [a],
  );

  const load = useCallback(async (nextOuId, nextAsOf) => {
    setError('');
    const params = { asOf: nextAsOf };
    if (nextOuId) params.ouId = String(nextOuId);
    try {
      setA(await http.get('/api/ar/analytics', { params }));
    } catch (e) {
      setA(null);
      setError(errorText(e));
    }
  }, []);

  useEffect(() => {
    ouOptions().then(setOus).catch(() => {});
    load(ouId, asOf);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <>
      <PageHeader title="Receivables dashboard" subtitle={a ? `As of ${a.asOf}` : ''} />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="ad-ou">Operating unit</label>
          <UiSelect
            inputId="ad-ou"
            options={ous}
            optionLabel="code"
            optionValue="id"
            value={ouId}
            onChange={v => {
              setOuId(v);
              load(v, asOf);
            }}
            showClear
            placeholder="All"
            ariaLabel="Operating unit"
          />
        </div>
        <div className="field">
          <label htmlFor="ad-asof">As of</label>
          <input
            id="ad-asof"
            className="ui-input"
            type="date"
            value={asOf}
            onChange={e => {
              const v = e.target.value;
              setAsOf(v);
              load(ouId, v);
            }}
          />
        </div>
      </section>
      {error && <UiMessage severity="error">{error}</UiMessage>}
      {a && (
        <>
          <div className="grid gap-4 grid-cols-[repeat(auto-fit,minmax(200px,1fr))] mb-6">
            <StatCard
              label="Open receivables"
              value={fmtNumber(a.openAr, '1.0-0')}
              icon="chart-bar"
              hint="Net of credit memos, SAR"
            />
            <StatCard
              label="Overdue"
              value={`${a.overduePct} %`}
              icon="clock"
              hint={`${fmtNumber(a.overdue, '1.0-0')} SAR past due`}
            />
            <StatCard
              label="DSO"
              value={`${a.dso} days`}
              icon="calendar"
              hint={a.avgDaysToPay === null ? 'No receipts applied in 90 days' : `Average days to pay ${a.avgDaysToPay}`}
            />
            <StatCard
              label="Unapplied cash"
              value={fmtNumber(a.unappliedCash, '1.0-0')}
              icon="wallet"
              hint="Receipts not yet applied"
            />
            <StatCard
              label="Disputed"
              value={fmtNumber(a.disputed, '1.0-0')}
              icon="exclamation-triangle"
              hint="Excluded from dunning"
            />
          </div>

          <div className="grid gap-6 lg:grid-cols-2">
            <section className="rounded-2xl border border-line bg-surface p-6">
              <div className="mb-5 flex items-baseline justify-between">
                <h3 className="m-0">Aging</h3>
                <Link to="/ar/aging" className="text-[13px]">
                  Open aging
                </Link>
              </div>
              <div className="flex h-48 items-end gap-[clamp(8px,2vw,24px)]" role="img" aria-label={agingLabel}>
                {a.aging.labels.map((b, i) => (
                  <div key={b} className="flex h-full flex-1 flex-col items-center justify-end gap-2">
                    <span className="text-[12px] font-semibold tabular-nums">
                      {fmtNumber(a.aging.totals[i], '1.0-0')}
                    </span>
                    <div
                      className="w-full rounded-t-lg rounded-b-sm transition-[height] duration-500"
                      style={{
                        height: `${agingMax ? (a.aging.totals[i] / agingMax) * 100 : 0}%`,
                        minHeight: '4px',
                        background: BUCKET_COLORS[i],
                      }}
                    ></div>
                    <span className="text-[12px] text-muted">{b}</span>
                  </div>
                ))}
              </div>
            </section>

            <section className="rounded-2xl border border-line bg-surface p-6">
              <div className="mb-5 flex items-baseline justify-between">
                <h3 className="m-0">Collections and invoicing</h3>
                <span className="flex gap-3 text-[12px] text-muted">
                  <span>
                    <i className="inline-block size-2.5 rounded-sm align-middle" style={{ background: 'var(--ui-info)' }}></i>{' '}
                    Invoiced
                  </span>
                  <span>
                    <i className="inline-block size-2.5 rounded-sm align-middle" style={{ background: 'var(--ui-success)' }}></i>{' '}
                    Collected
                  </span>
                </span>
              </div>
              <div className="flex h-48 items-end gap-[clamp(6px,2vw,20px)]" role="img" aria-label={monthsLabel}>
                {a.months.map(m => (
                  <div key={m.month} className="flex h-full flex-1 flex-col items-center justify-end gap-2">
                    <div className="flex h-full w-full items-end justify-center gap-1">
                      <div
                        className="w-1/2 max-w-6 rounded-t-md transition-[height] duration-500"
                        style={{
                          height: `${monthMax ? (m.invoiced / monthMax) * 100 : 0}%`,
                          minHeight: '2px',
                          background: 'var(--ui-info)',
                        }}
                        title={`Invoiced ${m.invoiced}`}
                      ></div>
                      <div
                        className="w-1/2 max-w-6 rounded-t-md transition-[height] duration-500"
                        style={{
                          height: `${monthMax ? (m.collected / monthMax) * 100 : 0}%`,
                          minHeight: '2px',
                          background: 'var(--ui-success)',
                        }}
                        title={`Collected ${m.collected}`}
                      ></div>
                    </div>
                    <span className="text-[12px] text-muted">{m.month.slice(2)}</span>
                  </div>
                ))}
              </div>
            </section>
          </div>

          <h3 className="card-title mt-6">Top customers by balance</h3>
          <UiTableWrap maxHeight="none">
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Customer</th>
                  <th className="num">Balance</th>
                  <th className="num">Overdue</th>
                  <th className="num">Share</th>
                </tr>
              </thead>
              <tbody>
                {a.topCustomers.length === 0 ? (
                  <tr>
                    <td colSpan={4}>
                      <EmptyState title="No open balances" message="There are no open receivables for this selection." />
                    </td>
                  </tr>
                ) : (
                  a.topCustomers.map(c => (
                    <tr key={c.customerId}>
                      <td>
                        <Link to={`/ar/customers/${c.customerId}/account`}>
                          {c.number} - {c.name}
                        </Link>
                      </td>
                      <td className="num">{fmtNumber(c.balance, '1.2-2')}</td>
                      <td className="num">{fmtNumber(c.overdue, '1.2-2')}</td>
                      <td className="num">{a.openAr ? `${fmtNumber((c.balance / a.openAr) * 100, '1.0-1')} %` : ''}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </>
      )}
    </>
  );
}
