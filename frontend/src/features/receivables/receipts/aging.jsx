import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiSelect, UiTableWrap, fmtNumber, useToast } from '@/components/ui';
import { loadOus, today } from './ar-util';

/** AR aging by due date; unapplied receipts shown as a separate negative column. */
export function Aging() {
  const toast = useToast();
  const navigate = useNavigate();

  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [asOf, setAsOf] = useState(today);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(
    async (nextAsOf, nextOuId) => {
      const params = { asOf: nextAsOf };
      if (nextOuId) params.ouId = String(nextOuId);
      setLoading(true);
      try {
        setData(await http.get('/api/ar/aging', { params }));
      } catch (e) {
        setData(null);
        toast.add({ severity: 'error', summary: 'Could not load the aging', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [toast],
  );

  useEffect(() => {
    loadOus().then(setOus).catch(() => {});
    load(asOf, ouId);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const open = r => {
    if (r.customerId) navigate(`/ar/customers/${r.customerId}/account`);
  };

  return (
    <div className="p-ar-receipts-aging">
      <style>{`
        .p-ar-receipts-aging tr.clickable { cursor: pointer; }
        .p-ar-receipts-aging tfoot td { font-weight: 700; }
      `}</style>
      <PageHeader title="AR aging" subtitle="Open receivables by days past due (functional currency)" />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="ag-asof">As of</label>
          <input
            id="ag-asof"
            className="ui-input"
            type="date"
            value={asOf}
            onChange={e => {
              const v = e.target.value;
              setAsOf(v);
              load(v, ouId);
            }}
          />
        </div>
        <div className="field">
          <label htmlFor="ag-ou">Operating unit</label>
          <UiSelect
            inputId="ag-ou"
            options={ous}
            optionLabel="code"
            optionValue="id"
            value={ouId}
            onChange={v => {
              setOuId(v);
              load(asOf, v);
            }}
            showClear
            placeholder="All"
            ariaLabel="Operating unit"
          />
        </div>
        <UiButton icon="refresh" label="Refresh" severity="secondary" outlined onClick={() => load(asOf, ouId)} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Customer</th>
              {(data?.buckets ?? []).map(b => (
                <th key={b} className="num">
                  {b}
                </th>
              ))}
              <th className="num">Total</th>
              <th className="num">Unapplied receipts</th>
              <th className="num">Net</th>
            </tr>
          </thead>
          <tbody>
            {(data?.rows ?? []).length === 0 ? (
              <tr>
                <td colSpan={10}>
                  <EmptyState title="Nothing outstanding" message="No open receivables as of this date." />
                </td>
              </tr>
            ) : (
              data.rows.map((r, idx) => (
                <tr
                  key={idx}
                  className={r.customerId ? 'clickable' : undefined}
                  tabIndex={r.customerId ? 0 : undefined}
                  onClick={() => open(r)}
                  onKeyDown={e => {
                    if (e.key === 'Enter') open(r);
                  }}
                >
                  <td>
                    <b>{r.customerName}</b> <span className="text-muted">{r.customerNumber}</span>
                  </td>
                  {r.buckets.map((v, bi) => (
                    <td key={bi} className="num">
                      {fmtNumber(v, '1.2-2')}
                    </td>
                  ))}
                  <td className="num">{fmtNumber(r.total, '1.2-2')}</td>
                  <td className="num">{fmtNumber(r.unapplied, '1.2-2')}</td>
                  <td className="num">{fmtNumber(r.net, '1.2-2')}</td>
                </tr>
              ))
            )}
          </tbody>
          {!!data?.rows?.length && (
            <tfoot>
              <tr>
                <td>Total</td>
                {data.totals.buckets.map((v, bi) => (
                  <td key={bi} className="num">
                    {fmtNumber(v, '1.2-2')}
                  </td>
                ))}
                <td className="num">{fmtNumber(data.totals.total, '1.2-2')}</td>
                <td className="num">{fmtNumber(data.totals.unapplied, '1.2-2')}</td>
                <td className="num">{fmtNumber(data.totals.net, '1.2-2')}</td>
              </tr>
            </tfoot>
          )}
        </table>
      </UiTableWrap>
    </div>
  );
}
