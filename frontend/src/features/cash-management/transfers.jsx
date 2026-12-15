import { useCallback, useEffect, useMemo, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { today } from '@/features/inventory/transactions/txn-util';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTableWrap, fmtNumber, useToast } from '@/components/ui';
import { problemDetail, transferRateVisible } from './cm-util';

/** Bank-to-bank transfers for one legal entity; the rate field appears when an account is outside the ledger currency. */
export function BankTransfers() {
  const toast = useToast();
  const auth = useAuth();

  const [legalEntities, setLegalEntities] = useState([]);
  const [legalEntityId, setLegalEntityId] = useState(null);
  const [accounts, setAccounts] = useState([]);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [dialog, setDialog] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const [form, setForm] = useState(() => ({
    fromBankAccountId: null,
    toBankAccountId: null,
    date: today(),
    amount: null,
    rate: null,
    reference: '',
  }));

  const activeAccounts = useMemo(() => accounts.filter(a => a.isActive), [accounts]);
  const functional = useMemo(
    () => legalEntities.find(e => e.id === legalEntityId)?.functionalCurrency ?? '',
    [legalEntities, legalEntityId],
  );
  const fromCcy = useMemo(
    () => accounts.find(a => a.id === form.fromBankAccountId)?.currency ?? null,
    [accounts, form.fromBankAccountId],
  );
  const toCcy = useMemo(
    () => accounts.find(a => a.id === form.toBankAccountId)?.currency ?? null,
    [accounts, form.toBankAccountId],
  );
  /** Rate is required when either account is in a currency other than the ledger currency. */
  const rateVisible = useMemo(
    () => !!fromCcy && !!toCcy && !!functional && transferRateVisible(fromCcy, toCcy, functional),
    [fromCcy, toCcy, functional],
  );
  const functionalPreview = useMemo(
    () => (form.amount && form.rate ? Math.round(form.amount * form.rate * 100) / 100 : null),
    [form.amount, form.rate],
  );

  /** First reason the transfer cannot be posted yet. */
  const problem = useMemo(() => {
    if (!form.fromBankAccountId || !form.toBankAccountId) return 'Pick both bank accounts.';
    if (form.fromBankAccountId === form.toBankAccountId) return 'The two accounts must be different.';
    if (!form.amount || form.amount <= 0) return 'Enter an amount greater than zero.';
    if (rateVisible && (!form.rate || form.rate <= 0)) return 'Enter the exchange rate to the ledger currency.';
    return null;
  }, [form.fromBankAccountId, form.toBankAccountId, form.amount, form.rate, rateVisible]);

  const load = useCallback(
    async leId => {
      if (!leId) return;
      setLoading(true);
      try {
        setRows(await http.get('/api/cm/transfers', { params: { legalEntityId: leId } }));
      } catch (e) {
        toast.add({ severity: 'error', summary: 'Could not load transfers', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [toast],
  );

  useEffect(() => {
    let active = true;
    http
      .get('/api/org/legal-entities')
      .then(les => {
        if (!active) return;
        setLegalEntities(les);
        if (les.length) setLegalEntityId(les[0].id);
      })
      .catch(e => {
        if (active) toast.add({ severity: 'error', summary: 'Could not load legal entities', detail: errorText(e) });
      });
    return () => {
      active = false;
    };
  }, [toast]);

  useEffect(() => {
    if (!legalEntityId) {
      setAccounts([]);
      setRows([]);
      return undefined;
    }
    let active = true;
    http
      .get('/api/cm/bank-accounts', { params: { legalEntityId } })
      .then(res => {
        if (active) setAccounts(res);
      })
      .catch(e => {
        if (active) toast.add({ severity: 'error', summary: 'Could not load bank accounts', detail: errorText(e) });
      });
    load(legalEntityId);
    return () => {
      active = false;
    };
  }, [legalEntityId, load, toast]);

  const openNew = () => {
    setError('');
    setForm({
      fromBankAccountId: activeAccounts[0]?.id ?? null,
      toBankAccountId: activeAccounts[1]?.id ?? null,
      date: today(),
      amount: null,
      rate: null,
      reference: '',
    });
    setDialog(true);
  };

  const save = async e => {
    e?.preventDefault();
    if (problem || !form.date || form.reference.length > 120) return;
    const body = {
      fromBankAccountId: form.fromBankAccountId,
      toBankAccountId: form.toBankAccountId,
      date: form.date,
      amount: form.amount,
      rate: rateVisible ? form.rate : null,
      reference: form.reference.trim() || null,
    };
    setBusy(true);
    setError('');
    try {
      const t = await http.post('/api/cm/transfers', body);
      setDialog(false);
      toast.add({ severity: 'success', summary: 'Transfer posted', detail: t.number });
      await load(legalEntityId);
    } catch (err) {
      setError(problemDetail(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="p-cm-transfers">
      <style>{`
        .p-cm-transfers .muted { font-size: .85rem; }
      `}</style>
      <PageHeader title="Bank transfers" subtitle={`${rows.length} transfers`}>
        {auth.can('CM.RECONCILE') && (
          <UiButton icon="plus" label="New transfer" disabled={!legalEntityId} onClick={openNew} />
        )}
      </PageHeader>

      <div className="toolbar">
        <div className="field min-w-56">
          <label htmlFor="tr-le">Legal entity</label>
          <UiSelect
            inputId="tr-le"
            options={legalEntities}
            optionLabel="name"
            optionValue="id"
            value={legalEntityId}
            onChange={setLegalEntityId}
            ariaLabel="Legal entity"
          />
        </div>
      </div>

      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Date</th>
              <th>From</th>
              <th>To</th>
              <th className="num">Amount</th>
              <th className="num">Rate</th>
              <th className="num">Functional</th>
              <th>Reference</th>
              <th>Journal</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="No transfers" message="Transfers between this entity's bank accounts appear here." />
                </td>
              </tr>
            ) : (
              rows.map(t => (
                <tr key={t.id}>
                  <td>
                    <b>{t.number}</b>
                  </td>
                  <td>{t.date}</td>
                  <td>
                    {t.fromBankAccountName} <span className="muted">{t.fromCurrency}</span>
                  </td>
                  <td>
                    {t.toBankAccountName} <span className="muted">{t.toCurrency}</span>
                  </td>
                  <td className="num">{fmtNumber(t.amount, '1.2-2')}</td>
                  <td className="num">{t.rate === null ? '-' : fmtNumber(t.rate, '1.4-6')}</td>
                  <td className="num">{fmtNumber(t.functionalAmount, '1.2-2')}</td>
                  <td>{t.reference ?? ''}</td>
                  <td>{t.glJournalId ? `#${t.glJournalId}` : ''}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header="New bank transfer"
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(600px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Post transfer" icon="check" loading={busy} disabled={!!problem} onClick={save} />
          </>
        }
      >
        <form id="trForm" className="form-grid cols-1" onSubmit={save}>
          <div className="field">
            <label htmlFor="tr-from">
              From account<span className="req">*</span>
            </label>
            <UiSelect
              inputId="tr-from"
              value={form.fromBankAccountId}
              onChange={v => setForm(f => ({ ...f, fromBankAccountId: v }))}
              options={activeAccounts}
              optionLabel="name"
              optionValue="id"
              filter
              ariaLabel="From account"
            />
          </div>
          <div className="field">
            <label htmlFor="tr-to">
              To account<span className="req">*</span>
            </label>
            <UiSelect
              inputId="tr-to"
              value={form.toBankAccountId}
              onChange={v => setForm(f => ({ ...f, toBankAccountId: v }))}
              options={activeAccounts}
              optionLabel="name"
              optionValue="id"
              filter
              ariaLabel="To account"
            />
          </div>
          <div className="field">
            <label htmlFor="tr-date">
              Date<span className="req">*</span>
            </label>
            <input
              id="tr-date"
              className="ui-input"
              type="date"
              value={form.date}
              onChange={e => setForm(f => ({ ...f, date: e.target.value }))}
            />
          </div>
          <div className="field">
            <label htmlFor="tr-amt">
              Amount ({fromCcy ?? 'from account'})<span className="req">*</span>
            </label>
            <UiNumber
              inputId="tr-amt"
              value={form.amount}
              onChange={v => setForm(f => ({ ...f, amount: v }))}
              min={0}
              maxFractionDigits={4}
              ariaLabel="Amount"
            />
          </div>
          {rateVisible && (
            <div className="field">
              <label htmlFor="tr-rate">
                Rate (to {functional} per 1 {fromCcy})<span className="req">*</span>
              </label>
              <UiNumber
                inputId="tr-rate"
                value={form.rate}
                onChange={v => setForm(f => ({ ...f, rate: v }))}
                min={0}
                maxFractionDigits={8}
                ariaLabel="Exchange rate"
              />
            </div>
          )}
          <div className="field">
            <label htmlFor="tr-ref">Reference</label>
            <input
              id="tr-ref"
              className="ui-input"
              value={form.reference}
              onChange={e => setForm(f => ({ ...f, reference: e.target.value }))}
              maxLength={120}
            />
          </div>
        </form>
        {rateVisible && functionalPreview !== null && (
          <p className="muted mt-3">
            Functional amount: {fmtNumber(functionalPreview, '1.2-2')} {functional}
          </p>
        )}
        {problem && <UiMessage severity="warn">{problem}</UiMessage>}
        {error && <UiMessage severity="error">{error}</UiMessage>}
      </UiDialog>
    </div>
  );
}
