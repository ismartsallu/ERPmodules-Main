import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiCheckbox, UiNumber, UiSelect, useToast } from '@/components/ui';
import { loadAccounts } from './payroll-common';

const ACCOUNT_FIELDS = [
  { key: 'payrollPayableAccountId', label: 'Payroll payable (net pay)' },
  { key: 'defaultExpenseAccountId', label: 'Default salary expense' },
  { key: 'gosiPayableAccountId', label: 'GOSI payable' },
  { key: 'gosiExpenseAccountId', label: 'GOSI expense (employer share)' },
  { key: 'eosbExpenseAccountId', label: 'EOSB expense' },
  { key: 'eosbProvisionAccountId', label: 'EOSB provision' },
];

/** HR & payroll setup of one legal entity: GL accounts, hours and overtime, month basis, GOSI rates, WPS identifiers. */
export function PayrollSetupPage() {
  const toast = useToast();
  const auth = useAuth();

  const [entities, setEntities] = useState([]);
  const [leId, setLeId] = useState(null);
  const [accounts, setAccounts] = useState([]);
  const [banks, setBanks] = useState([]);
  const [saving, setSaving] = useState(false);
  const [m, setM] = useState(null);
  const [ready, setReady] = useState(false);

  const pick = useCallback(async (id) => {
    setLeId(id);
    setReady(false);
    setM(null);
    if (!id) return;
    try {
      const [setup, accts, bankRows] = await Promise.all([
        http.get('/api/payroll/setup', { params: { legalEntityId: id } }),
        loadAccounts(id),
        http.get('/api/cm/bank-accounts', { params: { legalEntityId: id } }).catch(() => []),
      ]);
      setAccounts(accts);
      setBanks(bankRows.map((b) => ({ label: b.name, value: b.id })));
      const clean = { ...setup };
      for (const a of ACCOUNT_FIELDS) if (!clean[a.key]) clean[a.key] = null;
      setM(clean);
      setReady(true);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load setup', detail: errorText(e) });
    }
  }, [toast]);

  useEffect(() => {
    http.get('/api/org/legal-entities')
      .then((l) => {
        setEntities(l);
        if (l.length === 1) pick(l[0].id);
      })
      .catch((e) => toast.add({ severity: 'error', summary: 'Could not load legal entities', detail: errorText(e) }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const save = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      await http.put(`/api/payroll/setup?legalEntityId=${leId}`, m);
      toast.add({ severity: 'success', summary: 'Payroll setup saved' });
    } catch (err) {
      toast.add({ severity: 'error', summary: 'Save failed', detail: errorText(err) });
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <PageHeader title="Payroll setup" subtitle="Accounts, overtime, GOSI and WPS settings per legal entity" />
      <section className="toolbar" aria-label="Legal entity">
        <div className="field">
          <label htmlFor="ps-le">Legal entity</label>
          <UiSelect inputId="ps-le" options={entities} optionLabel="name" optionValue="id" value={leId} onChange={pick} ariaLabel="Legal entity" />
        </div>
      </section>
      {leId && ready && m && (
        <form className="surface-card" onSubmit={save}>
          <div className="form-grid">
            <div className="form-section">GL accounts</div>
            {ACCOUNT_FIELDS.map((a) => (
              <div key={a.key} className="field">
                <label htmlFor={`ps-${a.key}`}>{a.label}<span className="req">*</span></label>
                <UiSelect
                  inputId={`ps-${a.key}`}
                  options={accounts}
                  optionLabel="label"
                  optionValue="value"
                  filter
                  value={m[a.key] ?? null}
                  onChange={(v) => setM((x) => ({ ...x, [a.key]: v }))}
                  ariaLabel={a.label}
                  placeholder="Select account"
                />
              </div>
            ))}
            <div className="field">
              <label htmlFor="ps-bank">Payroll bank account</label>
              <UiSelect
                inputId="ps-bank"
                options={banks}
                optionLabel="label"
                optionValue="value"
                value={m.payrollBankAccountId ?? null}
                onChange={(v) => setM((x) => ({ ...x, payrollBankAccountId: v }))}
                showClear
                ariaLabel="Payroll bank account"
                placeholder="None"
              />
              <small className="hint">Salaries are paid from this account's cash account.</small>
            </div>

            <div className="form-section">Hours and overtime</div>
            <div className="field">
              <label htmlFor="ps-hours">Standard hours per day</label>
              <UiNumber inputId="ps-hours" value={m.standardHoursPerDay ?? null} onChange={(v) => setM((x) => ({ ...x, standardHoursPerDay: v }))} min={1} max={24} useGrouping={false} />
            </div>
            <div className="field">
              <label htmlFor="ps-basis">Month days basis</label>
              <UiNumber inputId="ps-basis" value={m.monthDaysBasis ?? null} onChange={(v) => setM((x) => ({ ...x, monthDaysBasis: v }))} min={28} max={31} useGrouping={false} />
              <small className="hint">Daily rate = monthly amount / basis (proration, absence, leave salary).</small>
            </div>
            <div className="field check">
              <UiCheckbox inputId="ps-otb" checked={!!m.overtimeOnBasicOnly} onChange={(v) => setM((x) => ({ ...x, overtimeOnBasicOnly: v }))} binary />
              <label htmlFor="ps-otb">Overtime on basic wage only (art. 107)</label>
            </div>
            <div className="field">
              <label htmlFor="ps-owd">Workday overtime multiplier</label>
              <UiNumber inputId="ps-owd" value={m.workdayOvertimeMultiplier ?? null} onChange={(v) => setM((x) => ({ ...x, workdayOvertimeMultiplier: v }))} min={0} maxFractionDigits={2} />
            </div>
            <div className="field">
              <label htmlFor="ps-owe">Weekend overtime multiplier</label>
              <UiNumber inputId="ps-owe" value={m.weekendOvertimeMultiplier ?? null} onChange={(v) => setM((x) => ({ ...x, weekendOvertimeMultiplier: v }))} min={0} maxFractionDigits={2} />
            </div>
            <div className="field">
              <label htmlFor="ps-oho">Holiday overtime multiplier</label>
              <UiNumber inputId="ps-oho" value={m.holidayOvertimeMultiplier ?? null} onChange={(v) => setM((x) => ({ ...x, holidayOvertimeMultiplier: v }))} min={0} maxFractionDigits={2} />
            </div>

            <div className="form-section">GOSI</div>
            <div className="field">
              <label htmlFor="ps-g1">Saudi employee %</label>
              <UiNumber inputId="ps-g1" value={m.gosiSaudiEmployeePercent ?? null} onChange={(v) => setM((x) => ({ ...x, gosiSaudiEmployeePercent: v }))} min={0} max={100} maxFractionDigits={4} />
            </div>
            <div className="field">
              <label htmlFor="ps-g2">Saudi employer %</label>
              <UiNumber inputId="ps-g2" value={m.gosiSaudiEmployerPercent ?? null} onChange={(v) => setM((x) => ({ ...x, gosiSaudiEmployerPercent: v }))} min={0} max={100} maxFractionDigits={4} />
            </div>
            <div className="field">
              <label htmlFor="ps-g3">Non-Saudi employee %</label>
              <UiNumber inputId="ps-g3" value={m.gosiNonSaudiEmployeePercent ?? null} onChange={(v) => setM((x) => ({ ...x, gosiNonSaudiEmployeePercent: v }))} min={0} max={100} maxFractionDigits={4} />
            </div>
            <div className="field">
              <label htmlFor="ps-g4">Non-Saudi employer %</label>
              <UiNumber inputId="ps-g4" value={m.gosiNonSaudiEmployerPercent ?? null} onChange={(v) => setM((x) => ({ ...x, gosiNonSaudiEmployerPercent: v }))} min={0} max={100} maxFractionDigits={4} />
            </div>
            <div className="field">
              <label htmlFor="ps-gmin">Minimum contribution base</label>
              <UiNumber inputId="ps-gmin" value={m.gosiMinBase ?? null} onChange={(v) => setM((x) => ({ ...x, gosiMinBase: v }))} min={0} />
            </div>
            <div className="field">
              <label htmlFor="ps-gmax">Maximum contribution base</label>
              <UiNumber inputId="ps-gmax" value={m.gosiMaxBase ?? null} onChange={(v) => setM((x) => ({ ...x, gosiMaxBase: v }))} min={0} />
            </div>

            <div className="form-section">WPS salary file</div>
            <div className="field">
              <label htmlFor="ps-mol">Establishment id (Ministry of HR)</label>
              <input id="ps-mol" className="ui-input" value={m.molEstablishmentId ?? ''} onChange={(e) => setM((x) => ({ ...x, molEstablishmentId: e.target.value }))} maxLength={30} />
            </div>
            <div className="field">
              <label htmlFor="ps-ebc">Employer bank code</label>
              <input id="ps-ebc" className="ui-input" value={m.employerBankCode ?? ''} onChange={(e) => setM((x) => ({ ...x, employerBankCode: e.target.value }))} maxLength={10} />
            </div>
          </div>
          {auth.can('PAY.SETUP') && (
            <div className="form-actions">
              <UiButton label="Save setup" type="submit" loading={saving} />
            </div>
          )}
        </form>
      )}
    </>
  );
}
