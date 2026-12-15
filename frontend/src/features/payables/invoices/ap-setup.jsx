import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiMessage, UiNumber, UiSelect, useToast } from '@/components/ui';
import { ApAccountPicker } from './ap-account-picker';

const ACCOUNTS = [
  { key: 'liabilityAccountId', label: 'AP liability' },
  { key: 'prepaymentAccountId', label: 'Prepayments' },
  { key: 'priceVarianceAccountId', label: 'Price variance' },
  { key: 'discountTakenAccountId', label: 'Discount taken' },
  { key: 'exchangeGainAccountId', label: 'Exchange gain' },
  { key: 'exchangeLossAccountId', label: 'Exchange loss' },
];

/** AP setup per operating unit: default accounts and matching / approval tolerances. */
export function ApSetupPage() {
  const toast = useToast();
  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [s, setS] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    http
      .get('/api/org/operating-units')
      .then(v => setOus(v))
      .catch(() => undefined);
  }, []);

  const pick = async ou => {
    setOuId(ou);
    setS(null);
    setError('');
    if (!ou) return;
    try {
      setS(await http.get('/api/ap/setups/' + ou));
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
  const setField = (key, val) => setS(prev => (prev ? { ...prev, [key]: val } : prev));

  const save = async () => {
    if (!s) return;
    if (ACCOUNTS.some(a => !s[a.key])) {
      setError('Choose every account.');
      return;
    }
    setError('');
    setBusy(true);
    try {
      await http.put('/api/ap/setups/' + ouId, s);
      toast.add({ severity: 'success', summary: 'AP setup saved' });
      await pick(ouId);
    } catch (e) {
      setError(errorText(e));
    }
    setBusy(false);
  };

  return (
    <>
      <PageHeader title="AP setup" subtitle="Default accounts and tolerances per operating unit" />
      {error && <UiMessage severity="error">{error}</UiMessage>}
      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="aps-ou">Operating unit</label>
            <UiSelect
              inputId="aps-ou"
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
            {!s.exists && <UiMessage severity="info">No setup yet for this operating unit. Fill the accounts and save.</UiMessage>}
            <h3 className="card-title mt-5">Accounts</h3>
            <div className="form-grid cols-3">
              {ACCOUNTS.map(a => (
                <div key={a.key} className="field">
                  <label htmlFor={`aps-${a.key}`}>{a.label}</label>
                  <ApAccountPicker
                    inputId={`aps-${a.key}`}
                    ouId={ouId}
                    ariaLabel={a.label}
                    code={s.accountCodes?.[s[a.key]] ?? null}
                    value={s[a.key] || null}
                    onChange={v => setAcc(a.key, v)}
                    defaultId={sibling(a.key)}
                  />
                </div>
              ))}
            </div>
            <h3 className="card-title mt-5">Matching tolerances and approval</h3>
            <div className="form-grid cols-3">
              <div className="field">
                <label htmlFor="aps-qty">Quantity tolerance %</label>
                <UiNumber
                  inputId="aps-qty"
                  value={s.qtyTolerancePercent}
                  onChange={v => setField('qtyTolerancePercent', v)}
                  min={0}
                  max={100}
                  maxFractionDigits={2}
                  ariaLabel="Quantity tolerance percent"
                />
              </div>
              <div className="field">
                <label htmlFor="aps-price">Price tolerance %</label>
                <UiNumber
                  inputId="aps-price"
                  value={s.priceTolerancePercent}
                  onChange={v => setField('priceTolerancePercent', v)}
                  min={0}
                  max={100}
                  maxFractionDigits={2}
                  ariaLabel="Price tolerance percent"
                />
              </div>
              <div className="field">
                <label htmlFor="aps-abs">Amount tolerance (functional)</label>
                <UiNumber
                  inputId="aps-abs"
                  value={s.amountToleranceAbs}
                  onChange={v => setField('amountToleranceAbs', v)}
                  min={0}
                  maxFractionDigits={2}
                  ariaLabel="Amount tolerance"
                />
              </div>
              <div className="field">
                <label htmlFor="aps-thr">Approval threshold (functional, 0 = always)</label>
                <UiNumber
                  inputId="aps-thr"
                  value={s.invoiceApprovalThreshold}
                  onChange={v => setField('invoiceApprovalThreshold', v)}
                  min={0}
                  maxFractionDigits={2}
                  ariaLabel="Invoice approval threshold"
                />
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
