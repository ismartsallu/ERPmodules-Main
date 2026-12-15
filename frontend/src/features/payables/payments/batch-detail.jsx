import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiButton, UiMessage, UiTag, fmtNumber, label, useToast } from '@/components/ui';
import { batchSeverity, blobErrorText, saveBlob } from './pay-util';

/** Batch review: payments per supplier site, exclusions with reasons, remove invoices, confirm (posts the accounting and builds the bank file), cancel, download the file. */
export function BatchDetail() {
  const toast = useToast();
  const { id: routeId } = useParams();
  const id = Number(routeId);
  const auth = useAuth();

  const [v, setV] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const load = async () => {
    try {
      const p = await http.get('/api/ap/payment-batches/' + id);
      setV(p);
      breadcrumbService.setDetail(p.batch.number);
    } catch (e) {
      setError(errorText(e));
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  const remove = async invoiceId => {
    try {
      setV(await http.post(`/api/ap/payment-batches/${id}/remove-invoice`, { invoiceId }));
    } catch (e) {
      setError(errorText(e));
    }
  };

  const act = async action => {
    setBusy(true);
    setError('');
    try {
      setV(await http.post(`/api/ap/payment-batches/${id}/${action}`, {}));
      toast.add({ severity: 'success', summary: action === 'confirm' ? 'Batch confirmed' : 'Batch cancelled' });
    } catch (e) {
      setError(errorText(e));
    }
    setBusy(false);
  };

  const download = async name => {
    try {
      saveBlob(await http.get(`/api/ap/payment-batches/${id}/file`, { responseType: 'blob' }), name);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not download the file', detail: await blobErrorText(e) });
    }
  };

  return (
    <div className="p-ap-payments-batch-detail">
      <style>{`.p-ap-payments-batch-detail .muted { font-size: .8rem; }`}</style>
      {v ? (
        <>
          <PageHeader
            title={`Batch ${v.batch.number}`}
            subtitle={`${v.batch.bankAccountName} · ${v.batch.method} · pay through ${v.batch.payThroughDate}`}
          >
            <UiTag value={v.batch.status} severity={batchSeverity(v.batch.status)} />
          </PageHeader>
          {error && <UiMessage severity="error">{error}</UiMessage>}
          {v.batch.status === 'Selected' && (
            <UiMessage severity="info">Step 2 of 3: review the selection. Nothing is posted until you confirm.</UiMessage>
          )}

          {v.exclusions.map((e, idx) => (
            <UiMessage key={idx} severity="warn">
              Excluded {e.supplierName}
              {e.siteCode ? ` / ${e.siteCode}` : ''}: {label(e.reason)}
            </UiMessage>
          ))}

          {v.payments.length === 0 ? (
            <UiMessage severity="warn">No invoices are selected in this batch.</UiMessage>
          ) : (
            v.payments.map((pay, idx) => (
              <div key={pay.paymentId ?? idx} className="surface-card">
                <h3 className="card-title">
                  {pay.supplierName} <span className="muted">{pay.siteCode}</span>
                  {pay.number && (
                    <>
                      {' '}
                      <Link to={`/ap/payments/${pay.paymentId}`}>{pay.number}</Link>
                    </>
                  )}{' '}
                  <UiTag value={pay.status} severity={pay.status === 'Voided' ? 'danger' : 'secondary'} />
                </h3>
                <div className="ui-table-wrap">
                  <table className="ui-table">
                    <thead>
                      <tr>
                        <th>Invoice</th>
                        <th>Supplier invoice</th>
                        <th>Due</th>
                        <th className="num">Gross</th>
                        <th className="num">WHT</th>
                        <th className="num">Discount</th>
                        <th className="num">Cash</th>
                        <th></th>
                      </tr>
                    </thead>
                    <tbody>
                      {pay.invoices.map(i => (
                        <tr key={i.invoiceId}>
                          <td>{i.number}</td>
                          <td>{i.supplierInvoiceNumber}</td>
                          <td>{i.dueDate}</td>
                          <td className="num">{fmtNumber(i.gross, '1.2-2')}</td>
                          <td className="num">{fmtNumber(i.wht, '1.2-2')}</td>
                          <td className="num">{fmtNumber(i.discount, '1.2-2')}</td>
                          <td className="num">{fmtNumber(i.cash, '1.2-2')}</td>
                          <td>
                            {v.batch.status === 'Selected' && auth.can('AP.PAY') && (
                              <UiButton
                                icon="trash"
                                text
                                severity="danger"
                                ariaLabel={`Remove ${i.number}`}
                                onClick={() => remove(i.invoiceId)}
                              />
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                    <tfoot>
                      <tr>
                        <th colSpan={3}>Total {pay.currency}</th>
                        <th className="num">{fmtNumber(pay.gross, '1.2-2')}</th>
                        <th className="num">{fmtNumber(pay.wht, '1.2-2')}</th>
                        <th className="num">{fmtNumber(pay.discount, '1.2-2')}</th>
                        <th className="num">{fmtNumber(pay.cash, '1.2-2')}</th>
                        <th></th>
                      </tr>
                    </tfoot>
                  </table>
                </div>
              </div>
            ))
          )}

          {v.totals.map(t => (
            <p key={t.currency}>
              <b>
                {t.count} payments, {t.currency} {fmtNumber(t.cash, '1.2-2')}
              </b>
            </p>
          ))}

          <div className="flex flex-wrap gap-2 mt-4">
            {v.batch.status === 'Selected' && auth.can('AP.PAY') && (
              <>
                <UiButton
                  icon="check"
                  label="Confirm and post"
                  severity="success"
                  loading={busy}
                  disabled={!v.payments.length}
                  onClick={() => act('confirm')}
                />
                <UiButton icon="times" label="Cancel batch" severity="danger" outlined loading={busy} onClick={() => act('cancel')} />
              </>
            )}
            {v.batch.status === 'Confirmed' && v.batch.fileName && (
              <UiButton icon="download" label={`Download ${v.batch.fileName}`} onClick={() => download(v.batch.fileName)} />
            )}
          </div>
        </>
      ) : (
        error && <UiMessage severity="error">{error}</UiMessage>
      )}
    </div>
  );
}
