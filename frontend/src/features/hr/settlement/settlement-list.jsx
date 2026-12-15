import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';

const STATUSES = ['Draft', 'Approved', 'Posted', 'Paid', 'Cancelled'];

export const settlementSeverity = s =>
  s === 'Paid' ? 'success' : s === 'Posted' ? 'info' : s === 'Approved' ? 'warn' : s === 'Cancelled' ? 'danger' : 'secondary';

/** Final settlements with status filter and paging. */
export function SettlementList() {
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();

  const [q, setQ] = useState('');
  const [status, setStatus] = useState(null);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [total, setTotal] = useState(0);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);

  const load = useCallback(
    async (p = page, ps = pageSize, query = q, st = status) => {
      const params = { page: String(p + 1), pageSize: String(ps) };
      if (query.trim()) params.q = query.trim();
      if (st) params.status = st;
      setLoading(true);
      try {
        const r = await http.get('/api/hr/settlements', { params });
        setRows(r.items ?? []);
        setTotal(r.total ?? 0);
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load settlements', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [page, pageSize, q, status, toast],
  );

  useEffect(() => {
    load(page, pageSize, q, status);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, pageSize, status]);

  const reload = () => {
    if (page === 0) load(0, pageSize, q, status);
    else setPage(0);
  };

  return (
    <>
      <style>{'tr.clickable { cursor: pointer }'}</style>
      <PageHeader title="Final Settlements" subtitle={`${total} settlements`}>
        <UiButton label="EOSB calculator" icon="calculator" severity="secondary" outlined onClick={() => navigate('/hr/settlements/eosb-preview')} />
        <UiButton label="Provision report" icon="chart-bar" severity="secondary" outlined onClick={() => navigate('/hr/settlements/provision')} />
        {auth.can('HR.TERMINATE') && <UiButton icon="plus" label="New settlement" onClick={() => navigate('/hr/settlements/new')} />}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="fs-q">Search</label>
          <input
            id="fs-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={e => setQ(e.target.value)}
            onKeyDown={e => e.key === 'Enter' && reload()}
            placeholder="Number or employee"
            aria-label="Search settlements"
          />
        </div>
        <div className="field">
          <label htmlFor="fs-st">Status</label>
          <UiSelect
            inputId="fs-st"
            options={STATUSES}
            value={status}
            onChange={v => {
              setStatus(v);
              if (page !== 0) setPage(0);
            }}
            showClear
            placeholder="All statuses"
            ariaLabel="Status"
          />
        </div>
        <UiButton label="Search" icon="search" severity="secondary" outlined onClick={reload} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Employee</th>
              <th>Termination</th>
              <th>Reason</th>
              <th className="num">EOSB</th>
              <th className="num">Net</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr
                key={r.id}
                className="clickable"
                tabIndex={0}
                onClick={() => navigate('/hr/settlements/' + r.id)}
                onKeyDown={e => e.key === 'Enter' && navigate('/hr/settlements/' + r.id)}
              >
                <td><b>{r.number}</b></td>
                <td>
                  {r.employeeNumber} {r.employeeName}
                </td>
                <td>{r.terminationDate}</td>
                <td>{fmtLabel(r.reason)}</td>
                <td className="num">{fmtNumber(r.eosbAmount, '1.2-2')}</td>
                <td className="num">{fmtNumber(r.netAmount, '1.2-2')}</td>
                <td><UiTag value={r.status} severity={settlementSeverity(r.status)} /></td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No settlements" message="No final settlements match the filters." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={total} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />
    </>
  );
}
