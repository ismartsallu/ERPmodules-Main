import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiSelect, UiTableWrap, fmtNumber, useToast } from '@/components/ui';
import { AGING_BUCKETS, ouOptions, todayIso } from './ap-shared';

/** Open AP by supplier and days past due (functional currency). Each supplier drills to its statement. */
export function ApAging() {
  const toast = useToast();
  const navigate = useNavigate();

  const buckets = AGING_BUCKETS;
  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [asOf, setAsOf] = useState(() => todayIso());
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(false);

  const load = async (nextOuId = ouId, nextAsOf = asOf) => {
    setLoading(true);
    try {
      const params = { asOf: nextAsOf };
      if (nextOuId) params.ouId = String(nextOuId);
      setData(await http.get('/api/ap/aging', { params }));
    } catch (e) {
      setData(null);
      toast.add({ severity: 'error', summary: 'Could not load aging', detail: errorText(e) });
    }
    setLoading(false);
  };

  useEffect(() => {
    ouOptions()
      .then(o => setOus(o))
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load operating units', detail: errorText(e) }));
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const rowsCount = () => data?.rows.length ?? 0;

  const drill = r => {
    navigate(`/ap/supplier-statement?supplierId=${r.supplierId}`);
  };

  return (
    <div className="p-ap-inquiry-aging">
      <style>{`
        .p-ap-inquiry-aging .stack { display: flex; height: 16px; border-radius: var(--ui-radius-sm); overflow: hidden; background: var(--ui-hover); margin: .5rem 0; }
        .p-ap-inquiry-aging .seg { height: 100%; min-width: 0; transition: width .2s; }
        .p-ap-inquiry-aging .legend { display: flex; flex-wrap: wrap; gap: 1rem; font-size: var(--ui-fs-sm); color: var(--ui-text-muted); }
        .p-ap-inquiry-aging .swatch { display: inline-block; width: .7rem; height: .7rem; border-radius: 2px; margin-inline-end: .3rem; vertical-align: middle; }
        .p-ap-inquiry-aging .drill { font-weight: 600; color: var(--ui-primary); background: none; border: 0; padding: 0; cursor: pointer; text-align: start; }
        .p-ap-inquiry-aging .drill:hover { text-decoration: underline; }
        .p-ap-inquiry-aging .sub { color: var(--ui-text-muted); font-size: .8rem; }
        .p-ap-inquiry-aging tr.total td { font-weight: 700; background: var(--ui-hover); }
      `}</style>
      <PageHeader title="AP aging" subtitle={data ? `${rowsCount()} suppliers as of ${data.asOf}` : ''} />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="ag-ou">Operating unit</label>
          <UiSelect
            inputId="ag-ou"
            options={ous}
            optionLabel="name"
            optionValue="id"
            value={ouId}
            onChange={setOuId}
            showClear
            ariaLabel="Operating unit"
          />
        </div>
        <div className="field">
          <label htmlFor="ag-asof">As of</label>
          <input id="ag-asof" className="ui-input" type="date" value={asOf} onChange={e => setAsOf(e.target.value)} />
        </div>
        <UiButton label="Run" icon="search" loading={loading} onClick={() => load()} />
      </section>

      {data && (
        <>
          {data.totals.total ? (
            <div className="stack" role="img" aria-label={`Aging distribution, total ${fmtNumber(data.totals.total, '1.2-2')}`}>
              {buckets.map((b, i) =>
                data.totals.buckets[i] ? (
                  <div
                    key={b.label}
                    className="seg"
                    style={{ width: `${(data.totals.buckets[i] / data.totals.total) * 100}%`, background: b.color }}
                    title={`${b.label}: ${fmtNumber(data.totals.buckets[i], '1.2-2')}`}
                  ></div>
                ) : null,
              )}
            </div>
          ) : null}
          <div className="legend">
            {buckets.map((b, i) => (
              <span key={b.label}>
                <span className="swatch" style={{ background: b.color }}></span>
                {b.label}: <b>{fmtNumber(data.totals.buckets[i], '1.2-2')}</b>
              </span>
            ))}
          </div>
        </>
      )}

      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Supplier</th>
              {buckets.map(b => (
                <th key={b.label} className="num">
                  {b.label} days
                </th>
              ))}
              <th className="num">Total</th>
            </tr>
          </thead>
          <tbody>
            {(data?.rows ?? []).length === 0 ? (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No open payables" message="Nothing is open as of this date for the selected operating unit." />
                </td>
              </tr>
            ) : (
              data.rows.map(r => (
                <tr key={r.supplierId}>
                  <td>
                    <button type="button" className="drill" onClick={() => drill(r)} aria-label={`Statement for ${r.supplierName}`}>
                      {r.supplierNumber}
                    </button>
                    <div className="sub">{r.supplierName}</div>
                  </td>
                  {r.buckets.map((v, idx) => (
                    <td key={idx} className="num">
                      {fmtNumber(v, '1.2-2')}
                    </td>
                  ))}
                  <td className="num">
                    <b>{fmtNumber(r.total, '1.2-2')}</b>
                  </td>
                </tr>
              ))
            )}
            {data && data.rows.length > 0 && (
              <tr className="total">
                <td>Total</td>
                {data.totals.buckets.map((v, idx) => (
                  <td key={idx} className="num">
                    {fmtNumber(v, '1.2-2')}
                  </td>
                ))}
                <td className="num">{fmtNumber(data.totals.total, '1.2-2')}</td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
    </div>
  );
}
