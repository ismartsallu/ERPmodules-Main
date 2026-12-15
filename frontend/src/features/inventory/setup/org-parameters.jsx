import { useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiSelect, useToast } from '@/components/ui';
import { LOT_UNIQUENESS } from './inv-setup.configs';

const EMPTY = { defaultPickingRuleId: null, lotNumberPrefix: null, serialNumberPrefix: null, lotUniqueness: 'None', inventoryCalendarId: null };

/** Inventory organisation parameters (1:1 with the org): picking rule, lot / serial prefixes, calendar. */
export function OrgParameters() {
  const toast = useToast();
  const auth = useAuth();
  const canManage = auth.can('INV.SETUP');

  const [orgs, setOrgs] = useState([]);
  const [rules, setRules] = useState([]);
  const [calendars, setCalendars] = useState([]);
  const [saving, setSaving] = useState(false);
  const [orgId, setOrgId] = useState(null);
  const [model, setModel] = useState({ ...EMPTY });

  useEffect(() => {
    http.get('/api/inv/orgs').then(setOrgs).catch(() => setOrgs([]));
    http.get('/api/inv/picking-rules').then(setRules).catch(() => setRules([]));
    http.get('/api/org/calendars').then(setCalendars).catch(() => setCalendars([]));
  }, []);

  const load = async id => {
    if (!id) return;
    try {
      const p = await http.get(`/api/inv/orgs/${id}/parameters`);
      setModel({ ...EMPTY, ...p });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
    }
  };

  const save = async e => {
    e?.preventDefault?.();
    if (!orgId || !canManage) return;
    setSaving(true);
    try {
      await http.put(`/api/inv/orgs/${orgId}/parameters`, model);
      toast.add({ severity: 'success', summary: 'Parameters saved' });
      await load(orgId);
    } catch (err) {
      toast.add({ severity: 'error', summary: 'Not saved', detail: errorText(err) });
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <PageHeader title="Inventory Organisation Parameters" />

      <section className="toolbar" aria-label="Organisation">
        <div className="field">
          <label htmlFor="op-org">Inventory organisation</label>
          <UiSelect
            inputId="op-org"
            options={orgs}
            optionLabel="name"
            optionValue="id"
            value={orgId}
            onChange={v => {
              setOrgId(v);
              load(v);
            }}
            filter
            placeholder="Select inventory organisation"
            ariaLabel="Inventory organisation"
          />
        </div>
      </section>

      {orgId && (
        <form className="surface-card" onSubmit={save} aria-label="Organisation parameters">
          <div className="form-grid">
            <div className="field">
              <label htmlFor="pr">Default picking rule</label>
              <UiSelect
                inputId="pr"
                value={model.defaultPickingRuleId}
                onChange={v => setModel(m => ({ ...m, defaultPickingRuleId: v }))}
                options={rules}
                optionLabel="name"
                optionValue="id"
                showClear
                disabled={!canManage}
                placeholder="None"
              />
            </div>

            <div className="field">
              <label htmlFor="cal">Inventory calendar</label>
              <UiSelect
                inputId="cal"
                value={model.inventoryCalendarId}
                onChange={v => setModel(m => ({ ...m, inventoryCalendarId: v }))}
                options={calendars}
                optionLabel="name"
                optionValue="id"
                showClear
                disabled={!canManage}
                placeholder="None"
              />
            </div>

            <div className="field">
              <label htmlFor="lot">Lot number prefix</label>
              <input
                id="lot"
                className="ui-input"
                value={model.lotNumberPrefix ?? ''}
                onChange={e => setModel(m => ({ ...m, lotNumberPrefix: e.target.value || null }))}
                disabled={!canManage}
              />
            </div>

            <div className="field">
              <label htmlFor="ser">Serial number prefix</label>
              <input
                id="ser"
                className="ui-input"
                value={model.serialNumberPrefix ?? ''}
                onChange={e => setModel(m => ({ ...m, serialNumberPrefix: e.target.value || null }))}
                disabled={!canManage}
              />
            </div>

            <div className="field">
              <label htmlFor="lu">Lot uniqueness</label>
              <UiSelect
                inputId="lu"
                value={model.lotUniqueness}
                onChange={v => setModel(m => ({ ...m, lotUniqueness: v }))}
                options={LOT_UNIQUENESS}
                optionLabel="label"
                optionValue="value"
                disabled={!canManage}
              />
            </div>
          </div>
          {canManage && (
            <div className="form-actions">
              <UiButton label="Save parameters" loading={saving} onClick={save} />
            </div>
          )}
        </form>
      )}
    </>
  );
}
