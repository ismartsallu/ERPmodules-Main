import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { UiAutocomplete, UiButton, UiCheckbox, UiDialog, UiMessage, UiNumber, UiSelect, humanize, useToast } from '@/components/ui';
import { loadOpenItems, searchCustomers } from './coll-util';

/** Open a dispute on an open invoice. With no fixed customer the user searches for one first. */
export function DisputeOpenDialog({ visible = false, onVisibleChange, fixedCustomer = null, onSaved }) {
  const toast = useToast();
  const [customer, setCustomer] = useState(null);
  const [found, setFound] = useState([]);
  const [items, setItems] = useState([]);
  const [categories, setCategories] = useState([]);
  const [txnId, setTxnId] = useState(null);
  const [amount, setAmount] = useState(null);
  const [category, setCategory] = useState(null);
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const loadItems = async custId => {
    try {
      const all = await loadOpenItems(custId);
      setItems(
        all
          .filter(i => i.amountDue > 0)
          .map(i => ({ ...i, label: `${i.number}  due ${i.amountDue.toFixed(2)} ${i.currency}` })),
      );
    } catch (e) {
      setError(errorText(e));
    }
  };

  useEffect(() => {
    if (!visible) return undefined;
    let active = true;
    setTxnId(null);
    setAmount(null);
    setCategory(null);
    setReason('');
    setError('');
    setItems([]);
    http
      .get('/api/ar/disputes/categories')
      .then(v => {
        if (active) setCategories(v);
      })
      .catch(() => {});
    if (fixedCustomer) loadItems(fixedCustomer);
    else setCustomer(null);
    return () => {
      active = false;
    };
  }, [visible, fixedCustomer]);

  const search = async q => {
    try {
      setFound(await searchCustomers(q));
    } catch {
      setFound([]);
    }
  };

  const handleCustomer = v => {
    const c = v && typeof v === 'object' ? v : null;
    setCustomer(c);
    setTxnId(null);
    setItems([]);
    if (c) loadItems(c.id);
  };

  const pick = nextTxnId => {
    setTxnId(nextTxnId);
    const i = items.find(x => x.id === nextTxnId);
    if (i) setAmount(Math.max(0, i.amountDue - i.disputeAmount));
  };

  const save = async () => {
    if (!txnId || !amount || !category || !reason.trim()) {
      setError('Choose the invoice, amount, category and give a reason.');
      return;
    }
    setBusy(true);
    try {
      await http.post('/api/ar/disputes', { transactionId: txnId, amount, category, reason });
      toast.add({ severity: 'success', summary: 'Dispute opened' });
      onVisibleChange?.(false);
      onSaved?.();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <UiDialog
      header="Open dispute"
      visible={visible}
      onVisibleChange={onVisibleChange}
      width="min(36rem, 95vw)"
      footer={
        <>
          <UiButton label="Cancel" severity="secondary" text onClick={() => onVisibleChange?.(false)} />
          <UiButton label="Open dispute" loading={busy} onClick={save} />
        </>
      }
    >
      <div className="form-grid cols-2">
        {!fixedCustomer && (
          <div className="field span-all">
            <label htmlFor="do-cu">
              Customer<span className="req">*</span>
            </label>
            <UiAutocomplete
              inputId="do-cu"
              value={customer}
              onChange={handleCustomer}
              suggestions={found}
              optionLabel="label"
              forceSelection
              completeMethod={search}
              placeholder="Search customer"
              ariaLabel="Customer"
            />
          </div>
        )}
        <div className="field span-all">
          <label htmlFor="do-txn">
            Invoice<span className="req">*</span>
          </label>
          <UiSelect
            inputId="do-txn"
            options={items}
            optionLabel="label"
            optionValue="id"
            value={txnId}
            onChange={pick}
            ariaLabel="Invoice"
          />
        </div>
        <div className="field">
          <label htmlFor="do-amt">
            Disputed amount<span className="req">*</span>
          </label>
          <UiNumber inputId="do-amt" value={amount} onChange={setAmount} min={0} maxFractionDigits={2} ariaLabel="Disputed amount" />
        </div>
        <div className="field">
          <label htmlFor="do-cat">
            Category<span className="req">*</span>
          </label>
          <UiSelect
            inputId="do-cat"
            options={categories}
            optionLabel="meaning"
            optionValue="code"
            value={category}
            onChange={setCategory}
            ariaLabel="Category"
          />
        </div>
        <div className="field span-all">
          <label htmlFor="do-reason">
            Reason<span className="req">*</span>
          </label>
          <textarea
            id="do-reason"
            className="ui-input"
            rows={3}
            value={reason}
            onChange={e => setReason(e.target.value)}
            maxLength={1000}
          />
        </div>
      </div>
      {error && <UiMessage severity="error">{error}</UiMessage>}
    </UiDialog>
  );
}

/** Resolve (optionally with a credit memo for the disputed amount) or reject an open dispute. */
export function DisputeResolveDialog({ visible = false, onVisibleChange, dispute = null, onSaved }) {
  const toast = useToast();
  const [resolution, setResolution] = useState('');
  const [creditMemo, setCreditMemo] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (visible) {
      setResolution('');
      setCreditMemo(false);
      setError('');
    }
  }, [visible]);

  const act = async what => {
    if (!resolution.trim()) {
      setError('Enter the resolution.');
      return;
    }
    if (!dispute) return;
    setBusy(true);
    try {
      await http.post(
        `/api/ar/disputes/${dispute.id}/${what}`,
        what === 'resolve' ? { resolution, creditMemo } : { resolution },
      );
      toast.add({ severity: 'success', summary: what === 'resolve' ? 'Dispute resolved' : 'Dispute rejected' });
      onVisibleChange?.(false);
      onSaved?.();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <UiDialog
      header={`Dispute on ${dispute?.transactionNumber ?? ''}`}
      visible={visible}
      onVisibleChange={onVisibleChange}
      width="min(34rem, 95vw)"
      footer={
        <>
          <UiButton label="Cancel" severity="secondary" text onClick={() => onVisibleChange?.(false)} />
          <UiButton label="Reject dispute" severity="danger" outlined loading={busy} onClick={() => act('reject')} />
          <UiButton label="Resolve" loading={busy} onClick={() => act('resolve')} />
        </>
      }
    >
      <p>
        {humanize(dispute?.category)}: {humanize(dispute?.reason)} ({dispute?.currency} {dispute?.amount})
      </p>
      <div className="field">
        <label htmlFor="dr-res">
          Resolution<span className="req">*</span>
        </label>
        <textarea
          id="dr-res"
          className="ui-input"
          rows={3}
          value={resolution}
          onChange={e => setResolution(e.target.value)}
          maxLength={1000}
        />
      </div>
      <div className="field">
        <UiCheckbox
          binary
          checked={creditMemo}
          onChange={setCreditMemo}
          label="Raise a credit memo for the disputed amount (applied to the invoice)"
        />
      </div>
      {error && <UiMessage severity="error">{error}</UiMessage>}
    </UiDialog>
  );
}
