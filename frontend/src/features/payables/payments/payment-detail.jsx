import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiButton, UiDialog, UiMessage, UiTag, fmtNumber, label, useToast } from '@/components/ui';
import { blobErrorText, paymentSeverity, saveBlob, today } from './pay-util';

/** One payment: invoices paid, WHT, discount, journal; void dialog and WHT certificate download. */
export function PaymentDetail() {
  const toast = useToast();
  const { id: routeId } = useParams();
  const id = Number(routeId);
  const auth = useAuth();

  const [d, setD] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [voidOpen, setVoidOpen] = useState(false);
  const [reason, setReason] = useState('');
  const [voidDate, setVoidDate] = useState(() => today());

  const load = async () => {
    try {
      const p = await http.get('/api/ap/payments/' + id);
      setD(p);
      breadcrumbService.setDetail(p.number);
    } catch (e) {
      setError(errorText(e));
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  const doVoid = async () => {
    setBusy(true);
    setError('');
    try {
      setD(await http.post(`/api/ap/payments/${id}/void`, { reason: reason.trim(), date: voidDate }));
      setVoidOpen(false);
      toast.add({ severity: 'success', summary: 'Payment voided' });
    } catch (e) {
      setError(errorText(e));
      setVoidOpen(false);
    }
    setBusy(false);
  };

  const certificate = async () => {
    try {
      saveBlob(await http.get(`/api/ap/payments/${id}/wht-certificate`, { responseType: 'blob' }), `WHT-${d?.number}.pdf`);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not download the certificate', detail: await blobErrorText(e) });
    }
  };

  return (
    <div className="p-ap-payments-detail">
      <style>{`
        .p-ap-payments-detail .muted { font-size: .8rem; }
        .p-ap-payments-detail dl { display: grid; grid-template-columns: 11rem 1fr; gap: .35rem .75rem; margin: 0; }
        .p-ap-payments-detail dd { margin: 0; }
      `}</style>
      {d ? (
        <>
          <PageHeader title={`Payment ${d.number}`} subtitle={`${d.supplierName} · ${d.siteCode}`}>
            <UiTag value={d.status} severity={paymentSeverity(d.status)} />
            {d.wht > 0 && <UiButton icon="file-pdf" label="WHT certificate" severity="secondary" outlined onClick={certificate} />}
            {auth.can('AP.PAY') && d.status === 'Created' && (
              <UiButton icon="ban" label="Void" severity="danger" outlined onClick={() => setVoidOpen(true)} />
            )}
          </PageHeader>
          {error && <UiMessage severity="error">{error}</UiMessage>}
          {d.voided && (
            <UiMessage severity="warn">
              Voided on {d.voided.voidDate}: {label(d.voided.reason)}
            </UiMessage>
          )}
          <div className="surface-card">
            <dl>
              <dt>Date</dt>
              <dd>{d.paymentDate}</dd>
              <dt>Method</dt>
              <dd>
                {label(d.method)}
                {d.chequeNumber && ` · cheque ${d.chequeNumber}`}
              </dd>
              <dt>Bank account</dt>
              <dd>{d.bankAccountName}</dd>
              {d.supplierBankIban && (
                <>
                  <dt>Supplier IBAN</dt>
                  <dd>{d.supplierBankIban}</dd>
                </>
              )}
              <dt>Currency</dt>
              <dd>
                {d.currency} <span className="muted">rate {fmtNumber(d.rate, '1.2-6')}</span>
              </dd>
              <dt>Cash paid</dt>
              <dd>
                <b>
                  {d.currency} {fmtNumber(d.amount, '1.2-2')}
                </b>
              </dd>
              <dt>Gross / WHT / discount</dt>
              <dd>
                {fmtNumber(d.gross, '1.2-2')} / {fmtNumber(d.wht, '1.2-2')} / {fmtNumber(d.discount, '1.2-2')}
              </dd>
              {d.batchNumber && (
                <>
                  <dt>Batch</dt>
                  <dd>
                    <Link to={`/ap/payment-batches/${d.batchId}`}>{d.batchNumber}</Link>
                  </dd>
                </>
              )}
              {d.journal && (
                <>
                  <dt>Journal</dt>
                  <dd>
                    {d.journal.number} <span className="muted">{d.journal.accountingDate}</span>
                  </dd>
                </>
              )}
              {d.voidJournal && (
                <>
                  <dt>Void journal</dt>
                  <dd>{d.voidJournal.number}</dd>
                </>
              )}
              {d.clearedDate && (
                <>
                  <dt>Cleared</dt>
                  <dd>{d.clearedDate}</dd>
                </>
              )}
            </dl>
          </div>
          <div className="surface-card">
            <div className="ui-table-wrap">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Invoice</th>
                    <th>Supplier invoice</th>
                    <th className="num">Paid</th>
                    <th className="num">WHT</th>
                    <th className="num">Discount</th>
                    <th className="num">Cash</th>
                  </tr>
                </thead>
                <tbody>
                  {d.invoices.map(i => (
                    <tr key={i.invoiceId}>
                      <td>{i.number}</td>
                      <td>{i.supplierInvoiceNumber}</td>
                      <td className="num">{fmtNumber(i.gross, '1.2-2')}</td>
                      <td className="num">{fmtNumber(i.wht, '1.2-2')}</td>
                      <td className="num">{fmtNumber(i.discount, '1.2-2')}</td>
                      <td className="num">{fmtNumber(i.cash, '1.2-2')}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
          <UiDialog
            header="Void payment"
            visible={voidOpen}
            onVisibleChange={setVoidOpen}
            width="min(32rem, 95vw)"
            footer={
              <>
                <UiButton label="Cancel" severity="secondary" text onClick={() => setVoidOpen(false)} />
                <UiButton label="Void payment" severity="danger" loading={busy} disabled={!reason.trim() || !voidDate} onClick={doVoid} />
              </>
            }
          >
            <div className="field">
              <label htmlFor="vd-date">Void date</label>
              <input id="vd-date" className="ui-input" type="date" value={voidDate} onChange={e => setVoidDate(e.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="vd-reason">Reason</label>
              <input id="vd-reason" className="ui-input" value={reason} onChange={e => setReason(e.target.value)} maxLength={500} />
            </div>
          </UiDialog>
        </>
      ) : (
        error && <UiMessage severity="error">{error}</UiMessage>
      )}
    </div>
  );
}
