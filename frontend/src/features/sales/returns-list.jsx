import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { orderSeverity } from './om-util';

const STATUSES = ['Draft', 'Booked', 'Closed', 'Cancelled'];

/** Return authorisations (RMA) with filters. */
export function ReturnsList() {
  const navigate = useNavigate();
  const auth = useAuth();
  const toast = useToast();

  const [q, setQ] = useState('');
  const [status, setStatus] = useState(null);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [total, setTotal] = useState(0);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [trigger, setTrigger] = useState(0);

  const open = r => navigate(`/om/returns/${r.id}`);
  const reload = () => {
    setPage(0);
    setTrigger(t => t + 1);
  };

  useEffect(() => {
    let active = true;
    const params = { page: String(page + 1), pageSize: String(pageSize) };
    if (q.trim()) params.q = q.trim();
    if (status) params.status = status;

    setLoading(true);
    http
      .get('/api/om/returns', { params })
      .then(r => {
        if (!active) return;
        setRows(r.rows);
        setTotal(r.total);
      })
      .catch(e => {
        if (!active) return;
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load returns', detail: errorText(e) });
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, pageSize, trigger]);

  return (
    <div className="p-om-returns-list">
      <style>{`.p-om-returns-list tr.clickable { cursor: pointer; }`}</style>
      <PageHeader title="Returns" subtitle={`${total} return authorisations`}>
        {auth.can('OM.RETURN') && <UiButton label="New return" icon="plus" onClick={() => navigate('/om/returns/new')} />}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="rt-q">Search</label>
          <input
            id="rt-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={e => setQ(e.target.value)}
            onKeyDown={e => {
              if (e.key === 'Enter') reload();
            }}
            placeholder="Return number"
            aria-label="Search returns"
          />
        </div>
        <div className="field">
          <label htmlFor="rt-st">Status</label>
          <UiSelect
            inputId="rt-st"
            options={STATUSES}
            value={status}
            onChange={v => {
              setStatus(v);
              reload();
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
              <th>Return</th>
              <th>Customer</th>
              <th>Original order</th>
              <th>Date</th>
              <th className="num">Total</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={6}>
                  <EmptyState title="No returns" message="No return authorisations match the filters." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr
                  key={r.id}
                  className="clickable"
                  tabIndex={0}
                  onClick={() => open(r)}
                  onKeyDown={e => {
                    if (e.key === 'Enter') open(r);
                  }}
                >
                  <td>
                    <b className="whitespace-nowrap">{r.number}</b>
                  </td>
                  <td>{r.customer}</td>
                  <td>
                    {r.originalOrder ?? ''}
                    {r.noReference && (
                      <>
                        {' '}
                        <UiTag value="No reference" severity="warn" />
                      </>
                    )}
                  </td>
                  <td>{r.orderDate}</td>
                  <td className="num">
                    {fmtNumber(r.total, '1.2-2')} {r.currency}
                  </td>
                  <td>
                    <UiTag value={r.status} severity={orderSeverity(r.status)} />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={total} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />
    </div>
  );
}
