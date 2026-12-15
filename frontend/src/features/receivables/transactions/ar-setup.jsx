import { useEffect, useState } from 'react';
import { ApAccountPicker } from '@/features/payables/invoices/ap-account-picker';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiCheckbox, UiMessage, UiNumber, UiSelect, useToast } from '@/components/ui';

const ACCOUNTS = [
  { key: 'receivableAccountId', label: 'Receivables' },
  { key: 'revenueAccountId', label: 'Revenue' },
  { key: 'freightRevenueAccountId', label: 'Freight revenue' },
  { key: 'unappliedAccountId', label: 'Unapplied cash' },
  { key: 'writeOffAccountId', label: 'Write-off' },
  { key: 'exchangeGainAccountId', label: 'Exchange gain' },
  { key: 'exchangeLossAccountId', label: 'Exchange loss' },
];

/** AR setup per operating unit: default accounts, payment term and limits. */
export function ArSetupPage() {
  const toast = useToast();
  const [ous, setOus] = useState([]);
  const [terms, setTerms] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [s, setS] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    http.get('/api/org/operating-units').then(v => setOus(v)).catch(() => {});
    http.get('/api/po/payment-terms').then(v => setTerms(v)).catch(() => {});
  }, []);

  const pick = async ou => {
    setOuId(ou);
    setS(null);
    setError('');
    if (!ou) return;
    try {
      setS(await http.get('/api/ar/setup/' + ou));
    } catch (e) {
      setError(errorText(e));
    }
  };

  /** First other account already set on this setup: its company and cost centre seed the finder. */
  const sibling = key =>
    ACCOUNTS.map(a => a.key)
      .filter(k => k !== key)
      .map(k => s?.[k])
      .find(x => !!x) ?? null;

  const setAcc = (key, id) => setS(prev => (prev ? { ...prev, [key]: id ?? 0 } : prev));
  const patchSetup = (key, val) => setS(prev => (prev ? { ...prev, [key]: val } : prev));

  const save = async () => {
    if (!s) return;
    if (ACCOUNTS.some(a => !s[a.key])) {
      setError('Choose every account.');
      return;
    }
    setError('');
    setBusy(true);
    try {
      await http.put('/api/ar/setup/' + ouId, s);
      toast.add({ severity: 'success', summary: 'AR setup saved' });
      await pick(ouId);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="AR setup" subtitle="Default accounts and rules per operating unit" />
      {error && <UiMessage severity="error">{error}</UiMessage>}
      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="ars-ou">Operating unit</label>
            <UiSelect
              inputId="ars-ou"
              options={ous}
              optionLabel="code"
              optionValue="id"
              value={ouId}
              onChange={pick}
              placeholder="Select operating unit"
              ariaLabel="Operating unit"
            />
          </div>
        </div>
        {ouId && s && (
          <>
            {!s.exists && (
              <UiMessage severity="info">No setup yet for this operating unit. Fill the accounts and save.</UiMessage>
            )}
            <h3 className="card-title mt-5">Accounts</h3>
            <div className="form-grid cols-3">
              {ACCOUNTS.map(a => (
                <div key={a.key} className="field">
                  <label htmlFor={`ars-${a.key}`}>{a.label}</label>
                  <ApAccountPicker
                    inputId={`ars-${a.key}`}
                    ouId={ouId}
                    ariaLabel={a.label}
                    code={s.accountCodes?.[s[a.key]] ?? null}
                    value={s[a.key] || null}
                    onChange={val => setAcc(a.key, val)}
                    defaultId={sibling(a.key)}
                  />
                </div>
              ))}
            </div>
            <h3 className="card-title mt-5">Rules</h3>
            <div className="form-grid cols-3">
              <div className="field">
                <label htmlFor="ars-term">Default payment term</label>
                <UiSelect
                  inputId="ars-term"
                  options={terms}
                  optionLabel="name"
                  optionValue="id"
                  value={s.defaultPaymentTermId}
                  onChange={val => patchSetup('defaultPaymentTermId', val)}
                  showClear
                  placeholder="None"
                  ariaLabel="Default payment term"
                />
              </div>
              <div className="field">
                <label htmlFor="ars-wo">Write-off approval limit (functional)</label>
                <UiNumber
                  inputId="ars-wo"
                  value={s.writeOffApprovalLimit}
                  onChange={val => patchSetup('writeOffApprovalLimit', val)}
                  min={0}
                  maxFractionDigits={2}
                  ariaLabel="Write-off approval limit"
                />
              </div>
              <div className="field">
                <label htmlFor="ars-sb">Small balance limit (functional)</label>
                <UiNumber
                  inputId="ars-sb"
                  value={s.smallBalanceLimit}
                  onChange={val => patchSetup('smallBalanceLimit', val)}
                  min={0}
                  maxFractionDigits={2}
                  ariaLabel="Small balance limit"
                />
              </div>
              <div className="field check">
                <UiCheckbox
                  inputId="ars-cc"
                  binary
                  checked={!!s.creditCheckEnabled}
                  onChange={val => patchSetup('creditCheckEnabled', val)}
                />
                <label htmlFor="ars-cc">Credit check enabled</label>
              </div>
            </div>
            <div className="form-actions">
              <UiButton label="Save" icon="save" loading={busy} onClick={save} />
            </div>
          </>
        )}
      </div>
    </>
  );
}
