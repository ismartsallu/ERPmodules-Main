import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiDialog, UiMessage, UiNumber, UiTag, fmtNumber, label, useToast } from '@/components/ui';
import { r2, receiptSeverity, today } from './ar-util';

/** Application workbench: the customer's open items with an apply amount per row, auto-apply, on account, refund, unapply and reverse. */
export function ReceiptDetail() {
  const toast = useToast();
  const { id: paramId } = useParams();
  const id = Number(paramId);
  const navigate = useNavigate();
  const auth = useAuth();

  const [d, setD] = useState(null);
  const [items, setItems] = useState([]);
  const [amounts, setAmounts] = useState([]);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [revOpen, setRevOpen] = useState(false);
  const [refundOpen, setRefundOpen] = useState(false);
  const [reason, setReason] = useState('');
  const [revDate, setRevDate] = useState(today);
  const [onAccount, setOnAccount] = useState(null);
  const [writeOff, setWriteOff] = useState(false);
  const [refundAmount, setRefundAmount] = useState(null);

  const canEdit = auth.can('AR.RECEIPT');
  const toApply = useMemo(
    () => r2(amounts.reduce((s, v) => s + (v ?? 0), 0) + (onAccount ?? 0)),
    [amounts, onAccount],
  );

  const setAmount = (i, v) => setAmounts(a => a.map((x, n) => (n === i ? v : x)));

  const load = useCallback(async targetId => {
    try {
      const r = await http.get('/api/ar/receipts/' + targetId);
      setD(r);
      breadcrumbService.setDetail(r.number);
      if (r.customerId && r.status === 'Confirmed') {
        const acct = await http.get(`/api/ar/customers/${r.customerId}/account`, {
          params: { ouId: String(r.operatingUnitId) },
        });
        const open = acct.openItems.filter(
          i => i.class !== 'CreditMemo' && i.amountDue > 0 && i.currency === r.currency && i.operatingUnitId === r.operatingUnitId,
        );
        setItems(open);
        setAmounts(open.map(() => null));
      } else {
        setItems([]);
        setAmounts([]);
      }
    } catch (e) {
      setError(errorText(e));
    }
  }, []);

  useEffect(() => {
    load(id);
  }, [id, load]);

  const run = async (call, ok, close) => {
    setBusy(true);
    setError('');
    try {
      await call();
      toast.add({ severity: 'success', summary: ok });
      close?.();
      await load(id);
    } catch (e) {
      setError(errorText(e));
      close?.();
    } finally {
      setBusy(false);
    }
  };

  const apply = () => {
    const lines = items.map((it, i) => ({ transactionId: it.id, amount: amounts[i] ?? 0 })).filter(l => l.amount > 0);
    return run(async () => {
      await http.post(`/api/ar/receipts/${id}/applications`, {
        lines,
        onAccount: onAccount || null,
        writeOffRemainder: writeOff,
      });
      setOnAccount(null);
    }, 'Applied');
  };

  const autoApply = () =>
    run(async () => {
      const r = await http.post(`/api/ar/receipts/${id}/auto-apply`, {});
      toast.add({
        severity: 'info',
        summary: r.applied.length ? `Applied to ${r.applied.map(a => a.transactionNumber).join(', ')}` : 'Nothing to apply',
      });
    }, 'Auto-apply finished');

  const unapply = a => run(() => http.delete(`/api/ar/receipts/${id}/applications/${a.id}`), 'Unapplied');
  const refund = () =>
    run(() => http.post(`/api/ar/receipts/${id}/refund`, { amount: refundAmount }), 'Refunded', () => setRefundOpen(false));
  const reverse = () =>
    run(
      () => http.post(`/api/ar/receipts/${id}/reverse`, { reason: reason.trim(), date: revDate }),
      'Receipt reversed',
      () => setRevOpen(false),
    );

  return (
    <div className="p-ar-receipts-detail">
      <style>{`
        .p-ar-receipts-detail .muted { font-size: .8rem; }
        .p-ar-receipts-detail dl { display: grid; grid-template-columns: 11rem 1fr; gap: .35rem .75rem; margin: 0; }
        .p-ar-receipts-detail dd { margin: 0; }
        .p-ar-receipts-detail .bar { display: flex; flex-wrap: wrap; align-items: flex-end; gap: .75rem; margin-top: .75rem; }
      `}</style>
      {d ? (
        <>
          <PageHeader title={`Receipt ${d.number}`} subtitle={`${d.customerName ?? 'Unidentified'} · ${d.bankAccountName}`}>
            <UiTag value={d.status} severity={receiptSeverity(d.status)} />
            {d.customerId && (
              <UiButton
                icon="user"
                label="Customer account"
                severity="secondary"
                outlined
                onClick={() => navigate(`/ar/customers/${d.customerId}/account`)}
              />
            )}
            {canEdit && d.status === 'Confirmed' && (
              <UiButton icon="undo" label="Reverse" severity="danger" outlined onClick={() => setRevOpen(true)} />
            )}
          </PageHeader>
          {error && <UiMessage severity="error">{error}</UiMessage>}
          {d.status === 'Reversed' && (
            <UiMessage severity="warn">
              Reversed on {d.reversalDate}: {label(d.reversalReason)}
            </UiMessage>
          )}
          {d.reconciled && <UiMessage severity="info">This receipt is reconciled to a bank statement line.</UiMessage>}
          <div className="surface-card">
            <dl>
              <dt>Date / method</dt>
              <dd>
                {d.receiptDate} · {label(d.method)}
              </dd>
              <dt>Amount</dt>
              <dd>
                <b>
                  {d.currency} {fmtNumber(d.amount, '1.2-2')}
                </b>{' '}
                <span className="muted">rate {fmtNumber(d.rate, '1.2-6')}</span>
              </dd>
              <dt>Applied</dt>
              <dd>
                {fmtNumber(d.amountApplied, '1.2-2')}{' '}
                <span className="muted">(incl. {fmtNumber(d.onAccount, '1.2-2')} on account)</span>
              </dd>
              <dt>Unapplied</dt>
              <dd>
                <b>{fmtNumber(d.unapplied, '1.2-2')}</b>
              </dd>
              {d.reference && (
                <>
                  <dt>Reference</dt>
                  <dd>{d.reference}</dd>
                </>
              )}
              {d.journal && (
                <>
                  <dt>Journal</dt>
                  <dd>
                    {d.journal.number}
                    {d.reversalJournal && <span className="muted"> · reversal {d.reversalJournal.number}</span>}
                  </dd>
                </>
              )}
            </dl>
          </div>

          {canEdit &&
            d.status === 'Confirmed' &&
            d.unapplied > 0 &&
            (!d.customerId ? (
              <UiMessage severity="info">
                This is an unidentified receipt. Assign it to a customer before applying it (reverse it and re-enter it with the
                customer).
              </UiMessage>
            ) : (
              <div className="surface-card">
                <h2 className="form-section">Apply to open items</h2>
                <div className="ui-table-wrap">
                  <table className="ui-table">
                    <thead>
                      <tr>
                        <th>Document</th>
                        <th>Type</th>
                        <th>Due</th>
                        <th className="num">Days overdue</th>
                        <th className="num">Amount due</th>
                        <th className="num">Apply amount</th>
                      </tr>
                    </thead>
                    <tbody>
                      {items.length === 0 ? (
                        <tr>
                          <td colSpan={6}>
                            <EmptyState
                              title="No open items"
                              message="This customer has no open invoices or debit memos in this currency."
                            />
                          </td>
                        </tr>
                      ) : (
                        items.map((it, i) => (
                          <tr key={it.id}>
                            <td>
                              <b>{it.number}</b>
                            </td>
                            <td>{it.class}</td>
                            <td>{it.dueDate}</td>
                            <td className="num">{it.daysOverdue}</td>
                            <td className="num">{fmtNumber(it.amountDue, '1.2-2')}</td>
                            <td className="num">
                              <UiNumber
                                value={amounts[i] ?? null}
                                onChange={v => setAmount(i, v)}
                                min={0}
                                max={it.amountDue}
                                maxFractionDigits={2}
                                ariaLabel={`Apply amount for ${it.number}`}
                              />
                            </td>
                          </tr>
                        ))
                      )}
                    </tbody>
                  </table>
                </div>
                <div className="bar">
                  <div className="field">
                    <label htmlFor="rd-oa">On account</label>
                    <UiNumber
                      inputId="rd-oa"
                      value={onAccount}
                      onChange={setOnAccount}
                      min={0}
                      maxFractionDigits={2}
                      ariaLabel="On account amount"
                    />
                  </div>
                  <UiCheckbox
                    binary
                    checked={writeOff}
                    onChange={setWriteOff}
                    label="Write off small remainder"
                    ariaLabel="Write off small remainder"
                  />
                  <span className="muted">
                    To apply {fmtNumber(toApply, '1.2-2')} of {fmtNumber(d.unapplied, '1.2-2')}
                  </span>
                  <UiButton
                    icon="check"
                    label="Apply"
                    loading={busy}
                    disabled={toApply <= 0 || toApply > d.unapplied}
                    onClick={apply}
                  />
                  <UiButton
                    icon="bolt"
                    label="Auto-apply"
                    severity="secondary"
                    outlined
                    loading={busy}
                    onClick={autoApply}
                  />
                  <UiButton
                    icon="send"
                    label="Refund…"
                    severity="secondary"
                    outlined
                    onClick={() => setRefundOpen(true)}
                  />
                </div>
              </div>
            ))}

          <div className="surface-card">
            <h2 className="form-section">Applications</h2>
            <div className="ui-table-wrap">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Kind</th>
                    <th>Applied to</th>
                    <th>GL date</th>
                    <th>Status</th>
                    <th className="num">Amount</th>
                    <th className="num">Exchange gain / loss</th>
                    <th></th>
                  </tr>
                </thead>
                <tbody>
                  {d.applications.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="muted">
                        Nothing applied yet.
                      </td>
                    </tr>
                  ) : (
                    d.applications.map(a => (
                      <tr key={a.id}>
                        <td>{label(a.kind)}</td>
                        <td>{a.transactionNumber ?? '—'}</td>
                        <td>{a.glDate}</td>
                        <td>{label(a.status)}</td>
                        <td className="num">{fmtNumber(a.amount, '1.2-2')}</td>
                        <td className="num">{fmtNumber(a.exchangeGainLoss, '1.2-2')}</td>
                        <td className="num">
                          {canEdit && d.status === 'Confirmed' && a.status === 'Applied' && (
                            <UiButton label="Unapply" size="small" severity="danger" text onClick={() => unapply(a)} />
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>

          <UiDialog
            header="Reverse receipt"
            visible={revOpen}
            onVisibleChange={setRevOpen}
            width="min(32rem, 95vw)"
            footer={
              <>
                <UiButton label="Cancel" severity="secondary" text onClick={() => setRevOpen(false)} />
                <UiButton
                  label="Reverse receipt"
                  severity="danger"
                  loading={busy}
                  disabled={!reason.trim() || !revDate}
                  onClick={reverse}
                />
              </>
            }
          >
            <p className="muted">Every application is unapplied and the receipt journal is reversed.</p>
            <div className="field">
              <label htmlFor="rv-date">Reversal date</label>
              <input id="rv-date" className="ui-input" type="date" value={revDate} onChange={e => setRevDate(e.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="rv-reason">Reason</label>
              <input
                id="rv-reason"
                className="ui-input"
                value={reason}
                onChange={e => setReason(e.target.value)}
                maxLength={500}
              />
            </div>
          </UiDialog>
          <UiDialog
            header="Refund customer"
            visible={refundOpen}
            onVisibleChange={setRefundOpen}
            width="min(28rem, 95vw)"
            footer={
              <>
                <UiButton label="Cancel" severity="secondary" text onClick={() => setRefundOpen(false)} />
                <UiButton
                  label="Refund"
                  loading={busy}
                  disabled={!(refundAmount && refundAmount > 0 && refundAmount <= d.unapplied)}
                  onClick={refund}
                />
              </>
            }
          >
            <div className="field">
              <label htmlFor="rf-amt">Amount (max {fmtNumber(d.unapplied, '1.2-2')})</label>
              <UiNumber
                inputId="rf-amt"
                value={refundAmount}
                onChange={setRefundAmount}
                min={0}
                max={d.unapplied}
                maxFractionDigits={2}
                ariaLabel="Refund amount"
              />
            </div>
          </UiDialog>
        </>
      ) : (
        error && <UiMessage severity="error">{error}</UiMessage>
      )}
    </div>
  );
}
