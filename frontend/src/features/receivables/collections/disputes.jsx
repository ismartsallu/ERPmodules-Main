import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, humanize, useToast } from '@/components/ui';
import { disputeSeverity } from './coll-util';
import { DisputeOpenDialog, DisputeResolveDialog } from './dispute-dialogs';

const STATUSES = ['Open', 'Resolved', 'Rejected'];

/** Disputes list with open / resolve dialogs. Open disputes keep their amount out of dunning. */
export function Disputes() {
  const toast = useToast();
  const auth = useAuth();
  const [status, setStatus] = useState('Open');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [total, setTotal] = useState(0);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [openDlg, setOpenDlg] = useState(false);
  const [resolveDlg, setResolveDlg] = useState(false);
  const [target, setTarget] = useState(null);

  const load = useCallback(
    async (p = page, ps = pageSize, st = status) => {
      const params = { page: String(p + 1), pageSize: String(ps) };
      if (st) params.status = st;
      setLoading(true);
      try {
        const r = await http.get('/api/ar/disputes', { params });
        setRows(r.rows);
        setTotal(r.total);
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load disputes', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [page, pageSize, status, toast],
  );

  useEffect(() => {
    load(page, pageSize, status);
  }, [page, pageSize, status, load]);

  const reload = nextStatus => {
    setStatus(nextStatus);
    setPage(0);
  };

  const resolve = r => {
    setTarget(r);
    setResolveDlg(true);
  };

  return (
    <>
      <PageHeader title="Disputes" subtitle={`${total} disputes`}>
        {auth.can('AR.COLLECTIONS') && <UiButton icon="plus" label="Open dispute" onClick={() => setOpenDlg(true)} />}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="ds-st">Status</label>
          <UiSelect inputId="ds-st" options={STATUSES} value={status} onChange={reload} showClear placeholder="All" ariaLabel="Status" />
        </div>
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Customer</th>
              <th>Invoice</th>
              <th>Category</th>
              <th>Reason</th>
              <th>Status</th>
              <th className="num">Disputed</th>
              <th>Resolution</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="No disputes" message="No disputes match the filter." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr key={r.id}>
                  <td>{r.customerName}</td>
                  <td>
                    <b>{r.transactionNumber}</b>
                  </td>
                  <td>{humanize(r.category)}</td>
                  <td>{humanize(r.reason)}</td>
                  <td>
                    <UiTag value={r.status} severity={disputeSeverity(r.status)} />
                  </td>
                  <td className="num">
                    {r.currency} {fmtNumber(r.amount, '1.2-2')}
                  </td>
                  <td>{r.resolution}</td>
                  <td className="num">
                    {r.status === 'Open' && auth.can('AR.COLLECTIONS') && (
                      <UiButton label="Resolve" size="small" text onClick={() => resolve(r)} />
                    )}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={total} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />
      <DisputeOpenDialog visible={openDlg} onVisibleChange={setOpenDlg} onSaved={() => load(page, pageSize, status)} />
      <DisputeResolveDialog visible={resolveDlg} onVisibleChange={setResolveDlg} dispute={target} onSaved={() => load(page, pageSize, status)} />
    </>
  );
}
