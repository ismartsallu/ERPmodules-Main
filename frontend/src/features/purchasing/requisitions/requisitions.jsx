import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { useInvContext } from '@/features/inventory/transactions/inv-context';
import { EmptyState, PageHeader, UiButton, UiDialog, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { REQ_STATUSES, reqSeverity } from './req-util';

/** Requisition list with status / search / mine filters, paging, and "create from reorder". */
export function Requisitions() {
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();
  const ctx = useInvContext();

  const [status, setStatus] = useState(null);
  const [q, setQ] = useState('');
  const [mine, setMine] = useState(false);
  const [rows, setRows] = useState([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [reorderOpen, setReorderOpen] = useState(false);
  const [orgId, setOrgId] = useState(null);

  const load = async (p = page, ps = pageSize, st = status, query = q, m = mine) => {
    const params = { page: String(p + 1), pageSize: String(ps) };
    if (st) params.status = st;
    if (query.trim()) params.q = query.trim();
    if (m) params.mine = 'true';
    setLoading(true);
    try {
      const r = await http.get('/api/po/requisitions', { params });
      setRows(r.rows ?? []);
      setTotal(r.total ?? 0);
    } catch (e) {
      setRows([]);
      setTotal(0);
      toast.add({ severity: 'error', summary: 'Could not load requisitions', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    ctx.ensure().catch(() => {});
  }, [ctx]);

  useEffect(() => {
    load(page, pageSize, status, q, mine);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, pageSize, status, mine]);

  const reload = () => {
    if (page === 0) load(0, pageSize, status, q, mine);
    else setPage(0);
  };

  const reorder = async () => {
    setBusy(true);
    try {
      const r = await http.post('/api/po/requisitions/from-reorder', { orgId });
      setReorderOpen(false);
      if (r.created && r.requisition) {
        toast.add({ severity: 'success', summary: 'Draft requisition created', detail: r.requisition.number });
        navigate('/po/requisitions/' + r.requisition.id);
      } else {
        toast.add({ severity: 'info', summary: 'Nothing to reorder', detail: 'No item is below its minimum quantity.' });
      }
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not create requisition', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <style>{'tr.clickable { cursor: pointer }'}</style>
      <PageHeader title="Purchase requisitions" subtitle={`${total} requisitions`}>
        {auth.can('PO.REQ_ENTER') && (
          <>
            <UiButton icon="refresh" label="Create from reorder" severity="secondary" outlined onClick={() => setReorderOpen(true)} />
            <UiButton icon="plus" label="New requisition" onClick={() => navigate('/po/requisitions/new')} />
          </>
        )}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="rq-q">Search</label>
          <input
            id="rq-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={e => setQ(e.target.value)}
            onKeyDown={e => e.key === 'Enter' && reload()}
            placeholder="Search number or description"
            aria-label="Search requisitions"
          />
        </div>
        <div className="field">
          <label>Status</label>
          <UiSelect
            options={REQ_STATUSES}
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
        <div className="field check">
          <input
            id="rq-mine"
            type="checkbox"
            checked={mine}
            onChange={e => {
              setMine(e.target.checked);
              if (page !== 0) setPage(0);
            }}
          />
          <label htmlFor="rq-mine">My requisitions</label>
        </div>
        <UiButton label="Search" icon="search" onClick={reload} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Description</th>
              <th>Prepared by</th>
              <th>Created</th>
              <th className="num">Total (SAR)</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.id} className="clickable" tabIndex={0} onClick={() => navigate('/po/requisitions/' + r.id)} onKeyDown={e => e.key === 'Enter' && navigate('/po/requisitions/' + r.id)}>
                <td><b>{r.number}</b></td>
                <td>{r.description}</td>
                <td>{r.preparer}</td>
                <td>{(r.createdAt ?? '').slice(0, 10)}</td>
                <td className="num">{fmtNumber(r.total, '1.2-2')}</td>
                <td>
                  <UiTag value={r.status} severity={reqSeverity(r.status)} />
                  {r.isEmergency && <UiTag value="Emergency" severity="danger" />}
                </td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={6}>
                  <EmptyState title="No requisitions" message="No requisitions match the filters." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={total} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />

      <UiDialog
        header="Create from reorder"
        visible={reorderOpen}
        onVisibleChange={setReorderOpen}
        width="min(460px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setReorderOpen(false)} />
            <UiButton label="Create" loading={busy} disabled={!orgId} onClick={reorder} />
          </>
        }
      >
        <p>Creates a draft requisition for every item whose on-hand plus open purchase quantity is below its minimum.</p>
        <div className="field">
          <label htmlFor="ro-org">Inventory organisation</label>
          <UiSelect
            inputId="ro-org"
            options={ctx.orgs}
            optionLabel="name"
            optionValue="id"
            value={orgId}
            onChange={setOrgId}
            placeholder="Select organisation"
            ariaLabel="Inventory organisation"
          />
        </div>
      </UiDialog>
    </>
  );
}
