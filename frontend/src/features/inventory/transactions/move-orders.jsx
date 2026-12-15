import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiSelect, UiTableWrap, UiTag, label as fmtLabel, useToast } from '@/components/ui';
import { useInvContext } from './inv-context';
import { OrgBar } from './parts';
import { moveOrderSeverity } from './txn-util';

export const MO_STATUSES = ['Draft', 'PendingApproval', 'Approved', 'Rejected', 'PartiallyTransacted', 'Closed', 'Cancelled'];

/** Move orders of the selected org, filtered by status. */
export function MoveOrders() {
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();
  const ctx = useInvContext();

  const [status, setStatus] = useState(null);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);

  const load = useCallback(
    async (orgId = ctx.orgId, st = status) => {
      if (!orgId) return;
      const params = { orgId: String(orgId) };
      if (st) params.status = st;
      setLoading(true);
      try {
        setRows(await http.get('/api/inv/move-orders', { params }));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load move orders', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [ctx.orgId, status, toast],
  );

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
  }, [ctx, toast]);

  useEffect(() => {
    if (ctx.orgId) load(ctx.orgId, status);
  }, [ctx.orgId, status, load]);

  return (
    <>
      <style>{'tr.clickable { cursor: pointer } .mo-toolbar .ui-select { width: 14rem }'}</style>
      <PageHeader title="Move orders" subtitle={`${rows.length} move orders`}>
        {auth.can('INV.MOVE_ORDER') && <UiButton icon="plus" label="New move order" onClick={() => navigate('/inv/move-orders/new')} />}
      </PageHeader>
      <OrgBar />
      <section className="toolbar mo-toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="mo-status">Status</label>
          <UiSelect inputId="mo-status" options={MO_STATUSES} value={status} onChange={setStatus} showClear placeholder="All statuses" ariaLabel="Status" />
        </div>
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Type</th>
              <th>Description</th>
              <th>Required</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.id} className="clickable" tabIndex={0} onClick={() => navigate('/inv/move-orders/' + r.id)} onKeyDown={e => e.key === 'Enter' && navigate('/inv/move-orders/' + r.id)}>
                <td><b>{r.number}</b></td>
                <td>{fmtLabel(r.type)}</td>
                <td>{r.description}</td>
                <td>{r.dateRequired}</td>
                <td><UiTag value={r.status} severity={moveOrderSeverity(r.status)} /></td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={5}>
                  <EmptyState title="No move orders" message="No move orders for this organisation and status." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
    </>
  );
}
