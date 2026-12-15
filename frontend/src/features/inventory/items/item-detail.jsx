import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { Attachments } from '@/features/admin/files/attachments';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiChips, UiDialog, UiNumber, UiSelect, UiTab, UiTableWrap, UiTabs, UiTag, useToast } from '@/components/ui';
import { statusSeverity } from './item-list';

const opts = a => a.map(v => ({ label: v, value: v }));
const TYPES = opts(['Inventory', 'NonInventory', 'FixedAsset', 'Service']);
const SERIALS = opts(['None', 'AtReceipt', 'AtIssue']);
const EVD_OPTS = [
  { label: 'E - Essential', value: 'E' },
  { label: 'V - Vital', value: 'V' },
  { label: 'D - Desirable', value: 'D' },
];

const blank = segments => ({
  segments: Array(segments).fill(''),
  description: '',
  longDescription: null,
  itemType: 'Inventory',
  statusCode: 'ACTIVE',
  primaryUomId: null,
  purchasingUomId: null,
  stockable: true,
  purchasable: true,
  customerOrderable: true,
  transactable: true,
  unitWeight: null,
  weightUom: null,
  length: null,
  width: null,
  height: null,
  unitVolume: null,
  dimensionUom: null,
  countryOfOrigin: null,
  barcode: null,
  supplierBarcode: null,
  taxCode: null,
  isTemplate: false,
});

const blankLink = () => ({ subInventoryId: null, minQty: null, maxQty: null, fixedLotMultiple: null, minOrderQty: null, maxOrderQty: null });

