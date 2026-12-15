import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTableWrap, UiTag, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';
import { rfqSeverity } from './rfq-list';

/** RFQ workbench: invited suppliers and their quotes, the lines x suppliers comparison matrix, award and PO creation. */
export function RfqDetail() {
  const { id } = useParams();
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();

  const [d, setD] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [currencies, setCurrencies] = useState([]);
  const [terms, setTerms] = useState([]);

  const [qOpen, setQOpen] = useState(false);
  const [qSupplier, setQSupplier] = useState(null);
  const [qRows, setQRows] = useState([]);
  const [qError, setQError] = useState('');
  const [qCurrency, setQCurrency] = useState('SAR');
  const [qRate, setQRate] = useState(null);
  const [qValid, setQValid] = useState('');
  const [qTerm, setQTerm] = useState(null);
  const [qNotes, setQNotes] = useState('');

  const [aOpen, setAOpen] = useState(false);
  const [aTarget, setATarget] = useState(null);
  const [aReason, setAReason] = useState('');
  const [aError, setAError] = useState('');

  const canEdit = auth.can('PO.PO_ENTER');
  const canAward = canEdit && d?.status === 'Issued';
  const anyAwarded = !!d?.lines?.some(l => l.awardedSupplierId && !l.poId);

  const applyData = r => {
    setD(r);
    breadcrumbService.setDetail(r.number);
  };

  useEffect(() => {
    http.get('/api/po/rfqs/' + id).then(applyData).catch(e => setError(errorText(e)));
    http.get('/api/org/currencies').then(v => setCurrencies(v.map(c => c.code))).catch(() => {});
    http.get('/api/po/payment-terms').then(setTerms).catch(() => {});
  }, [id]);

  const priceOf = (l, supplierId) => l.prices.find(p => p.supplierId === supplierId);
  const supplierName = sid => d?.suppliers.find(s => s.supplierId === sid)?.name ?? '';

  const call = (path, method, body = null) => {
    const url = `/api/po/rfqs/${d.id}/${path}`;
    return method === 'post' ? http.post(url, body) : http.put(url, body);
  };

  const act = async path => {
    setBusy(true);
    setError('');
    try {
      const r = await call(path, 'post');
      if (path === 'create-pos') {
        applyData(r.rfq);
        toast.add({ severity: 'success', summary: 'Purchase orders created', detail: r.purchaseOrders.map(p => p.number).join(', ') });
      } else {
        applyData(r);
      }
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const openQuote = s => {
    const today = new Date().toISOString().slice(0, 10);
    setQSupplier(s);
    setQError('');
    setQCurrency(s.currency ?? 'SAR');
    setQRate(s.currency && s.currency !== 'SAR' ? s.rate : null);
    setQValid(s.validUntil ?? today);
    setQTerm(s.paymentTermId ?? null);
    setQNotes(s.notes ?? '');
    setQRows(
      d.lines.map(l => {
        const x = s.lines.find(q => q.rfqLineId === l.id);
        return {
          rfqLineId: l.id,
          label: `${l.lineNumber}. ${l.itemCode ?? ''} ${l.description}`.trim(),
          price: x?.unitPrice ?? null,
          lead: x?.leadTimeDays ?? null,
        };
      }),
    );
    setQOpen(true);
  };

  const patchQ = (i, p) => setQRows(rows => rows.map((r, k) => (k === i ? { ...r, ...p } : r)));

  const saveQuote = async () => {
    setBusy(true);
    setQError('');
    try {
      const lines = qRows.filter(r => r.price !== null).map(r => ({ rfqLineId: r.rfqLineId, unitPrice: r.price, leadTimeDays: r.lead ?? 0 }));
      const url = `/api/po/rfqs/${d.id}/quotes/${qSupplier.supplierId}`;
      applyData(
        await http.put(url, {
          currency: qCurrency,
          rate: qCurrency === 'SAR' ? null : qRate,
          paymentTermId: qTerm,
          validUntil: qValid,
          notes: qNotes || null,
          lines,
        }),
      );
      setQOpen(false);
    } catch (e) {
      setQError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const askAward = (line, supplierId) => {
    setATarget({ line, supplierId });
    setAReason('');
    setAError('');
    setAOpen(true);
  };

  const award = async () => {
    setBusy(true);
    setAError('');
    try {
      const reason = aReason.trim() || null;
      applyData(
        await call(
          'award',
          'post',
          aTarget.line ? { lines: [{ rfqLineId: aTarget.line.id, supplierId: aTarget.supplierId, reason }] } : { supplierId: aTarget.supplierId, reason },
        ),
      );
      setAOpen(false);
    } catch (e) {
      setAError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const clearAward = async l => {
    try {
      applyData(await call('award', 'post', { lines: [{ rfqLineId: l.id, supplierId: null }] }));
    } catch (e) {
      setError(errorText(e));
    }
  };

  return (
    <>
      <style>{`
        td.rfq-best { background: var(--ui-primary-soft, rgba(0, 0, 0, .06)); font-weight: 700; }
        td.rfq-won { outline: 2px solid var(--ui-primary); outline-offset: -2px; }
        .rfq-muted { color: var(--ui-text-muted); font-size: .8rem; }
      `}</style>
      <PageHeader title={`RFQ ${d?.number ?? ''}`} subtitle={d?.title ?? ''}>
        {d && (
          <>
            <UiTag value={d.status} severity={rfqSeverity(d.status)} />
            {canEdit && (
              <>
                {d.status === 'Draft' && <UiButton label="Issue" icon="send" loading={busy} onClick={() => act('issue')} />}
                {d.status === 'Issued' && (
                  <UiButton label="Create purchase orders" icon="check" loading={busy} disabled={!anyAwarded} onClick={() => act('create-pos')} />
                )}
                {(d.status === 'Draft' || d.status === 'Issued') && (
                  <UiButton label="Cancel RFQ" severity="danger" outlined loading={busy} onClick={() => act('cancel')} />
                )}
              </>
            )}
          </>
        )}
      </PageHeader>
      {error && <UiMessage severity="error">{error}</UiMessage>}

      {d && (
        <>
          <div className="surface-card">
            <div className="form-grid cols-3">
              <div className="field">
                <label>Quotes due by</label>
                <span>{d.dueDate}</span>
              </div>
              <div className="field span-2">
                <label>Notes</label>
                <span>{d.notes || '-'}</span>
              </div>
            </div>
          </div>

          <div className="surface-card mt-4">
            <h3 className="card-title">Invited suppliers and quotes</h3>
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Supplier</th>
                    <th>Quote</th>
                    <th>Valid until</th>
                    <th>Payment term</th>
                    <th className="num">Total (SAR)</th>
                    <th></th>
                  </tr>
                </thead>
                <tbody>
                  {d.suppliers.map(s => (
                    <tr key={s.supplierId}>
                      <td>
                        <b>{s.name}</b> <span className="rfq-muted">{s.number}</span>
                      </td>
                      <td>
                        {s.quoteId ? (
                          <>
                            {s.currency}
                            {s.currency !== 'SAR' && s.rate && <span className="rfq-muted"> @ {fmtNumber(s.rate, '1.2-6')}</span>} · {s.quotedLines} of{' '}
                            {d.lines.length} lines
                          </>
                        ) : (
                          <span className="rfq-muted">Awaiting quote</span>
                        )}
                      </td>
                      <td>
                        {s.validUntil}
                        {s.expired && <UiTag value="Expired" severity="danger" />}
                      </td>
                      <td>{s.paymentTerm}</td>
                      <td className="num">{s.quoteId ? fmtNumber(s.total, '1.2-2') : ''}</td>
                      <td>
                        {canEdit && d.status === 'Issued' && (
                          <UiButton label={s.quoteId ? 'Edit quote' : 'Enter quote'} severity="secondary" outlined onClick={() => openQuote(s)} />
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </UiTableWrap>
          </div>

          <div className="surface-card mt-4">
            <h3 className="card-title">Quote analysis</h3>
            <p className="rfq-muted">Unit prices in functional currency. The lowest valid price is highlighted; an expired quote cannot be awarded.</p>
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>#</th>
                    <th className="min-w-56">Item</th>
                    <th className="num">Qty</th>
                    {d.suppliers.map(s => (
                      <th key={s.supplierId} className="num">
                        {s.name}
                        {canAward && (
                          <>
                            <br />
                            <UiButton label="Award all" severity="secondary" text onClick={() => askAward(null, s.supplierId)} />
                          </>
                        )}
                      </th>
                    ))}
                    <th>Awarded</th>
                  </tr>
                </thead>
                <tbody>
                  {d.lines.map(l => (
                    <tr key={l.id}>
                      <td>{l.lineNumber}</td>
                      <td>
                        <b className="whitespace-nowrap">{l.itemCode}</b> {l.description}
                        {l.requisitionNumber && (
                          <>
                            <br />
                            <span className="rfq-muted">{l.requisitionNumber}</span>
                          </>
                        )}
                      </td>
                      <td className="num">
                        {fmtNumber(l.quantity, '1.0-4')} {l.uom}
                      </td>
                      {d.suppliers.map(s => {
                        const p = priceOf(l, s.supplierId);
                        return (
                          <td
                            key={s.supplierId}
                            className={`num ${p?.lowest ? 'rfq-best' : ''} ${l.awardedSupplierId === s.supplierId ? 'rfq-won' : ''}`.trim()}
                          >
                            {p ? (
                              <>
                                {fmtNumber(p.functionalPrice, '1.2-4')}
                                <br />
                                <span className="rfq-muted">
                                  {fmtNumber(p.amount, '1.2-2')} · {p.leadTimeDays} d
                                </span>
                                {p.expired ? (
                                  <UiTag value="Expired" severity="danger" />
                                ) : (
                                  canAward &&
                                  l.awardedSupplierId !== s.supplierId && (
                                    <>
                                      <br />
                                      <UiButton label="Award" severity="secondary" text onClick={() => askAward(l, s.supplierId)} />
                                    </>
                                  )
                                )}
                              </>
                            ) : (
                              <span className="rfq-muted">-</span>
                            )}
                          </td>
                        );
                      })}
                      <td>
                        {l.awardedSupplierId && (
                          <>
                            {supplierName(l.awardedSupplierId)}
                            {l.awardReason && (
                              <>
                                <br />
                                <span className="rfq-muted">{fmtLabel(l.awardReason)}</span>
                              </>
                            )}
                          </>
                        )}
                        {l.poNumber && (
                          <>
                            <br />
                            <a
                              href={'/po/orders/' + l.poId}
                              onClick={e => {
                                e.preventDefault();
                                navigate('/po/orders/' + l.poId);
                              }}
                            >
                              {l.poNumber}
                            </a>
                          </>
                        )}
                        {canAward && l.awardedSupplierId && (
                          <>
                            <br />
                            <UiButton label="Clear" severity="secondary" text onClick={() => clearAward(l)} />
                          </>
                        )}
                      </td>
                    </tr>
                  ))}
                  <tr>
                    <td colSpan={3}><b>Total (SAR)</b></td>
                    {d.suppliers.map(s => (
                      <td key={s.supplierId} className="num">
                        <b>{s.quoteId ? fmtNumber(s.total, '1.2-2') : ''}</b>
                      </td>
                    ))}
                    <td></td>
                  </tr>
                </tbody>
              </table>
            </UiTableWrap>
          </div>
        </>
      )}

      <UiDialog
        header={`Quote from ${qSupplier?.name ?? ''}`}
        visible={qOpen}
        onVisibleChange={setQOpen}
        width="min(46rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setQOpen(false)} />
            <UiButton label="Save quote" loading={busy} disabled={!qValid || !qCurrency} onClick={saveQuote} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field">
            <label htmlFor="q-cur">Currency<span className="req">*</span></label>
            <UiSelect inputId="q-cur" options={currencies} value={qCurrency} onChange={setQCurrency} ariaLabel="Currency" />
          </div>
          <div className="field">
            <label htmlFor="q-rate">Rate to SAR</label>
            <UiNumber inputId="q-rate" value={qRate} onChange={setQRate} min={0} maxFractionDigits={8} ariaLabel="Exchange rate" />
            <small className="hint">Leave empty for the corporate rate.</small>
          </div>
          <div className="field">
            <label htmlFor="q-valid">Valid until<span className="req">*</span></label>
            <input id="q-valid" className="ui-input" type="date" value={qValid} onChange={e => setQValid(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="q-term">Payment term</label>
            <UiSelect inputId="q-term" options={terms} optionLabel="name" optionValue="id" value={qTerm} onChange={setQTerm} showClear ariaLabel="Payment term" />
          </div>
          <div className="field span-all">
            <label htmlFor="q-notes">Notes</label>
            <input id="q-notes" className="ui-input" value={qNotes} onChange={e => setQNotes(e.target.value)} maxLength={1000} />
          </div>
        </div>
        <div className="ui-table-wrap">
          <table className="ui-table mt-4">
            <thead>
              <tr>
                <th>Line</th>
                <th className="num">Unit price</th>
                <th className="num">Lead time (days)</th>
              </tr>
            </thead>
            <tbody>
              {qRows.map((q, i) => (
                <tr key={q.rfqLineId}>
                  <td>{q.label}</td>
                  <td className="num">
                    <UiNumber value={q.price} onChange={v => patchQ(i, { price: v })} min={0} maxFractionDigits={6} ariaLabel="Unit price" />
                  </td>
                  <td className="num">
                    <UiNumber value={q.lead} onChange={v => patchQ(i, { lead: v })} min={0} maxFractionDigits={0} ariaLabel="Lead time in days" />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {qError && <UiMessage severity="error">{qError}</UiMessage>}
      </UiDialog>

      <UiDialog
        header="Award"
        visible={aOpen}
        onVisibleChange={setAOpen}
        width="min(32rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setAOpen(false)} />
            <UiButton label="Award" loading={busy} onClick={award} />
          </>
        }
      >
        <p>
          {aTarget?.line ? `Award line ${aTarget.line.lineNumber}` : 'Award every line'} to <b>{supplierName(aTarget?.supplierId ?? 0)}</b>.
        </p>
        <div className="field">
          <label htmlFor="a-reason">Reason</label>
          <input id="a-reason" className="ui-input" value={aReason} onChange={e => setAReason(e.target.value)} maxLength={500} />
          <small className="hint">Required when the award is not the lowest price.</small>
        </div>
        {aError && <UiMessage severity="error">{aError}</UiMessage>}
      </UiDialog>
    </>
  );
}
