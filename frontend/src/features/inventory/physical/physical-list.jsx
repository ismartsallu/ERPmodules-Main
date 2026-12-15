import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { useInvContext } from '@/features/inventory/transactions/inv-context';
import { OrgBar } from '@/features/inventory/transactions/parts';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiDialog, UiMultiSelect, UiNumber, UiSelect, UiTableWrap, UiTag, useToast } from '@/components/ui';

export const PHYSICAL_STATUSES = ['Draft', 'Frozen', 'Completed', 'Cancelled'];
export const physicalSeverity = s => (s === 'Completed' ? 'success' : s === 'Cancelled' ? 'danger' : s === 'Frozen' ? 'warn' : 'secondary');

/** Physical inventories of the selected org, with a dialog to define a new one. */
export function PhysicalList() {
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();
  const ctx = useInvContext();

  const [status, setStatus] = useState(null);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [dialog, setDialog] = useState(false);
  const [subs, setSubs] = useState([]);
  const [description, setDescription] = useState('');
  const [all, setAll] = useState(true);
  const [subIds, setSubIds] = useState([]);
  const [freeze, setFreeze] = useState(true);
  const [pct, setPct] = useState(null);
  const [value, setValue] = useState(null);

  const load = useCallback(
    async (orgId = ctx.orgId, st = status) => {
      if (!orgId) return;
      const params = { orgId: String(orgId) };
      if (st) params.status = st;
      setLoading(true);
      try {
        setRows(await http.get('/api/inv/physical', { params }));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load physical inventories', detail: errorText(e) });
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

  const openNew = async () => {
    if (!ctx.orgId) return;
    setSubs((await ctx.subInventories(ctx.orgId)).filter(s => s.isActive && s.quantityTracked));
    setDescription('');
    setAll(true);
    setSubIds([]);
    setFreeze(true);
    setPct(null);
    setValue(null);
    setDialog(true);
  };

  const create = async () => {
    setBusy(true);
    try {
      const r = await http.post('/api/inv/physical', {
        orgId: ctx.orgId,
        description: description.trim() || null,
        allSubInventories: all,
        subInventoryIds: all ? null : subIds,
        freezeTransactions: freeze,
        approvalTolerancePct: pct,
        approvalToleranceValue: value,
      });
      setDialog(false);
      navigate('/inv/physical/' + r.id);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not create', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <style>{'tr.clickable { cursor: pointer } .pl-toolbar .ui-select { width: 14rem }'}</style>
      <PageHeader title="Physical inventory" subtitle={`${rows.length} physical inventories`}>
        {auth.can('INV.PHYSICAL') && <UiButton icon="plus" label="New physical inventory" onClick={openNew} />}
      </PageHeader>
      <OrgBar />
      <section className="toolbar pl-toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="pi-status">Status</label>
          <UiSelect inputId="pi-status" options={PHYSICAL_STATUSES} value={status} onChange={setStatus} showClear placeholder="All statuses" ariaLabel="Status" />
        </div>
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Description</th>
              <th>Snapshot</th>
              <th>Freeze</th>
              <th className="num">Tags</th>
              <th className="num">Counted</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.id} className="clickable" tabIndex={0} onClick={() => navigate('/inv/physical/' + r.id)} onKeyDown={e => e.key === 'Enter' && navigate('/inv/physical/' + r.id)}>
                <td><b>{r.number}</b></td>
                <td>{r.description}</td>
                <td>{r.snapshotDate}</td>
                <td>{r.freezeTransactions ? 'Yes' : 'No'}</td>
                <td className="num">{r.tags}</td>
                <td className="num">{r.counted}</td>
                <td><UiTag value={r.status} severity={physicalSeverity(r.status)} /></td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No physical inventories" message="Nothing defined for this organisation and status." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header="New physical inventory"
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(560px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Create" loading={busy} disabled={!all && !subIds.length} onClick={create} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field span-2">
            <label htmlFor="pi-desc">Description</label>
            <input id="pi-desc" className="ui-input" value={description} onChange={e => setDescription(e.target.value)} maxLength={240} />
          </div>
          <div className="field check span-2">
            <UiCheckbox inputId="pi-all" binary checked={all} onChange={setAll} />
            <label htmlFor="pi-all">All sub-inventories</label>
          </div>
          {!all && (
            <div className="field span-2">
              <label htmlFor="pi-subs">Sub-inventories</label>
              <UiMultiSelect inputId="pi-subs" options={subs} optionLabel="code" optionValue="id" value={subIds} onChange={setSubIds} ariaLabel="Sub-inventories" placeholder="Select sub-inventories" />
            </div>
          )}
          <div className="field check span-2">
            <UiCheckbox inputId="pi-freeze" binary checked={freeze} onChange={setFreeze} />
            <label htmlFor="pi-freeze">Freeze transactions while counting</label>
          </div>
          <div className="field">
            <label htmlFor="pi-pct">Approval tolerance %</label>
            <UiNumber inputId="pi-pct" value={pct} onChange={setPct} min={0} maxFractionDigits={2} ariaLabel="Approval tolerance percent" />
          </div>
          <div className="field">
            <label htmlFor="pi-val">Approval tolerance value</label>
            <UiNumber inputId="pi-val" value={value} onChange={setValue} min={0} maxFractionDigits={2} ariaLabel="Approval tolerance value" />
          </div>
        </div>
      </UiDialog>
    </>
  );
}