/** Item detail workbench: create or edit one item across Main / Organisations / Categories / Sub-inventories / Variants / Attachments. */
export function ItemDetail() {
  const { id: routeId } = useParams();
  const navigate = useNavigate();
  const toast = useToast();
  const canManage = useAuth().can('INV.ITEM_MANAGE');

  const id = routeId && routeId !== 'new' ? Number(routeId) : null;

  const [tab, setTab] = useState('main');
  const [busy, setBusy] = useState(false);
  const [form, setForm] = useState(() => blank(1));
  const [struct, setStruct] = useState({ delimiter: '-', segmentNames: ['Item'], segmentLengths: [40] });
  const [uoms, setUoms] = useState([]);
  const [statuses, setStatuses] = useState([]);
  const [allOrgs, setAllOrgs] = useState([]);
  const [sets, setSets] = useState([]);
  const [catOpts, setCatOpts] = useState({});
  const [catSel, setCatSel] = useState({});
  const [effective, setEffective] = useState(null);

  const [orgRows, setOrgRows] = useState([]);
  const [orgDialog, setOrgDialog] = useState(false);
  const [orgEdit, setOrgEdit] = useState(false);
  const [orgForm, setOrgForm] = useState({});
  const [dlgSubs, setDlgSubs] = useState([]);
  const [dlgLocs, setDlgLocs] = useState([]);

  const [siOrg, setSiOrg] = useState(null);
  const [links, setLinks] = useState([]);
  const [siOpts, setSiOpts] = useState([]);
  const [linkForm, setLinkForm] = useState(blankLink);

  const [planning, setPlanning] = useState({ evdClass: null, movementCode: null });
  const [attrs, setAttrs] = useState([{ name: 'SIZE', values: [] }]);
  const [variants, setVariants] = useState([]);

  const assignedOrgs = orgRows.filter(o => o.isActive).map(o => ({ label: o.orgCode, value: o.orgId }));
  const availableOrgs = allOrgs.filter(o => !orgRows.some(r => r.orgId === o.value));
  const combos = (() => {
    const a = attrs.filter(x => x.name.trim() && x.values.length);
    return a.length ? a.reduce((n, x) => n * x.values.length, 1) : 0;
  })();

  const fail = useCallback((summary, e) => toast.add({ severity: 'error', summary, detail: errorText(e) }), [toast]);
  const get = useCallback((url, fallback) => http.get(url).catch(() => fallback), []);

  const loadItem = useCallback(
    async itemId => {
      try {
        const r = await http.get(`/api/inv/items/${itemId}`);
        setForm(r.item);
        setEffective(r.effective);
        breadcrumbService.setDetail(r.item.code ?? null);
        setCatSel(Object.fromEntries((r.categories ?? []).map(c => [c.setId, c.categoryId])));
      } catch (e) {
        fail('Could not load item', e);
      }
    },
    [fail],
  );

  const loadOrgs = useCallback(async itemId => setOrgRows(await get(`/api/inv/items/${itemId}/orgs`, [])), [get]);
  const loadVariants = useCallback(async itemId => setVariants(await get(`/api/inv/items/${itemId}/variants`, [])), [get]);
  const loadPlanning = useCallback(async itemId => setPlanning(await get(`/api/inv/items/${itemId}/planning`, { evdClass: null, movementCode: null })), [get]);

  useEffect(() => {
    let active = true;
    (async () => {
      setTab('main');
      const [st, uomList, statusList, orgList, catSetList] = await Promise.all([
        get('/api/inv/item-code-structure', { delimiter: '-', segmentNames: ['Item'], segmentLengths: [40] }),
        get('/api/inv/uoms', []),
        get('/api/inv/item-statuses', []),
        get('/api/inv/orgs', []),
        get('/api/inv/category-sets', []),
      ]);
      if (!active) return;
      setStruct(st);
      setUoms(uomList.map(u => ({ label: `${u.code} - ${u.name}`, value: u.id })));
      setStatuses(statusList.map(s => ({ label: s.code, value: s.code })));
      setAllOrgs(orgList.map(o => ({ label: `${o.code} - ${o.name}`, value: o.id })));
      setSets(catSetList);
      const co = {};
      await Promise.all(
        catSetList.map(async s => {
          co[s.id] = await get(`/api/inv/category-sets/${s.id}/categories`, []);
        }),
      );
      if (!active) return;
      setCatOpts(co);
      setCatSel({});
      if (id === null) {
        setForm(blank(st.segmentNames.length));
        setEffective(null);
        return;
      }
      await loadItem(id);
      await Promise.all([loadOrgs(id), loadVariants(id), loadPlanning(id)]);
    })();
    return () => {
      active = false;
    };
  }, [id, get, loadItem, loadOrgs, loadVariants, loadPlanning]);

  const handleTypeChanged = newType => {
    setForm(f => {
      const next = { ...f, itemType: newType };
      if (newType === 'NonInventory' || newType === 'Service') next.stockable = false;
      if (newType === 'FixedAsset') next.customerOrderable = false;
      return next;
    });
  };

  const catPayload = () =>
    Object.entries(catSel)
      .filter(([, v]) => v)
      .map(([k, v]) => ({ setId: Number(k), categoryId: v }));

  const save = async () => {
    setBusy(true);
    try {
      if (id === null) {
        const created = await http.post('/api/inv/items', { ...form, categories: catPayload() });
        toast.add({ severity: 'success', summary: 'Item created' });
        navigate(`/inv/items/${created.id}`);
      } else {
        await http.put(`/api/inv/items/${id}`, { ...form, segments: null, categories: catPayload() });
        toast.add({ severity: 'success', summary: 'Item saved' });
        await loadItem(id);
      }
    } catch (e) {
      fail('Save failed', e);
    } finally {
      setBusy(false);
    }
  };

  const saveCategories = async () => {
    try {
      await http.put(`/api/inv/items/${id}/categories`, catPayload());
      toast.add({ severity: 'success', summary: 'Categories saved' });
    } catch (e) {
      fail('Could not save categories', e);
    }
  };

  const savePlanning = async () => {
    try {
      await http.put(`/api/inv/items/${id}/planning`, planning);
      toast.add({ severity: 'success', summary: 'Planning saved' });
    } catch (e) {
      fail('Could not save planning', e);
    }
  };

  const loadSubs = async oid => {
    const s = await get(`/api/inv/orgs/${oid}/sub-inventories`, []);
    setDlgSubs(s.map(x => ({ label: `${x.code} - ${x.name}`, value: x.id })));
  };

  const loadLocs = async sid => {
    const l = await get(`/api/inv/sub-inventories/${sid}/locators`, []);
    setDlgLocs(l.map(x => ({ label: x.code, value: x.id })));
  };

  const openOrg = async o => {
    setOrgEdit(!!o);
    setOrgForm(o ? { ...o } : { orgId: null, statusCode: null, serialControl: 'None', lotControlled: false, isActive: true });
    setDlgSubs([]);
    setDlgLocs([]);
    if (o) {
      await loadSubs(o.orgId);
      if (o.defaultSubInventoryId) await loadLocs(o.defaultSubInventoryId);
    }
    setOrgDialog(true);
  };

  const pickDefaultSub = async subId => {
    setOrgForm(f => ({ ...f, defaultSubInventoryId: subId, defaultLocatorId: null }));
    setDlgLocs([]);
    if (subId) await loadLocs(subId);
  };

  const saveOrg = async () => {
    try {
      if (orgEdit) await http.put(`/api/inv/items/${id}/orgs/${orgForm.orgId}`, orgForm);
      else {
        if (!orgForm.orgId) {
          toast.add({ severity: 'warn', summary: 'Choose an organisation' });
          return;
        }
        await http.post(`/api/inv/items/${id}/orgs`, orgForm);
      }
      setOrgDialog(false);
      await loadOrgs(id);
    } catch (e) {
      fail('Could not save organisation controls', e);
    }
  };

  const deactivateOrg = async o => {
    try {
      await http.delete(`/api/inv/items/${id}/orgs/${o.orgId}`);
      await loadOrgs(id);
    } catch (e) {
      fail('Could not deactivate', e);
    }
  };

  const loadLinks = async oid => setLinks(await get(`/api/inv/items/${id}/orgs/${oid}/sub-inventories`, []));

  const pickSiOrg = async oid => {
    setSiOrg(oid);
    setLinks([]);
    setSiOpts([]);
    if (!oid) return;
    const s = await get(`/api/inv/orgs/${oid}/sub-inventories`, []);
    setSiOpts(s.map(x => ({ label: `${x.code} - ${x.name}`, value: x.id })));
    await loadLinks(oid);
  };

  const link = async () => {
    try {
      await http.post(`/api/inv/items/${id}/orgs/${siOrg}/sub-inventories`, linkForm);
      setLinkForm(blankLink());
      await loadLinks(siOrg);
    } catch (e) {
      fail('Could not link sub-inventory', e);
    }
  };

  const unlink = async l => {
    try {
      await http.delete(`/api/inv/items/${id}/orgs/${siOrg}/sub-inventories/${l.subInventoryId}`);
      await loadLinks(siOrg);
    } catch (e) {
      fail('Could not remove link', e);
    }
  };

  const generate = async () => {
    const attributes = {};
    for (const a of attrs) if (a.name.trim() && a.values.length) attributes[a.name.trim()] = a.values;
    try {
      const r = await http.post(`/api/inv/items/${id}/variants`, { attributes });
      toast.add({
        severity: 'success',
        summary: 'Variants generated',
        detail: `${r.created.length} created, ${r.skipped} already existed.`,
      });
      await loadVariants(id);
    } catch (e) {
      fail('Could not generate variants', e);
    }
  };

  const catsSection = (
    <div className="form-grid cols-1">
      {sets.map(s => (
        <div key={s.id} className="field">
          <label htmlFor={`cat${s.id}`}>
            {s.name} ({s.code}){s.isMandatory ? ' *' : ''}
          </label>
          <UiSelect
            inputId={`cat${s.id}`}
            options={catOpts[s.id] ?? []}
            optionLabel="code"
            optionValue="id"
            value={catSel[s.id] ?? null}
            onChange={v => setCatSel(prev => ({ ...prev, [s.id]: v }))}
            showClear={!s.isMandatory}
            filter
            disabled={!canManage}
            placeholder="Select category"
          />
        </div>
      ))}
      {!sets.length && <span className="muted">No category sets defined.</span>}
    </div>
  );

  return (
    <>
      <style>{`
        .id-cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(22rem, 1fr)); gap: 1rem; padding-top: 1rem; align-items: start; }
        .id-eff { font-size: .8rem; color: var(--ui-text-muted); margin-top: .75rem; }
        .id-toolbar .ui-select, .id-toolbar .ui-number { width: 12rem; }
        .id-attr { display: grid; grid-template-columns: 12rem 1fr auto; gap: .5rem; align-items: start; margin-bottom: .5rem; }
      `}</style>
      <PageHeader title={id ? form.code ?? '' : 'New item'} subtitle={id ? form.description : ''}>
        {id && (
          <>
            <UiTag severity={statusSeverity(form.statusCode)} value={form.statusCode} />
            {form.isTemplate && <UiTag severity="info" value="Template" />}
            {form.templateId && <UiTag severity="secondary" value={form.variantAttributes ?? 'Variant'} />}
          </>
        )}
        {canManage && <UiButton icon="save" label="Save" loading={busy} onClick={save} />}
      </PageHeader>

      <UiTabs value={tab} onValueChange={setTab}>
        <UiTab value="main" label="Main">
          <div className="id-cards">
            <section className="surface-card">
              <h3 className="card-title">Identification</h3>
              <div className="form-grid">
                {!id &&
                  struct.segmentNames.map((n, idx) => (
                    <div key={idx} className="field">
                      <label htmlFor={`seg${idx}`}>
                        {n} (max {struct.segmentLengths[idx]})
                      </label>
                      <input
                        className="ui-input mono"
                        id={`seg${idx}`}
                        value={form.segments?.[idx] ?? ''}
                        onChange={e =>
                          setForm(f => ({
                            ...f,
                            segments: f.segments.map((sv, si) => (si === idx ? e.target.value : sv)),
                          }))
                        }
                        maxLength={struct.segmentLengths[idx]}
                      />
                    </div>
                  ))}
                <div className="field span-2">
                  <label htmlFor="desc">Description</label>
                  <input
                    className="ui-input"
                    id="desc"
                    maxLength={240}
                    value={form.description}
                    onChange={e => setForm(f => ({ ...f, description: e.target.value }))}
                    disabled={!canManage}
                  />
                </div>
                <div className="field span-2">
                  <label htmlFor="ldesc">Long description</label>
                  <textarea
                    className="ui-textarea"
                    id="ldesc"
                    rows={3}
                    maxLength={4000}
                    value={form.longDescription ?? ''}
                    onChange={e => setForm(f => ({ ...f, longDescription: e.target.value || null }))}
                    disabled={!canManage}
                  />
                </div>
                <div className="field">
                  <label htmlFor="itype">Item type</label>
                  <UiSelect optionLabel="label" optionValue="value" inputId="itype" options={TYPES} value={form.itemType} onChange={handleTypeChanged} disabled={!canManage} />
                </div>
                <div className="field">
                  <label htmlFor="istatus">Status</label>
                  <UiSelect
                    optionLabel="label"
                    optionValue="value"
                    inputId="istatus"
                    options={statuses}
                    value={form.statusCode}
                    onChange={v => setForm(f => ({ ...f, statusCode: v }))}
                    disabled={!canManage}
                  />
                </div>
                <div className="field check span-2">
                  <UiCheckbox inputId="tpl" binary checked={form.isTemplate} onChange={v => setForm(f => ({ ...f, isTemplate: v }))} disabled={!canManage} />
                  <label htmlFor="tpl">Template (generates variants)</label>
                </div>
              </div>
            </section>

            <section className="surface-card">
              <h3 className="card-title">Units and control flags</h3>
              <div className="form-grid">
                <div className="field">
                  <label htmlFor="puom">Primary UOM</label>
                  <UiSelect
                    optionLabel="label"
                    optionValue="value"
                    inputId="puom"
                    options={uoms}
                    value={form.primaryUomId}
                    onChange={v => setForm(f => ({ ...f, primaryUomId: v }))}
                    filter
                    disabled={!canManage}
                  />
                </div>
                <div className="field">
                  <label htmlFor="buom">Purchasing UOM</label>
                  <UiSelect
                    optionLabel="label"
                    optionValue="value"
                    inputId="buom"
                    options={uoms}
                    value={form.purchasingUomId}
                    onChange={v => setForm(f => ({ ...f, purchasingUomId: v }))}
                    showClear
                    filter
                    disabled={!canManage}
                  />
                </div>
                <div className="field check">
                  <UiCheckbox inputId="f1" binary checked={form.stockable} onChange={v => setForm(f => ({ ...f, stockable: v }))} disabled={!canManage} />
                  <label htmlFor="f1">Stockable</label>
                </div>
                <div className="field check">
                  <UiCheckbox inputId="f2" binary checked={form.purchasable} onChange={v => setForm(f => ({ ...f, purchasable: v }))} disabled={!canManage} />
                  <label htmlFor="f2">Purchasable</label>
                </div>
                <div className="field check">
                  <UiCheckbox inputId="f3" binary checked={form.transactable} onChange={v => setForm(f => ({ ...f, transactable: v }))} disabled={!canManage} />
                  <label htmlFor="f3">Transactable</label>
                </div>
                <div className="field check">
                  <UiCheckbox inputId="f4" binary checked={form.customerOrderable} onChange={v => setForm(f => ({ ...f, customerOrderable: v }))} disabled={!canManage} />
                  <label htmlFor="f4">Customer orderable</label>
                </div>
              </div>
              {effective && (
                <div className="id-eff">
                  Effective (item and status): {effective.stockable ? 'stockable' : 'not stockable'},{' '}
                  {effective.purchasable ? 'purchasable' : 'not purchasable'}, {effective.transactable ? 'transactable' : 'not transactable'},{' '}
                  {effective.customerOrderable ? 'orderable' : 'not orderable'}
                </div>
              )}
            </section>

            <section className="surface-card">
              <h3 className="card-title">Physical</h3>
              <div className="form-grid">
                <div className="field">
                  <label htmlFor="w">Unit weight</label>
                  <UiNumber inputId="w" value={form.unitWeight} onChange={v => setForm(f => ({ ...f, unitWeight: v }))} maxFractionDigits={4} disabled={!canManage} />
                </div>
                <div className="field">
                  <label htmlFor="wu">Weight UOM</label>
                  <input className="ui-input" id="wu" maxLength={10} value={form.weightUom ?? ''} onChange={e => setForm(f => ({ ...f, weightUom: e.target.value || null }))} disabled={!canManage} />
                </div>
                <div className="field">
                  <label htmlFor="l">Length</label>
                  <UiNumber inputId="l" value={form.length} onChange={v => setForm(f => ({ ...f, length: v }))} maxFractionDigits={4} disabled={!canManage} />
                </div>
                <div className="field">
                  <label htmlFor="wd">Width</label>
                  <UiNumber inputId="wd" value={form.width} onChange={v => setForm(f => ({ ...f, width: v }))} maxFractionDigits={4} disabled={!canManage} />
                </div>
                <div className="field">
                  <label htmlFor="h">Height</label>
                  <UiNumber inputId="h" value={form.height} onChange={v => setForm(f => ({ ...f, height: v }))} maxFractionDigits={4} disabled={!canManage} />
                </div>
                <div className="field">
                  <label htmlFor="vol">Unit volume</label>
                  <UiNumber inputId="vol" value={form.unitVolume} onChange={v => setForm(f => ({ ...f, unitVolume: v }))} maxFractionDigits={4} disabled={!canManage} />
                </div>
                <div className="field">
                  <label htmlFor="du">Dimension UOM</label>
                  <input className="ui-input" id="du" maxLength={10} value={form.dimensionUom ?? ''} onChange={e => setForm(f => ({ ...f, dimensionUom: e.target.value || null }))} disabled={!canManage} />
                </div>
              </div>
            </section>

            <section className="surface-card">
              <h3 className="card-title">Identifiers and trade</h3>
              <div className="form-grid">
                <div className="field span-2">
                  <label htmlFor="bc">Barcode</label>
                  <input className="ui-input" id="bc" maxLength={60} value={form.barcode ?? ''} onChange={e => setForm(f => ({ ...f, barcode: e.target.value || null }))} disabled={!canManage} />
                </div>
                <div className="field span-2">
                  <label htmlFor="sbc">Supplier barcode</label>
                  <input className="ui-input" id="sbc" maxLength={60} value={form.supplierBarcode ?? ''} onChange={e => setForm(f => ({ ...f, supplierBarcode: e.target.value || null }))} disabled={!canManage} />
                </div>
                <div className="field">
                  <label htmlFor="coo">Country of origin (ISO)</label>
                  <input className="ui-input" id="coo" maxLength={2} value={form.countryOfOrigin ?? ''} onChange={e => setForm(f => ({ ...f, countryOfOrigin: e.target.value || null }))} disabled={!canManage} />
                </div>
                <div className="field">
                  <label htmlFor="tax">Tax code</label>
                  <input className="ui-input" id="tax" maxLength={30} value={form.taxCode ?? ''} onChange={e => setForm(f => ({ ...f, taxCode: e.target.value || null }))} disabled={!canManage} />
                </div>
              </div>
            </section>

            {id && (
              <section className="surface-card">
                <h3 className="card-title">Planning</h3>
                <div className="form-grid">
                  <div className="field">
                    <label htmlFor="evd">EVD class</label>
                    <UiSelect
                      optionLabel="label"
                      optionValue="value"
                      inputId="evd"
                      options={EVD_OPTS}
                      value={planning.evdClass}
                      onChange={v => setPlanning(p => ({ ...p, evdClass: v }))}
                      showClear
                      disabled={!canManage}
                    />
                  </div>
                  <div className="field">
                    <label htmlFor="mvc">Movement code</label>
                    <input
                      className="ui-input"
                      id="mvc"
                      maxLength={20}
                      value={planning.movementCode ?? ''}
                      onChange={e => setPlanning(p => ({ ...p, movementCode: e.target.value || null }))}
                      disabled={!canManage}
                    />
                  </div>
                </div>
                {canManage && (
                  <div className="form-actions">
                    <UiButton label="Save planning" icon="save" onClick={savePlanning} />
                  </div>
                )}
              </section>
            )}

            {!id && (
              <section className="surface-card">
                <h3 className="card-title">Categories</h3>
                {catsSection}
              </section>
            )}
          </div>
        </UiTab>

        {id && (
          <UiTab value="orgs" label="Organisations">
            <div className="section-head pt-4">{canManage && <UiButton icon="plus" label="Assign to organisation" onClick={() => openOrg()} />}</div>
            <UiTableWrap maxHeight="none">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Organisation</th>
                    <th>Lot</th>
                    <th>Serial</th>
                    <th>Shelf life</th>
                    <th>Min / Max</th>
                    <th>Reorder</th>
                    <th>Active</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {orgRows.map((o, idx) => (
                    <tr key={o.id ?? idx}>
                      <td>
                        {o.orgCode} <span className="muted">{o.orgName}</span>
                        {o.isItemMaster && <UiTag severity="info" value="Master" />}
                      </td>
                      <td>{o.lotControlled ? 'Yes' : 'No'}</td>
                      <td>{o.serialControl}</td>
                      <td>{o.shelfLifeDays ?? ''}</td>
                      <td>
                        {o.minQty ?? ''} / {o.maxQty ?? ''}
                      </td>
                      <td>{o.reorderQty ?? ''}</td>
                      <td><UiTag severity={o.isActive ? 'success' : 'secondary'} value={o.isActive ? 'Yes' : 'No'} /></td>
                      <td className="actions">
                        {canManage && (
                          <>
                            <UiButton icon="pencil" text ariaLabel="Edit organisation controls" onClick={() => openOrg(o)} />
                            {o.isActive && <UiButton icon="ban" text severity="danger" ariaLabel="Deactivate in organisation" onClick={() => deactivateOrg(o)} />}
                          </>
                        )}
                      </td>
                    </tr>
                  ))}
                  {!orgRows.length && (
                    <tr>
                      <td colSpan={8}>
                        <EmptyState title="Not assigned to any organisation." />
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>
        )}

        {id && (
          <UiTab value="cats" label="Categories">
            <div className="id-cards">
              <section className="surface-card">
                <h3 className="card-title">Category assignments</h3>
                {catsSection}
              </section>
            </div>
            {canManage && (
              <div className="form-actions">
                <UiButton label="Save categories" icon="check" onClick={saveCategories} />
              </div>
            )}
          </UiTab>
        )}

        {id && (
          <UiTab value="subs" label="Sub-inventories">
            <div className="toolbar id-toolbar">
              <div className="field">
                <label htmlFor="siOrg">Organisation</label>
                <UiSelect optionLabel="label" optionValue="value" inputId="siOrg" options={assignedOrgs} value={siOrg} onChange={pickSiOrg} placeholder="Select organisation" />
              </div>
            </div>
            {siOrg && (
              <>
                <UiTableWrap maxHeight="none">
                  <table className="ui-table">
                    <thead>
                      <tr>
                        <th>Sub-inventory</th>
                        <th>Min</th>
                        <th>Max</th>
                        <th>Lot multiple</th>
                        <th>Min order</th>
                        <th>Max order</th>
                        <th className="actions"></th>
                      </tr>
                    </thead>
                    <tbody>
                      {links.map((l, idx) => (
                        <tr key={l.id ?? idx}>
                          <td>
                            {l.subInventoryCode} <span className="muted">{l.subInventoryName}</span>
                          </td>
                          <td>{l.minQty ?? ''}</td>
                          <td>{l.maxQty ?? ''}</td>
                          <td>{l.fixedLotMultiple ?? ''}</td>
                          <td>{l.minOrderQty ?? ''}</td>
                          <td>{l.maxOrderQty ?? ''}</td>
                          <td className="actions">{canManage && <UiButton icon="trash" text severity="danger" ariaLabel="Remove link" onClick={() => unlink(l)} />}</td>
                        </tr>
                      ))}
                      {!links.length && (
                        <tr>
                          <td colSpan={7}>
                            <EmptyState title="No sub-inventory links." />
                          </td>
                        </tr>
                      )}
                    </tbody>
                  </table>
                </UiTableWrap>
                {canManage && (
                  <div className="toolbar id-toolbar mt-4">
                    <UiSelect
                      optionLabel="label"
                      optionValue="value"
                      options={siOpts}
                      value={linkForm.subInventoryId}
                      onChange={v => setLinkForm(f => ({ ...f, subInventoryId: v }))}
                      placeholder="Sub-inventory"
                      ariaLabel="Sub-inventory to link"
                    />
                    <UiNumber value={linkForm.minQty} onChange={v => setLinkForm(f => ({ ...f, minQty: v }))} placeholder="Min" ariaLabel="Min quantity" />
                    <UiNumber value={linkForm.maxQty} onChange={v => setLinkForm(f => ({ ...f, maxQty: v }))} placeholder="Max" ariaLabel="Max quantity" />
                    <UiNumber value={linkForm.fixedLotMultiple} onChange={v => setLinkForm(f => ({ ...f, fixedLotMultiple: v }))} placeholder="Lot multiple" ariaLabel="Fixed lot multiple" />
                    <UiNumber value={linkForm.minOrderQty} onChange={v => setLinkForm(f => ({ ...f, minOrderQty: v }))} placeholder="Min order" ariaLabel="Min order quantity" />
                    <UiNumber value={linkForm.maxOrderQty} onChange={v => setLinkForm(f => ({ ...f, maxOrderQty: v }))} placeholder="Max order" ariaLabel="Max order quantity" />
                    <UiButton icon="plus" label="Link" onClick={link} />
                  </div>
                )}
              </>
            )}
          </UiTab>
        )}

        {id && form.isTemplate && (
          <UiTab value="vars" label="Variants">
            <div className="id-cards">
              <section className="surface-card">
                <h3 className="card-title">Attributes</h3>
                {attrs.map((a, idx) => (
                  <div key={idx} className="id-attr">
                    <input
                      className="ui-input"
                      value={a.name}
                      onChange={e => setAttrs(prev => prev.map((x, k) => (k === idx ? { ...x, name: e.target.value } : x)))}
                      placeholder="Attribute, e.g. SIZE"
                      aria-label={`Attribute name ${idx + 1}`}
                    />
                    <UiChips
                      value={a.values}
                      onChange={v => setAttrs(prev => prev.map((x, k) => (k === idx ? { ...x, values: v ?? [] } : x)))}
                      placeholder="Type a value and press Enter"
                      ariaLabel={`Values for attribute ${idx + 1}`}
                      style={{ width: '100%' }}
                    />
                    <UiButton icon="times" text severity="secondary" ariaLabel="Remove attribute" onClick={() => setAttrs(prev => prev.filter((_, k) => k !== idx))} />
                  </div>
                ))}
                <div className="flex gap-2 mt-3">
                  <UiButton icon="plus" label="Add attribute" severity="secondary" onClick={() => setAttrs(prev => [...prev, { name: '', values: [] }])} />
                  {canManage && <UiButton icon="cog" label={`Generate ${combos} variant(s)`} disabled={!combos} onClick={generate} />}
                </div>
              </section>
            </div>
            <UiTableWrap maxHeight="none">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Code</th>
                    <th>Description</th>
                    <th>Attributes</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {variants.map((v, idx) => (
                    <tr key={v.id ?? idx}>
                      <td>
                        <a
                          className="mono"
                          href={`/inv/items/${v.id}`}
                          onClick={e => {
                            e.preventDefault();
                            navigate(`/inv/items/${v.id}`);
                          }}
                        >
                          {v.code}
                        </a>
                      </td>
                      <td>{v.description}</td>
                      <td>{v.variantAttributes}</td>
                      <td><UiTag severity={statusSeverity(v.statusCode)} value={v.statusCode} /></td>
                    </tr>
                  ))}
                  {!variants.length && (
                    <tr>
                      <td colSpan={4}>
                        <EmptyState title="No variants generated yet." />
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>
        )}

        {id && (
          <UiTab value="files" label="Attachments">
            <Attachments entityType="ITEM" entityId={id} />
          </UiTab>
        )}
      </UiTabs>

      <UiDialog
        header={orgEdit ? 'Organisation controls' : 'Assign to organisation'}
        visible={orgDialog}
        onVisibleChange={setOrgDialog}
        width="min(44rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setOrgDialog(false)} />
            <UiButton label="Save" icon="check" onClick={saveOrg} />
          </>
        }
      >
        <div className="form-grid">
          {!orgEdit && (
            <div className="field">
              <label htmlFor="oorg">Organisation</label>
              <UiSelect
                optionLabel="label"
                optionValue="value"
                inputId="oorg"
                options={availableOrgs}
                value={orgForm.orgId}
                onChange={v => setOrgForm(f => ({ ...f, orgId: v }))}
                filter
              />
            </div>
          )}
          <div className="field">
            <label htmlFor="ost">Org status (blank = item status)</label>
            <UiSelect
              optionLabel="label"
              optionValue="value"
              inputId="ost"
              options={statuses}
              value={orgForm.statusCode}
              onChange={v => setOrgForm(f => ({ ...f, statusCode: v }))}
              showClear
            />
          </div>
          <div className="field">
            <label htmlFor="oser">Serial control</label>
            <UiSelect
              optionLabel="label"
              optionValue="value"
              inputId="oser"
              options={SERIALS}
              value={orgForm.serialControl}
              onChange={v => setOrgForm(f => ({ ...f, serialControl: v }))}
            />
          </div>
          <div className="field">
            <label htmlFor="osl">Shelf life (days)</label>
            <UiNumber inputId="osl" value={orgForm.shelfLifeDays} onChange={v => setOrgForm(f => ({ ...f, shelfLifeDays: v }))} min={1} />
          </div>
          <div className="field">
            <label htmlFor="omin">Min qty</label>
            <UiNumber inputId="omin" value={orgForm.minQty} onChange={v => setOrgForm(f => ({ ...f, minQty: v }))} maxFractionDigits={4} />
          </div>
          <div className="field">
            <label htmlFor="omax">Max qty</label>
            <UiNumber inputId="omax" value={orgForm.maxQty} onChange={v => setOrgForm(f => ({ ...f, maxQty: v }))} maxFractionDigits={4} />
          </div>
          <div className="field">
            <label htmlFor="oreo">Reorder qty</label>
            <UiNumber inputId="oreo" value={orgForm.reorderQty} onChange={v => setOrgForm(f => ({ ...f, reorderQty: v }))} maxFractionDigits={4} />
          </div>
          <div className="field">
            <label htmlFor="oeoq">EOQ</label>
            <UiNumber inputId="oeoq" value={orgForm.eoq} onChange={v => setOrgForm(f => ({ ...f, eoq: v }))} maxFractionDigits={4} />
          </div>
          <div className="field">
            <label htmlFor="oflm">Fixed lot multiple</label>
            <UiNumber inputId="oflm" value={orgForm.fixedLotMultiple} onChange={v => setOrgForm(f => ({ ...f, fixedLotMultiple: v }))} maxFractionDigits={4} />
          </div>
          <div className="field">
            <label htmlFor="omoq">Min order qty</label>
            <UiNumber inputId="omoq" value={orgForm.minOrderQty} onChange={v => setOrgForm(f => ({ ...f, minOrderQty: v }))} maxFractionDigits={4} />
          </div>
          <div className="field">
            <label htmlFor="oxoq">Max order qty</label>
            <UiNumber inputId="oxoq" value={orgForm.maxOrderQty} onChange={v => setOrgForm(f => ({ ...f, maxOrderQty: v }))} maxFractionDigits={4} />
          </div>
          <div className="field">
            <label htmlFor="odsi">Default sub-inventory</label>
            <UiSelect
              optionLabel="label"
              optionValue="value"
              inputId="odsi"
              options={dlgSubs}
              value={orgForm.defaultSubInventoryId}
              onChange={pickDefaultSub}
              showClear
            />
          </div>
          <div className="field">
            <label htmlFor="odl">Default locator</label>
            <UiSelect
              optionLabel="label"
              optionValue="value"
              inputId="odl"
              options={dlgLocs}
              value={orgForm.defaultLocatorId}
              onChange={v => setOrgForm(f => ({ ...f, defaultLocatorId: v }))}
              showClear
            />
          </div>
          <div className="field check">
            <UiCheckbox inputId="olot" binary checked={orgForm.lotControlled} onChange={v => setOrgForm(f => ({ ...f, lotControlled: v }))} />
            <label htmlFor="olot">Lot controlled</label>
          </div>
          {orgEdit && (
            <div className="field check">
              <UiCheckbox inputId="oact" binary checked={orgForm.isActive} onChange={v => setOrgForm(f => ({ ...f, isActive: v }))} />
              <label htmlFor="oact">Active in this organisation</label>
            </div>
          )}
        </div>
      </UiDialog>
    </>
  );
}
