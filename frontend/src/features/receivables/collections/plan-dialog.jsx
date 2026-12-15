import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { UiButton, UiCheckbox, UiDialog, UiMessage, UiNumber, fmtNumber, useToast } from '@/components/ui';
import { loadOpenItems, today } from './coll-util';

const r2 = v => Math.round((v + Number.EPSILON) * 100) / 100;

const plus = days => {
  const d = new Date(today());
  d.setDate(d.getDate() + days);
  return d.toISOString().slice(0, 10);
};

/** Payment plan with an installment editor. One installment is a promise to pay. */
export function PlanDialog({ visible = false, onVisibleChange, customerId = null, onSaved }) {
  const toast = useToast();
  const [items, setItems] = useState([]);
  const [picked, setPicked] = useState(() => new Set());
  const [rows, setRows] = useState([]);
  const [notes, setNotes] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!visible) return undefined;
    let active = true;
    setPicked(new Set());
    setRows([{ dueDate: plus(7), amount: null }]);
    setNotes('');
    setError('');
    if (customerId) {
      loadOpenItems(customerId)
        .then(v => {
          if (active) setItems(v.filter(i => i.amountDue > 0 && i.class !== 'CreditMemo'));
        })
        .catch(e => {
          if (active) setError(errorText(e));
        });
    } else {
      setItems([]);
    }
    return () => {
      active = false;
    };
  }, [visible, customerId]);

  const open = r2(items.filter(i => picked.has(i.id)).reduce((s, i) => s + i.amountDue, 0));
  const total = r2(rows.reduce((s, r) => s + (r.amount ?? 0), 0));

  const toggle = (i, on) => {
    const s = new Set(picked);
    if (on) s.add(i.id);
    else s.delete(i.id);
    setPicked(s);
    if (rows.length === 1 && !rows[0].amount) {
      const nextOpen = r2(items.filter(x => s.has(x.id)).reduce((sum, x) => sum + x.amountDue, 0));
      setRows(prev => prev.map((r, idx) => (idx === 0 ? { ...r, amount: nextOpen } : r)));
    }
  };

  const add = () => {
    setRows(prev => {
      const last = prev[prev.length - 1];
      const d = new Date(last?.dueDate || today());
      d.setMonth(d.getMonth() + 1);
      return [...prev, { dueDate: d.toISOString().slice(0, 10), amount: null }];
    });
  };

  const remove = i => setRows(prev => prev.filter((_, n) => n !== i));

  const split = () => {
    const n = rows.length;
    if (!open || !n) return;
    const part = r2(open / n);
    const d = new Date(rows[0].dueDate || today());
    setRows(
      rows.map((_, k) => {
        const x = new Date(d);
        x.setMonth(x.getMonth() + k);
        return { dueDate: x.toISOString().slice(0, 10), amount: k === n - 1 ? r2(open - part * (n - 1)) : part };
      }),
    );
  };

  const save = async () => {
    const ids = [...picked];
    if (!ids.length) {
      setError('Choose at least one invoice.');
      return;
    }
    if (rows.some(r => !r.dueDate || !r.amount)) {
      setError('Every installment needs a date and an amount.');
      return;
    }
    if (total > open) {
      setError('The installments exceed the open balance of the chosen invoices.');
      return;
    }
    setBusy(true);
    try {
      await http.post('/api/ar/payment-plans', {
        customerId,
        transactionIds: ids,
        installments: rows,
        notes: notes || null,
      });
      toast.add({
        severity: 'success',
        summary: rows.length === 1 ? 'Promise to pay recorded' : 'Payment plan created',
      });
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
      header="New payment plan / promise to pay"
      visible={visible}
      onVisibleChange={onVisibleChange}
      width="min(42rem, 95vw)"
      footer={
        <>
          <UiButton label="Cancel" severity="secondary" text onClick={() => onVisibleChange?.(false)} />
          <UiButton label="Create plan" loading={busy} onClick={save} />
        </>
      }
    >
      <h3 className="form-section">Invoices covered</h3>
      <div className="ui-table-wrap">
        <table className="ui-table">
          <thead>
            <tr>
              <th></th>
              <th>Document</th>
              <th>Due</th>
              <th className="num">Amount due</th>
            </tr>
          </thead>
          <tbody>
            {items.length === 0 ? (
              <tr>
                <td colSpan={4} className="text-muted">
                  No open invoices.
                </td>
              </tr>
            ) : (
              items.map(i => (
                <tr key={i.id}>
                  <td>
                    <UiCheckbox binary checked={picked.has(i.id)} onChange={on => toggle(i, on)} ariaLabel={`Cover ${i.number}`} />
                  </td>
                  <td>{i.number}</td>
                  <td>{i.dueDate}</td>
                  <td className="num">
                    {i.currency} {fmtNumber(i.amountDue, '1.2-2')}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
      <p>
        Open balance covered: <b>{fmtNumber(open, '1.2-2')}</b>
      </p>
      <h3 className="form-section">
        Installments {rows.length === 1 && <span className="text-muted">(promise to pay)</span>}
      </h3>
      {rows.map((r, idx) => (
        <div key={idx} className="form-grid cols-3">
          <div className="field">
            <label htmlFor={`pl-d${idx}`}>Due date</label>
            <input
              id={`pl-d${idx}`}
              className="ui-input"
              type="date"
              value={r.dueDate}
              onChange={e => setRows(prev => prev.map((x, n) => (n === idx ? { ...x, dueDate: e.target.value } : x)))}
            />
          </div>
          <div className="field">
            <label htmlFor={`pl-a${idx}`}>Amount</label>
            <UiNumber
              inputId={`pl-a${idx}`}
              value={r.amount}
              onChange={v => setRows(prev => prev.map((x, n) => (n === idx ? { ...x, amount: v } : x)))}
              min={0}
              maxFractionDigits={2}
              ariaLabel="Installment amount"
            />
          </div>
          <div className="field">
            <label>&nbsp;</label>
            {rows.length > 1 && <UiButton label="Remove" severity="danger" text onClick={() => remove(idx)} />}
          </div>
        </div>
      ))}
      <div className="toolbar">
        <UiButton icon="plus" label="Add installment" severity="secondary" outlined onClick={add} />
        <UiButton label="Split evenly (monthly)" severity="secondary" text onClick={split} />
        <span>
          Total <b>{fmtNumber(total, '1.2-2')}</b>
        </span>
      </div>
      <div className="field">
        <label htmlFor="pl-notes">Notes</label>
        <input id="pl-notes" className="ui-input" value={notes} onChange={e => setNotes(e.target.value)} maxLength={1000} />
      </div>
      {error && <UiMessage severity="error">{error}</UiMessage>}
    </UiDialog>
  );
}
