import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiTableWrap, UiTag, label as fmtLabel, useToast } from '@/components/ui';

/** Documents expired or expiring within N days (Iqama, passport, visa ...). */
export function ExpiringDocuments() {
  const toast = useToast();
  const [days, setDays] = useState(60);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);

  const load = useCallback(
    async (d = days) => {
      setLoading(true);
      try {
        setRows(await http.get('/api/hr/documents/expiring', { params: { days: String(d ?? 60) } }));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load documents', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [days, toast],
  );

  useEffect(() => {
    load(60);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <>
      <PageHeader title="Expiring documents" subtitle={`${rows.length} documents expired or expiring within ${days} days`} />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="exp-days">Expiring within (days)</label>
          <input
            id="exp-days"
            className="ui-input"
            type="number"
            min={0}
            max={3650}
            value={days}
            onChange={e => setDays(e.target.value === '' ? '' : Number(e.target.value))}
            onKeyDown={e => e.key === 'Enter' && load()}
          />
        </div>
        <UiButton label="Show" icon="search" severity="secondary" outlined onClick={() => load()} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Employee</th>
              <th>Document</th>
              <th>Number</th>
              <th>Expiry date</th>
              <th className="num">Days left</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.id}>
                <td>
                  <Link to={`/hr/employees/${r.employeeId}`}>
                    {r.employeeNumber} {r.fullName}
                  </Link>
                </td>
                <td>{fmtLabel(r.docType)}</td>
                <td>{r.number}</td>
                <td>{r.expiryDate}</td>
                <td className="num">
                  {r.daysLeft < 0 ? (
                    <UiTag value={`Expired ${-r.daysLeft} d`} severity="danger" />
                  ) : (
                    <UiTag value={`${r.daysLeft} d`} severity={r.daysLeft <= 30 ? 'warn' : 'info'} />
                  )}
                </td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={5}>
                  <EmptyState title="Nothing expiring" message="No documents expire within the selected window." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
    </>
  );
}
