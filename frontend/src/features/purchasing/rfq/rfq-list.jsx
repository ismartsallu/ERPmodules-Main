import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiPaginator, UiSelect, UiTableWrap, UiTag, useToast } from '@/components/ui';

export const rfqSeverity = s =>
  s === 'Issued' ? 'info' : s === 'Closed' ? 'success' : s === 'Cancelled' ? 'danger' : 'secondary';

const STATUSES = ['Draft', 'Issued', 'Closed', 'Cancelled'];

/** Requests for quotation with status filter and paging. */
export function RfqList() {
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

  const load = async (p = page, ps = pageSize, st = status, query = q) => {
    const params = { page: String(p + 1), pageSize: String(ps) };
    if (query.trim()) params.q = query.trim();
    if (st) params.status = st;
    setLoading(true);
    try {
      const r = await http.get('/api/po/rfqs', { params });
      setRows(r.rows ?? []);
      setTotal(r.total ?? 0);
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load RFQs', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load(page, pageSize, status, q);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, pageSize, status]);

  const reload = () => {
    if (page === 0) load(0, pageSize, status, q);
    else setPage(0);
  };

  return (
    <>
      <style>{'tr.clickable { cursor: pointer }'}</style>
      <PageHeader title="RFQs & Quotes" subtitle={`${total} requests for quotation`}>
        {auth.can('PO.PO_ENTER') && <UiButton icon="plus" label="New RFQ" onClick={() => navigate('/po/rfqs/new')} />}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="rfq-q">Search</label>
          <input
            id="rfq-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={e => setQ(e.target.value)}
            onKeyDown={e => e.key === 'Enter' && reload()}
            placeholder="Number or title"
            aria-label="Search RFQs"
          />
        </div>
        <div className="field">
          <label htmlFor="rfq-st">Status</label>
          <UiSelect
            inputId="rfq-st"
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
              <th>Title</th>
              <th>Status</th>
              <th>Due</th>
              <th className="num">Lines</th>
              <th className="num">Suppliers</th>
              <th className="num">Quotes</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr
                key={r.id}
                className="clickable"
                tabIndex={0}
                onClick={() => navigate('/po/rfqs/' + r.id)}
                onKeyDown={e => e.key === 'Enter' && navigate('/po/rfqs/' + r.id)}
              >
                <td><b>{r.number}</b></td>
                <td>{r.title}</td>
                <td><UiTag value={r.status} severity={rfqSeverity(r.status)} /></td>
                <td>{r.dueDate}</td>
                <td className="num">{r.lines}</td>
                <td className="num">{r.suppliers}</td>
                <td className="num">{r.quotes}</td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No RFQs" message="No requests for quotation match the filters." />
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
