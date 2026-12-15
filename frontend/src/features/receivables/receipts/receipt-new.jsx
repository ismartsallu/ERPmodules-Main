import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiAutocomplete, UiButton, UiMessage, UiNumber, UiSelect, useToast } from '@/components/ui';
import { RECEIPT_METHODS, loadOus, loadReceiptBanks, searchCustomers, today } from './ar-util';

/** New receipt: customer optional (unidentified receipts are applied later). Currency follows the bank account. */
export function ReceiptNew() {
  const toast = useToast();
  const navigate = useNavigate();

  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [customer, setCustomer] = useState(null);
  const [found, setFound] = useState([]);
  const [banks, setBanks] = useState([]);
  const [bankId, setBankId] = useState(null);
  const [method, setMethod] = useState('BankTransfer');
  const [date, setDate] = useState(today);
  const [amount, setAmount] = useState(null);
  const [reference, setReference] = useState('');
  const [comments, setComments] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const setOu = useCallback(async id => {
    setOuId(id);
    setBanks([]);
    setBankId(null);
    if (!id) return;
    try {
      const b = await loadReceiptBanks(id);
      setBanks(b);
      setBankId(b[0]?.id ?? null);
    } catch {
      /* no access */
    }
  }, []);

  useEffect(() => {
    loadOus()
      .then(v => {
        setOus(v);
        if (v[0]) setOu(v[0].id);
      })
      .catch(() => {});
  }, [setOu]);

  const search = async q => {
    try {
      setFound(await searchCustomers(q));
    } catch {
      setFound([]);
    }
  };

  const setCustomerVal = v => setCustomer(v && typeof v === 'object' ? v : null);

  const save = async () => {
    setBusy(true);
    setError('');
    try {
      const r = await http.post('/api/ar/receipts', {
        operatingUnitId: ouId,
        customerId: customer?.id ?? null,
        bankAccountId: bankId,
        method,
        receiptDate: date,
        amount,
        reference: reference.trim() || null,
        comments: comments.trim() || null,
      });
      toast.add({ severity: 'success', summary: 'Receipt created' });
      navigate('/ar/receipts/' + r.id);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="New receipt" subtitle="Record cash received from a customer" />
      {error && <UiMessage severity="error">{error}</UiMessage>}
      <div className="surface-card">
        <div className="form-grid">
          <div className="field">
            <label htmlFor="rn-ou">Operating unit</label>
            <UiSelect
              inputId="rn-ou"
              options={ous}
              optionLabel="code"
              optionValue="id"
              value={ouId}
              onChange={setOu}
              ariaLabel="Operating unit"
            />
          </div>
          <div className="field">
            <label htmlFor="rn-cu">Customer (leave empty if unidentified)</label>
            <UiAutocomplete
              inputId="rn-cu"
              value={customer}
              onChange={setCustomerVal}
              suggestions={found}
              optionLabel="label"
              forceSelection
              completeMethod={search}
              placeholder="Search customer"
              ariaLabel="Customer"
            />
          </div>
          <div className="field">
            <label htmlFor="rn-bank">Bank account</label>
            <UiSelect
              inputId="rn-bank"
              options={banks}
              optionLabel="name"
              optionValue="id"
              value={bankId}
              onChange={setBankId}
              ariaLabel="Bank account"
            />
          </div>
          <div className="field">
            <label htmlFor="rn-method">Method</label>
            <UiSelect
              inputId="rn-method"
              options={RECEIPT_METHODS}
              value={method}
              onChange={setMethod}
              ariaLabel="Receipt method"
            />
          </div>
          <div className="field">
            <label htmlFor="rn-date">Receipt date</label>
            <input id="rn-date" className="ui-input" type="date" value={date} onChange={e => setDate(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="rn-amt">Amount</label>
            <UiNumber inputId="rn-amt" value={amount} onChange={setAmount} maxFractionDigits={2} ariaLabel="Amount" />
          </div>
          <div className="field">
            <label htmlFor="rn-ref">Reference</label>
            <input
              id="rn-ref"
              className="ui-input"
              value={reference}
              onChange={e => setReference(e.target.value)}
              maxLength={100}
              placeholder="Transfer / cheque no. or invoice numbers"
            />
          </div>
          <div className="field">
            <label htmlFor="rn-cm">Comments</label>
            <input
              id="rn-cm"
              className="ui-input"
              value={comments}
              onChange={e => setComments(e.target.value)}
              maxLength={500}
            />
          </div>
        </div>
        <div className="form-actions">
          <UiButton label="Cancel" severity="secondary" text onClick={() => navigate('/ar/receipts')} />
          <UiButton
            icon="wallet"
            label="Create receipt"
            loading={busy}
            disabled={!ouId || !bankId || !(amount && amount > 0) || !date}
            onClick={save}
          />
        </div>
      </div>
    </>
  );
}
