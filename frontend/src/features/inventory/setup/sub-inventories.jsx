import { useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { GlAccount } from '@/components/erp/gl-account';
import { PageHeader, UiButton, UiCheckbox, UiDialog, UiSelect, UiTableWrap, UiTag, label as fmtLabel, useToast } from '@/components/ui';
import { LOCATOR_CONTROLS, SUB_INVENTORY_TYPES } from './inv-setup.configs';

const NEW_SUB = {
  code: '',
  name: '',
  type: 'Storage',
  isTemporary: false,
  quantityTracked: true,
  assetInventory: true,
  locatorControl: 'None',
  inventoryAccountId: null,
  isActive: true,
};
const NEW_LOC = { code: '', description: '', isActive: true };

/** Pick an inventory org, manage its sub-inventories, then the locators of the selected sub-inventory. */
export function SubInventories() {
  const toast = useToast();
  const auth = useAuth();
  const canManage = auth.can('INV.SETUP');

  const [orgs, setOrgs] = useState([]);
  const [subs, setSubs] = useState([]);
  const [locators, setLocators] = useState([]);
  const [subId, setSubId] = useState(null);
  const [orgId, setOrgId] = useState(null);
  const [orgAccount, setOrgAccount] = useState(null);

  const [subDialog, setSubDialog] = useState(false);
  const [subEditing, setSubEditing] = useState(null);
  const [subModel, setSubModel] = useState({ ...NEW_SUB });
  const [locDialog, setLocDialog] = useState(false);
  const [locEditing, setLocEditing] = useState(null);
  const [locModel, setLocModel] = useState({ ...NEW_LOC });
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState('');

  const selectedSub = subs.find(s => s.id === subId) ?? null;

  useEffect(() => {
    http.get('/api/inv/orgs').then(setOrgs).catch(e => toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) }));
  }, [toast]);

  const loadSubs = async oid => {
    if (!oid) return;
    try {
      setSubs(await http.get(`/api/inv/orgs/${oid}/sub-inventories`));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
    }
  };

  const loadLocators = async sid => {
    if (!sid) return;
    try {
      setLocators(await http.get(`/api/inv/sub-inventories/${sid}/locators`));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
    }
  };

  const selectOrg = async oid => {
    setOrgId(oid);
    setSubs([]);
    setLocators([]);
    setSubId(null);
    setOrgAccount(null);
    const acct = orgs.find(o => o.id === oid)?.inventoryAccountId;
    if (acct) {
      http
        .get('/api/gl/combinations', { params: { ids: acct } })
        .then(r => setOrgAccount(r[0] ?? null))
        .catch(() => {});
    }
    if (oid) await loadSubs(oid);
  };

  const selectSub = async s => {
    setSubId(s.id);
    await loadLocators(s.id);
  };

  const openSub = row => {
    setFormError('');
    setSubEditing(row ?? null);
    setSubModel({ ...NEW_SUB, ...row });
    setSubDialog(true);
  };

  const openLoc = row => {
    setFormError('');
    setLocEditing(row ?? null);
    setLocModel({ ...NEW_LOC, ...row });
    setLocDialog(true);
  };

  const runSave = async (reqPromise, closeFn, reloadFn) => {
    setSaving(true);
    setFormError('');
    try {
      await reqPromise;
      closeFn();
      toast.add({ severity: 'success', summary: 'Saved' });
      await reloadFn();
    } catch (e) {
      setFormError(errorText(e));
    } finally {
      setSaving(false);
    }
  };

  const saveSub = async e => {
    e?.preventDefault?.();
    const row = subEditing;
    const base = `/api/inv/orgs/${orgId}/sub-inventories`;
    await runSave(
      row ? http.put(`${base}/${row.id}`, subModel) : http.post(base, subModel),
      () => setSubDialog(false),
      async () => {
        await loadSubs(orgId);
        if (row && row.id === subId) await loadLocators(subId);
      },
    );
  };

  const saveLoc = async e => {
    e?.preventDefault?.();
    const row = locEditing;
    const base = `/api/inv/sub-inventories/${subId}/locators`;
    await runSave(
      row ? http.put(`${base}/${row.id}`, locModel) : http.post(base, locModel),
      () => setLocDialog(false),
      () => loadLocators(subId),
    );
  };

  return (
    <>
      <style>{'.si-selected td { font-weight: 600; }'}</style>
      <PageHeader title="Sub-inventories and Locators" />

      <section className="toolbar" aria-label="Inventory organisation">
        <div className="field">
          <label htmlFor="si-org">Inventory organisation</label>
          <UiSelect
            inputId="si-org"
            options={orgs}
            optionLabel="name"
            optionValue="id"
            value={orgId}
            onChange={selectOrg}
            filter
            placeholder="Select inventory organisation"
            ariaLabel="Inventory organisation"
          />
        </div>
      </section>

      {orgId && (
        <section aria-labelledby="subs-heading">
          <div className="section-head">
            <h3 id="subs-heading" className="card-title m-0">Sub-inventories</h3>
            {canManage && <UiButton label="New" icon="plus" onClick={() => openSub()} />}
          </div>
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Code</th>
                  <th>Name</th>
                  <th>Type</th>
                  <th>Locator control</th>
                  <th>Temporary</th>
                  <th>Active</th>
                  <th className="actions"></th>
                </tr>
              </thead>
              <tbody>
                {subs.map(s => (
                  <tr key={s.id} className={s.id === subId ? 'si-selected' : undefined}>
                    <td>{s.code}</td>
                    <td>{s.name}</td>
                    <td>{fmtLabel(s.type)}</td>
                    <td>{s.locatorControl}</td>
                    <td>{s.isTemporary ? 'Yes' : 'No'}</td>
                    <td><UiTag value={s.isActive ? 'Yes' : 'No'} severity={s.isActive ? 'success' : 'secondary'} /></td>
                    <td className="actions">
                      <UiButton icon="list" text severity="secondary" ariaLabel={`Show locators of ${s.code}`} onClick={() => selectSub(s)} />
                      {canManage && <UiButton icon="pencil" text severity="secondary" ariaLabel={`Edit ${s.code}`} onClick={() => openSub(s)} />}
                    </td>
                  </tr>
                ))}
                {!subs.length && (
                  <tr>
                    <td colSpan={7}>No sub-inventories yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </section>
      )}

      {selectedSub && (
        <section aria-labelledby="locators-heading">
          <div className="section-head">
            <h3 id="locators-heading" className="card-title m-0">Locators of {selectedSub.code}</h3>
            {canManage && selectedSub.locatorControl !== 'None' && <UiButton label="New" icon="plus" onClick={() => openLoc()} />}
          </div>
          {selectedSub.locatorControl === 'None' ? (
            <p className="text-muted">Locator control is None for this sub-inventory, so it holds no locators.</p>
          ) : (
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Code</th>
                    <th>Description</th>
                    <th>Active</th>
                    {canManage && <th className="actions"></th>}
                  </tr>
                </thead>
                <tbody>
                  {locators.map(l => (
                    <tr key={l.id}>
                      <td>{l.code}</td>
                      <td>{l.description}</td>
                      <td><UiTag value={l.isActive ? 'Yes' : 'No'} severity={l.isActive ? 'success' : 'secondary'} /></td>
                      {canManage && (
                        <td className="actions">
                          <UiButton icon="pencil" text severity="secondary" ariaLabel={`Edit locator ${l.code}`} onClick={() => openLoc(l)} />
                        </td>
                      )}
                    </tr>
                  ))}
                  {!locators.length && (
                    <tr>
                      <td colSpan={canManage ? 4 : 3}>No locators yet.</td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          )}
        </section>
      )}

      <UiDialog
        header={`${subEditing ? 'Edit' : 'New'} sub-inventory`}
        visible={subDialog}
        onVisibleChange={setSubDialog}
        width="min(560px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setSubDialog(false)} />
            <UiButton label="Save" loading={saving} onClick={saveSub} />
          </>
        }
      >
        <form className="form-grid cols-1" onSubmit={saveSub} aria-label="Sub-inventory">
          <div className="field">
            <label htmlFor="s-code">Code<span className="req">*</span></label>
            <input
              id="s-code"
              className="ui-input"
              value={subModel.code}
              onChange={e => setSubModel(m => ({ ...m, code: e.target.value }))}
              readOnly={!!subEditing}
              required
            />
          </div>
          <div className="field">
            <label htmlFor="s-name">Name<span className="req">*</span></label>
            <input id="s-name" className="ui-input" value={subModel.name} onChange={e => setSubModel(m => ({ ...m, name: e.target.value }))} required />
          </div>
          <div className="field">
            <label htmlFor="s-type">Type</label>
            <UiSelect
              inputId="s-type"
              value={subModel.type}
              onChange={v => setSubModel(m => ({ ...m, type: v }))}
              options={SUB_INVENTORY_TYPES}
              optionLabel="label"
              optionValue="value"
            />
          </div>
          <div className="field">
            <label htmlFor="s-lc">Locator control</label>
            <UiSelect
              inputId="s-lc"
              value={subModel.locatorControl}
              onChange={v => setSubModel(m => ({ ...m, locatorControl: v }))}
              options={LOCATOR_CONTROLS}
              optionLabel="label"
              optionValue="value"
            />
          </div>
          <div className="field">
            <label htmlFor="s-acc">Inventory account (blank = organisation default)</label>
            <GlAccount
              inputId="s-acc"
              value={subModel.inventoryAccountId}
              onChange={v => setSubModel(m => ({ ...m, inventoryAccountId: v }))}
              ariaLabel="Inventory account"
              coaId={orgAccount?.coaId ?? null}
              defaultCode={orgAccount?.code ?? ''}
            />
            <small className="muted">
              {orgAccount
                ? `Organisation default: ${orgAccount.code}. The account search starts from it, so only the segments that differ need changing.`
                : 'The organisation has no default inventory account.'}
            </small>
          </div>
          <div className="field check">
            <UiCheckbox inputId="s-temp" binary checked={subModel.isTemporary} onChange={v => setSubModel(m => ({ ...m, isTemporary: v }))} />
            <label htmlFor="s-temp">Temporary</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="s-qty" binary checked={subModel.quantityTracked} onChange={v => setSubModel(m => ({ ...m, quantityTracked: v }))} />
            <label htmlFor="s-qty">Quantity tracked</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="s-asset" binary checked={subModel.assetInventory} onChange={v => setSubModel(m => ({ ...m, assetInventory: v }))} />
            <label htmlFor="s-asset">Asset inventory</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="s-active" binary checked={subModel.isActive} onChange={v => setSubModel(m => ({ ...m, isActive: v }))} />
            <label htmlFor="s-active">Active</label>
          </div>
        </form>
        {formError && <small className="err" role="alert">{formError}</small>}
      </UiDialog>

      <UiDialog
        header={`${locEditing ? 'Edit' : 'New'} locator`}
        visible={locDialog}
        onVisibleChange={setLocDialog}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setLocDialog(false)} />
            <UiButton label="Save" loading={saving} onClick={saveLoc} />
          </>
        }
      >
        <form className="form-grid cols-1" onSubmit={saveLoc} aria-label="Locator">
          <div className="field">
            <label htmlFor="l-code">Code<span className="req">*</span></label>
            <input
              id="l-code"
              className="ui-input"
              value={locModel.code}
              onChange={e => setLocModel(m => ({ ...m, code: e.target.value }))}
              readOnly={!!locEditing}
              required
            />
          </div>
          <div className="field">
            <label htmlFor="l-desc">Description</label>
            <input
              id="l-desc"
              className="ui-input"
              value={locModel.description ?? ''}
              onChange={e => setLocModel(m => ({ ...m, description: e.target.value }))}
            />
          </div>
          <div className="field check">
            <UiCheckbox inputId="l-active" binary checked={locModel.isActive} onChange={v => setLocModel(m => ({ ...m, isActive: v }))} />
            <label htmlFor="l-active">Active</label>
          </div>
        </form>
        {formError && <small className="err" role="alert">{formError}</small>}
      </UiDialog>
    </>
  );
}
