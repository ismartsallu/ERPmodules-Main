import { useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, label, useToast } from '@/components/ui';
import { adjustmentSeverity } from './ar-util';

const STATUSES = ['Pending', 'Approved', 'Rejected'];

/** Write-offs and adjustments: approve or reject those above the setup limit (a different user than the creator). */
export function Adjustments() {
  const toast = useToast();
  const auth = useAuth();

  const [status, setStatus] = useState('Pending');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [total, setTotal] = useState(0);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [fetchReq, setFetchReq] = useState({ status: 'Pending', seq: 0 });

  useEffect(() => {
    let cancelled = false;
    const params = { page: String(page + 1), pageSize: String(pageSize) };
    if (fetchReq.status) params.status = fetchReq.status;
    setLoading(true);
    http
      .get('/api/ar/adjustments', { params })
      .then(r => {
        if (cancelled) return;
        setRows(r.rows);
        setTotal(r.total);
      })
      .catch(e => {
        if (cancelled) return;
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load adjustments', detail: errorText(e) });
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [fetchReq, page, pageSize, toast]);

  const reload = nextStatus => {
    setPage(0);
    setFetchReq(prev => ({
      status: nextStatus !== undefined ? nextStatus : status,
      seq: prev.seq + 1,
    }));
  };

  const act = async (r, what) => {
    try {
      await http.post(`/api/ar/adjustments/${r.id}/${what}`, {});
      toast.add({ severity: 'success', summary: what === 'approve' ? 'Adjustment approved' : 'Adjustment rejected' });
      setFetchReq(prev => ({ ...prev, seq: prev.seq + 1 }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Action failed', detail: errorText(e) });
    }
  };

  return (
    <>
      <PageHeader title="Adjustments" subtitle={`${total} adjustments`} />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="aj-st">Status</label>
          <UiSelect
            inputId="aj-st"
            options={STATUSES}
            value={status}
            onChange={v => {
              setStatus(v);
              reload(v);
            }}
            showClear
            placeholder="All"
            ariaLabel="Status"
          />
        </div>
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Document</th>
              <th>Customer</th>
              <th>Type</th>
              <th>Reason</th>
              <th>GL date</th>
              <th>Status</th>
              <th className="num">Amount</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="No adjustments" message="No adjustments match the filter." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr key={r.id}>
                  <td>
                    <b>{r.number}</b>
                  </td>
                  <td>{r.transactionNumber}</td>
                  <td>{r.customerName}</td>
                  <td>{label(r.type)}</td>
                  <td>{label(r.reason)}</td>
                  <td>{r.glDate}</td>
                  <td>
                    <UiTag value={r.status} severity={adjustmentSeverity(r.status)} />
                  </td>
                  <td className="num">
                    {r.currency} {fmtNumber(r.amount, '1.2-2')}
                  </td>
                  <td className="num">
                    {r.status === 'Pending' && auth.can('AR.ADJUST') && (
                      <>
                        <UiButton label="Approve" size="small" text onClick={() => act(r, 'approve')} />
                        <UiButton
                          label="Reject"
                          size="small"
                          severity="danger"
                          text
                          onClick={() => act(r, 'reject')}
                        />
                      </>
                    )}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={total} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />
    </>
  );
}
