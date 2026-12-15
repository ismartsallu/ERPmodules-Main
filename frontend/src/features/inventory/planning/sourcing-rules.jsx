import { useCallback, useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { useInvContext } from '@/features/inventory/transactions/inv-context';
import { ItemPicker, OrgBar } from '@/features/inventory/transactions/parts';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiDialog, UiSelect, UiTableWrap, UiTag, label as fmtLabel, useToast } from '@/components/ui';

const TYPES = ['Supplier', 'Organization', 'SubInventory'];

/** Replenishment sourcing rules of the selected org (most specific rule wins: item+sub-inventory, sub-inventory, item+org, org). */
export function SourcingRules() {
  const toast = useToast();
  const ctx = useInvContext();

  const [rows, setRows] = useState([]);
  const [subs, setSubs] = useState([]);
  const [suppliers, setSuppliers] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [dlg, setDlg] = useState(false);
  const [editId, setEditId] = useState(null);
  const [item, setItem] = useState(null);
  const [sub, setSub] = useState(null);
  const [type, setType] = useState('Supplier');
  const [supplier, setSupplier] = useState(null);
  const [srcOrg, setSrcOrg] = useState(null);
  const [srcSub, setSrcSub] = useState(null);
  const [active, setActive] = useState(true);

  const otherOrgs = ctx.orgs.filter(o => o.id !== ctx.orgId);

  const load = useCallback(
    async (orgId = ctx.orgId) => {
      if (!orgId) return;
      setLoading(true);
      try {
        setRows(await http.get('/api/inv/min-max/sources', { params: { orgId } }));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load rules', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [ctx.orgId, toast],
  );

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
    http
      .get('/api/po/suppliers', { params: { status: 'Active', take: '200' } })
      .then(s => setSuppliers(Array.isArray(s) ? s : s.rows ?? []))
      .catch(() => {});
  }, [ctx, toast]);

  useEffect(() => {
    setSubs([]);
    if (!ctx.orgId) return;
    ctx.subInventories(ctx.orgId).then(setSubs).catch(() => {});
    load(ctx.orgId);
  }, [ctx.orgId, ctx, load]);

  const openNew = () => {
    setEditId(null);
    setItem(null);
    setSub(null);
    setType('Supplier');
    setSupplier(null);
    setSrcOrg(null);
    setSrcSub(null);
    setActive(true);
    setDlg(true);
  };

  const edit = r => {
    setEditId(r.id);
    setItem(r.itemId ? { id: r.itemId, code: r.itemCode ?? '', description: '', primaryUomId: 0, uom: null, label: r.itemCode ?? '' } : null);
    setSub(r.subInventoryId);
    setType(r.sourceType);
    setSupplier(r.supplierId);
    setSrcOrg(r.sourceOrgId);
    setSrcSub(r.sourceSubInventoryId);
    setActive(r.isActive);
    setDlg(true);
  };

  const save = async () => {
    const body = {
      orgId: ctx.orgId,
      subInventoryId: sub,
      itemId: item?.id ?? null,
      sourceType: type,
      sourceOrgId: type === 'Organization' ? srcOrg : null,
      sourceSubInventoryId: type === 'SubInventory' ? srcSub : null,
      supplierId: type === 'Supplier' ? supplier : null,
      isActive: active,
    };
    setBusy(true);
    try {
      await (editId ? http.put(`/api/inv/min-max/sources/${editId}`, body) : http.post('/api/inv/min-max/sources', body));
      toast.add({ severity: 'success', summary: 'Rule saved' });
      setDlg(false);
      await load(ctx.orgId);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not save rule', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <style>{'.sr-actions { text-align: end }'}</style>
      <PageHeader title="Replenishment sourcing rules" subtitle={`${rows.length} rules`}>
        <UiButton icon="plus" label="New rule" onClick={openNew} />
      </PageHeader>
      <OrgBar />
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Applies to</th>
              <th>Source</th>
              <th>Active</th>
              <th className="sr-actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.id}>
                <td>
                  {r.itemCode ?? 'All items'} / {r.subInventoryCode ?? 'whole organization'}
                </td>
                <td>
                  {fmtLabel(r.sourceType)}:{' '}
                  {r.sourceType === 'Supplier' ? r.supplierName ?? 'any supplier' : r.sourceType === 'Organization' ? r.sourceOrgCode : r.sourceSubInventoryCode}
                </td>
                <td><UiTag value={r.isActive ? 'Active' : 'Inactive'} severity={r.isActive ? 'success' : 'secondary'} /></td>
                <td className="sr-actions">
                  <UiButton icon="pencil" text ariaLabel="Edit rule" onClick={() => edit(r)} />
                </td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={4}>
                  <EmptyState title="No sourcing rules" message="Without a rule, a run cannot create supply." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={editId ? 'Edit rule' : 'New rule'}
        visible={dlg}
        onVisibleChange={setDlg}
        width="min(560px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDlg(false)} />
            <UiButton label="Save" icon="check" loading={busy} onClick={save} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="sr-item">Item (blank = all)</label>
            <ItemPicker inputId="sr-item" value={item} onChange={setItem} orgId={ctx.orgId} />
          </div>
          <div className="field">
            <label htmlFor="sr-sub">Sub-inventory (blank = whole org)</label>
            <UiSelect
              inputId="sr-sub"
              options={subs}
              optionLabel="code"
              optionValue="id"
              value={sub}
              onChange={setSub}
              showClear
              placeholder="Whole organization"
              ariaLabel="Planned sub-inventory"
            />
          </div>
          <div className="field">
            <label htmlFor="sr-type">Source type</label>
            <UiSelect inputId="sr-type" options={TYPES} value={type} onChange={setType} ariaLabel="Source type" />
          </div>
          {type === 'Supplier' ? (
            <div className="field">
              <label htmlFor="sr-sup">Supplier (optional)</label>
              <UiSelect
                inputId="sr-sup"
                options={suppliers}
                optionLabel="name"
                optionValue="id"
                value={supplier}
                onChange={setSupplier}
                showClear
                filter
                placeholder="Any"
                ariaLabel="Supplier"
              />
            </div>
          ) : type === 'Organization' ? (
            <div className="field">
              <label htmlFor="sr-org">Source organization</label>
              <UiSelect
                inputId="sr-org"
                options={otherOrgs}
                optionLabel="name"
                optionValue="id"
                value={srcOrg}
                onChange={setSrcOrg}
                placeholder="Select"
                ariaLabel="Source organization"
              />
            </div>
          ) : (
            <div className="field">
              <label htmlFor="sr-ssub">Source sub-inventory</label>
              <UiSelect
                inputId="sr-ssub"
                options={subs}
                optionLabel="code"
                optionValue="id"
                value={srcSub}
                onChange={setSrcSub}
                placeholder="Select"
                ariaLabel="Source sub-inventory"
              />
            </div>
          )}
          <div className="field check">
            <UiCheckbox inputId="sr-act" binary checked={active} onChange={setActive} />
            <label htmlFor="sr-act">Rule is active</label>
          </div>
        </div>
      </UiDialog>
    </>
  );
}
