import { useEffect, useMemo, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { Attachments } from '@/features/admin/files/attachments';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiAutocomplete, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTab, UiTabs, UiTag, fmtNumber, label, useToast } from '@/components/ui';
import { ApAccountPicker } from './ap-account-picker';
import { AP_TYPES, addDays, apSeverity, invoiceTotals, isMemo, previewLine } from './ap-util';

const emptyLine = () => ({
  poLineId: null,
  poDistributionId: null,
  poLabel: null,
  description: '',
  quantity: null,
  unitPrice: null,
  amount: null,
  taxCode: 'VAT15',
  whtCode: null,
  accountId: null,
  accountCode: null,
  matchBasis: 'None',
  taxAmount: 0,
  whtAmount: 0,
});

/** Supplier invoice workbench: header, lines (unmatched and PO-matched), totals, validation, holds, payments, accounting, attachments and approval history. */
export function InvoiceDetail() {
  const toast = useToast();
  const { id: routeId } = useParams();
  const navigate = useNavigate();
  const auth = useAuth();

  const [id, setId] = useState(null);
  const [inv, setInv] = useState(null);
  const [lines, setLines] = useState([]);
  const [tab, setTab] = useState('lines');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [dirty, setDirty] = useState(false);

  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [type, setType] = useState('Standard');
  const [supplier, setSupplierState] = useState(null);
  const [found, setFound] = useState([]);
  const [sites, setSites] = useState([]);
  const [siteId, setSiteId] = useState(null);
  const [supplierNo, setSupplierNo] = useState('');
  const [invoiceDate, setInvoiceDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [glDate, setGlDate] = useState('');
  const [currency, setCurrency] = useState(null);
  const [currencies, setCurrencies] = useState([]);
  const [terms, setTerms] = useState([]);
  const [paymentTermId, setPaymentTermId] = useState(null);
  const [supplierTermId, setSupplierTermId] = useState(null);
  const [description, setDescription] = useState('');
  const [vatCodes, setVatCodes] = useState(['VAT15', 'VAT0', 'EXEMPT']);
  const [whtCodes, setWhtCodes] = useState([]);

  const [matchOpen, setMatchOpen] = useState(false);
  const [poNumber, setPoNumber] = useState('');
  const [candidates, setCandidates] = useState([]);
  const [picks, setPicks] = useState({});
  const [prepayOpen, setPrepayOpen] = useState(false);
  const [prepayments, setPrepayments] = useState([]);
  const [applies, setApplies] = useState({});
  const [askOpen, setAskOpen] = useState(false);
  const [askKind, setAskKind] = useState('cancel');
  const [askId, setAskId] = useState(0);
  const [reason, setReason] = useState('');

  const editable = useMemo(
    () => !inv || (inv.status !== 'Cancelled' && inv.amountPaid === 0 && inv.prepaymentApplied === 0 && inv.approvalStatus !== 'Pending' && auth.can('AP.INVOICE_ENTER')),
    [inv, auth],
  );
  const openHolds = useMemo(() => inv?.holds.filter(h => h.status === 'Open').length ?? 0, [inv]);
  const reasonHeader = useMemo(() => ({ cancel: 'Cancel invoice', hold: 'Place invoice on hold', release: 'Release hold' })[askKind], [askKind]);
  const totals = useMemo(() => invoiceTotals(type, lines, dirty), [type, lines, dirty]);

  const dueDate = () => {
    if (inv?.dueDate && !dirty) return inv.dueDate;
    const term = terms.find(t => t.id === (paymentTermId ?? supplierTermId));
    return term && invoiceDate ? addDays(invoiceDate, term.dueDays) : null;
  };

  const fill = d => {
    setInv(d);
    setId(d.id);
    breadcrumbService.setDetail(d.number);
    setOuId(d.ouId);
    setType(d.type);
    setCurrency(d.currency);
    setPaymentTermId(d.paymentTermId);
    setSiteId(d.supplierSiteId);
    setSupplierState({ id: d.supplierId, number: '', name: d.supplierName, label: d.supplierName });
    setSites([{ id: d.supplierSiteId, code: d.siteCode, operatingUnitId: d.ouId, isPay: true, isActive: true }]);
    setSupplierNo(d.supplierInvoiceNumber);
    setInvoiceDate(d.invoiceDate);
    setGlDate(d.glDate === d.invoiceDate ? '' : d.glDate);
    setDescription(d.description ?? '');
    setLines(
      d.lines.map(l => ({
        id: l.id,
        poLineId: l.poLineId,
        poDistributionId: l.poDistributionId,
        poLabel: l.poNumber ? `PO ${l.poNumber} / ${l.poLineNumber}` : null,
        description: l.description,
        quantity: l.quantity,
        unitPrice: l.unitPrice,
        amount: l.poLineId ? null : isMemo(d.type) ? Math.abs(l.amount) : l.amount,
        taxCode: l.taxCode,
        whtCode: l.whtCode,
        accountId: l.distributionAccountId,
        accountCode: l.accountCode,
        matchBasis: l.matchBasis,
        taxAmount: l.taxAmount,
        whtAmount: l.whtAmount,
      })),
    );
    setDirty(false);
  };

  const load = async invId => {
    setId(invId);
    try {
      fill(await http.get('/api/ap/invoices/' + invId));
    } catch (e) {
      setError(errorText(e));
    }
  };

  useEffect(() => {
    const get = (url, set) => http.get(url).then(set).catch(() => undefined);
    get('/api/org/operating-units', setOus);
    get('/api/org/currencies', v => setCurrencies(v.map(c => c.code)));
    get('/api/po/payment-terms', setTerms);
    get('/api/tax/codes', v => {
      const vat = v.filter(x => x.taxType === 'Vat').map(x => x.code);
      if (vat.length) setVatCodes(vat);
      setWhtCodes(v.filter(x => x.taxType === 'Wht').map(x => x.code));
    });
  }, []);

  useEffect(() => {
    if (routeId) {
      load(+routeId);
    } else {
      setId(null);
      setInv(null);
      setLines([emptyLine()]);
      setDirty(true);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [routeId]);

  const preview = l => previewLine(type, l.poLineId ? l.quantity : null, l.poLineId ? (l.unitPrice ?? 0) : null, l.amount);

  const patch = (i, p) => {
    setLines(a => a.map((x, n) => (n === i ? { ...x, ...p } : x)));
    setDirty(true);
  };
  const add = () => {
    setLines(a => [...a, emptyLine()]);
    setDirty(true);
  };
  const remove = i => {
    setLines(a => a.filter((_, n) => n !== i));
    setDirty(true);
  };

  const setSupplier = async (v, targetOuId = ouId) => {
    const s = v && typeof v === 'object' ? v : null;
    setSupplierState(s);
    setSites([]);
    if (!s) {
      setSiteId(null);
      return;
    }
    setDirty(true);
    try {
      const d = await http.get('/api/po/suppliers/' + s.id);
      const ok = d.sites.filter(x => x.isActive && x.isPay && x.operatingUnitId === targetOuId);
      setSites(ok);
      setSiteId(prev => (ok.some(x => x.id === prev) ? prev : (ok[0]?.id ?? null)));
      setSupplierTermId(d.supplier.paymentTermId);
      if (!id) setCurrency(prev => prev ?? d.supplier.currency);
    } catch (e) {
      setError(errorText(e));
    }
  };

  const setOu = nextOuId => {
    setOuId(nextOuId);
    setSupplier(supplier, nextOuId);
    setDirty(true);
  };

  const search = async q => {
    try {
      const r = await http.get('/api/po/suppliers', { params: { q, status: 'Active', take: '15' } });
      setFound(r.rows.map(s => ({ ...s, label: `${s.number} - ${s.name}` })));
    } catch {
      setFound([]);
    }
  };

  // ---- match to PO
  const loadCandidates = async () => {
    try {
      setCandidates(
        await http.get('/api/ap/invoices/match-candidates', {
          params: { supplierId: supplier.id, poNumber: poNumber.trim() },
        }),
      );
    } catch (e) {
      setCandidates([]);
      toast.add({ severity: 'error', summary: 'Could not load purchase orders', detail: errorText(e) });
    }
  };
  const openMatch = () => {
    setPicks({});
    setMatchOpen(true);
    loadCandidates();
  };
  const setPick = (poLineId, v) => setPicks(m => ({ ...m, [poLineId]: v }));
  const setApply = (prepayId, v) => setApplies(m => ({ ...m, [prepayId]: v }));
  const qtyFor = c => (c.poLineId in picks ? picks[c.poLineId] : c.availableQuantity);
  const addMatched = c => {
    setLines(a => [
      ...a.filter(l => l.description || l.amount || l.poLineId),
      {
        poLineId: c.poLineId,
        poDistributionId: c.poDistributionId,
        poLabel: `PO ${c.poNumber} / ${c.lineNumber}`,
        description: c.description,
        quantity: qtyFor(c),
        unitPrice: c.unitPrice,
        amount: null,
        taxCode: c.taxCode ?? 'VAT15',
        whtCode: null,
        accountId: null,
        accountCode: null,
        matchBasis: c.matchBasis,
        taxAmount: 0,
        whtAmount: 0,
      },
    ]);
    setDirty(true);
    toast.add({ severity: 'success', summary: `Added ${c.poNumber} / ${c.lineNumber}` });
  };

  // ---- prepayments
  const openPrepay = async () => {
    setApplies({});
    setPrepayOpen(true);
    try {
      const r = await http.get('/api/ap/invoices', {
        params: { supplierId: inv.supplierId, ouId: inv.ouId, status: 'Validated', pageSize: '100' },
      });
      setPrepayments(r.rows.filter(x => x.type === 'Prepayment' && x.openBalance <= 0 && x.amount - x.prepaymentApplied > 0));
    } catch (e) {
      setPrepayments([]);
      toast.add({ severity: 'error', summary: 'Could not load prepayments', detail: errorText(e) });
    }
  };
  const applyFor = p => (p.id in applies ? applies[p.id] : Math.min(p.amount - p.prepaymentApplied, inv?.openBalance ?? 0));
  const apply = async p => {
    setError('');
    try {
      const d = await http.post(`/api/ap/invoices/${id}/apply-prepayment`, { prepaymentId: p.id, amount: applyFor(p) });
      fill(d);
      setPrepayOpen(false);
      toast.add({ severity: 'success', summary: 'Prepayment applied' });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not apply the prepayment', detail: errorText(e) });
    }
  };
  const unapply = async appId => {
    try {
      fill(await http.delete(`/api/ap/invoices/${id}/apply-prepayment/${appId}`));
      toast.add({ severity: 'success', summary: 'Prepayment unapplied' });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not unapply', detail: errorText(e) });
    }
  };

  // ---- save / workflow
  const body = () => ({
    operatingUnitId: ouId,
    type,
    supplierId: supplier?.id,
    supplierSiteId: siteId,
    supplierInvoiceNumber: supplierNo.trim(),
    invoiceDate,
    glDate: glDate || null,
    currency: id ? inv?.currency : currency,
    paymentTermId,
    description: description || null,
    lines: lines.map(l =>
      l.poLineId
        ? { type: 'Item', description: l.description || null, quantity: l.quantity, unitPrice: l.unitPrice, taxCode: l.taxCode, poLineId: l.poLineId, poDistributionId: l.poDistributionId }
        : { type: 'Item', description: l.description, amount: l.amount, taxCode: l.taxCode, whtCode: l.whtCode, distributionAccountId: type === 'Prepayment' ? null : l.accountId },
    ),
  });

  const save = async () => {
    setError('');
    if (!ouId || !supplier || !siteId) {
      setError('Choose operating unit, supplier and site.');
      return;
    }
    if (!supplierNo.trim()) {
      setError('Enter the supplier invoice number.');
      return;
    }
    setBusy(true);
    try {
      const url = '/api/ap/invoices' + (id ? '/' + id : '');
      const created = !id;
      const d = await (id ? http.put(url, body()) : http.post(url, body()));
      fill(d);
      toast.add({ severity: 'success', summary: 'Saved ' + d.number });
      if (created) navigate('/ap/invoices/' + d.id, { replace: true });
    } catch (e) {
      setError(errorText(e));
    }
    setBusy(false);
  };

  const run = async action => {
    setError('');
    setBusy(true);
    try {
      const d = await http.post(`/api/ap/invoices/${id}/${action}`, null);
      fill(d);
      toast.add({
        severity: d.hasOpenHolds ? 'warn' : 'success',
        summary: `${d.number}: ${d.status}${d.hasOpenHolds ? ' with open holds' : ''}`,
      });
      if (d.hasOpenHolds) setTab('holds');
    } catch (e) {
      setError(errorText(e));
    }
    setBusy(false);
  };

  const ask = (kind, holdId = 0) => {
    setAskKind(kind);
    setAskId(holdId);
    setReason('');
    setAskOpen(true);
  };

  const confirmAsk = async () => {
    const trimmed = reason.trim();
    setBusy(true);
    setError('');
    try {
      if (askKind === 'release') {
        await http.post(`/api/ap/holds/${askId}/release`, { reason: trimmed });
        fill(await http.get('/api/ap/invoices/' + id));
      } else {
        fill(await http.post(`/api/ap/invoices/${id}/${askKind === 'cancel' ? 'cancel' : 'holds'}`, { reason: trimmed }));
      }
      setAskOpen(false);
      toast.add({
        severity: 'success',
        summary: askKind === 'cancel' ? 'Invoice cancelled' : askKind === 'hold' ? 'Hold placed' : 'Hold released',
      });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Action failed', detail: errorText(e) });
    }
    setBusy(false);
  };

  const due = dueDate();

  return (
    <div className="p-ap-invoices-detail">
      <style>{`
        .p-ap-invoices-detail .lines { overflow-x: auto; }
        .p-ap-invoices-detail table.ui-table td { vertical-align: top; }
        .p-ap-invoices-detail .min-desc { min-width: 12rem; }
        .p-ap-invoices-detail .min-num { min-width: 7rem; }
        .p-ap-invoices-detail .min-acc { min-width: 12rem; }
        .p-ap-invoices-detail .totals { margin-inline-start: auto; width: 20rem; max-width: 100%; }
        .p-ap-invoices-detail .totals div { display: flex; justify-content: space-between; padding: .2rem 0; }
        .p-ap-invoices-detail .totals .grand { border-top: 1px solid var(--ui-border); font-weight: 700; }
        .p-ap-invoices-detail .bar { display: flex; flex-wrap: wrap; gap: .5rem; margin-top: 1rem; }
        .p-ap-invoices-detail .muted { color: var(--ui-text-muted); font-size: .8rem; }
        .p-ap-invoices-detail ul.plain { margin: 0; padding-inline-start: 1.1rem; }
      `}</style>
      <PageHeader
        title={id ? `Invoice ${inv?.number ?? ''}` : 'New supplier invoice'}
        subtitle={inv ? `${inv.supplierName} · ${inv.supplierInvoiceNumber}` : ''}
      >
        {inv && (
          <>
            <UiTag value={inv.status} severity={apSeverity(inv.status)} />
            {inv.hasOpenHolds && <UiTag value="On hold" severity="danger" />}
            {inv.approvalStatus !== 'NotRequired' && <UiTag value={`Approval ${inv.approvalStatus}`} severity={apSeverity(inv.approvalStatus)} />}
            {inv.paymentStatus !== 'Unpaid' && <UiTag value={inv.paymentStatus} severity={apSeverity(inv.paymentStatus)} />}
            {inv.payable && <UiTag value="Payable" severity="info" />}
          </>
        )}
      </PageHeader>

      {error && <UiMessage severity="error">{error}</UiMessage>}
      {inv?.status === 'Validated' && editable && (
        <UiMessage severity="info">
          Saving changes takes this validated invoice back to draft (its journal is reversed); validate it again afterwards.
        </UiMessage>
      )}

      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="ap-ou">Operating unit</label>
            <UiSelect
              inputId="ap-ou"
              options={ous}
              optionLabel="code"
              optionValue="id"
              value={ouId}
              onChange={setOu}
              disabled={!!id}
              ariaLabel="Operating unit"
            />
          </div>
          <div className="field">
            <label htmlFor="ap-type">Type</label>
            <UiSelect
              inputId="ap-type"
              options={AP_TYPES}
              value={type}
              onChange={v => {
                setType(v);
                setDirty(true);
              }}
              disabled={!!id}
              ariaLabel="Invoice type"
            />
          </div>
          <div className="field">
            <label htmlFor="ap-sup">Supplier</label>
            <UiAutocomplete
              inputId="ap-sup"
              value={supplier}
              onChange={v => setSupplier(v)}
              suggestions={found}
              optionLabel="label"
              forceSelection
              completeMethod={search}
              disabled={!!id || !editable}
              placeholder="Search supplier"
              ariaLabel="Supplier"
            />
          </div>
          <div className="field">
            <label htmlFor="ap-site">Site</label>
            <UiSelect
              inputId="ap-site"
              options={sites}
              optionLabel="code"
              optionValue="id"
              value={siteId}
              onChange={setSiteId}
              disabled={!!id || !editable}
              ariaLabel="Supplier site"
            />
          </div>
          <div className="field">
            <label htmlFor="ap-no">Supplier invoice number</label>
            <input
              id="ap-no"
              className="ui-input"
              value={supplierNo}
              onChange={e => {
                setSupplierNo(e.target.value);
                setDirty(true);
              }}
              maxLength={50}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="ap-date">Invoice date</label>
            <input
              id="ap-date"
              className="ui-input"
              type="date"
              value={invoiceDate}
              onChange={e => {
                setInvoiceDate(e.target.value);
                setDirty(true);
              }}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="ap-gl">GL date</label>
            <input
              id="ap-gl"
              className="ui-input"
              type="date"
              value={glDate}
              onChange={e => {
                setGlDate(e.target.value);
                setDirty(true);
              }}
              disabled={!editable}
            />
            <small className="hint">Empty = invoice date</small>
          </div>
          <div className="field">
            <label htmlFor="ap-cur">Currency</label>
            <UiSelect
              inputId="ap-cur"
              options={currencies}
              value={currency}
              onChange={v => {
                setCurrency(v);
                setDirty(true);
              }}
              disabled={!!id || !editable}
              placeholder="Supplier currency"
              showClear
              ariaLabel="Currency"
            />
            {inv ? (
              inv.currency !== inv.functionalCurrency ? (
                <small className="hint">
                  Rate {fmtNumber(inv.rate, '1.2-6')} to {inv.functionalCurrency}
                </small>
              ) : null
            ) : (
              <small className="hint">Corporate rate on the GL date when foreign</small>
            )}
          </div>
          <div className="field">
            <label htmlFor="ap-terms">Payment terms</label>
            <UiSelect
              inputId="ap-terms"
              options={terms}
              optionLabel="name"
              optionValue="id"
              value={paymentTermId}
              onChange={v => {
                setPaymentTermId(v);
                setDirty(true);
              }}
              disabled={!editable}
              showClear
              placeholder="Supplier default"
              ariaLabel="Payment terms"
            />
            <small className="hint">
              Due {due ?? 'on invoice date'}
              {inv?.discountDate && (
                <span>
                  {' '}
                  · discount {fmtNumber(inv.discountAmount, '1.2-2')} by {inv.discountDate}
                </span>
              )}
            </small>
          </div>
          <div className="field span-all">
            <label htmlFor="ap-desc">Description</label>
            <input
              id="ap-desc"
              className="ui-input"
              value={description}
              onChange={e => {
                setDescription(e.target.value);
                setDirty(true);
              }}
              maxLength={500}
              disabled={!editable}
            />
          </div>
        </div>
      </div>

      <UiTabs value={tab} onValueChange={setTab}>
        <UiTab value="lines" label="Lines">
          <div className="lines">
            <div className="ui-table-wrap">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>#</th>
                    <th>Description</th>
                    <th className="num">Qty</th>
                    <th className="num">Unit price</th>
                    <th className="num">Amount</th>
                    <th>GL account</th>
                    <th>Tax code</th>
                    <th>WHT code</th>
                    <th className="num">VAT</th>
                    {id && <th>Match</th>}
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {lines.length === 0 ? (
                    <tr>
                      <td colSpan={11} className="muted">
                        Add a line or match to a purchase order.
                      </td>
                    </tr>
                  ) : (
                    lines.map((l, i) => (
                      <tr key={i}>
                        <td>{i + 1}</td>
                        <td className="min-desc">
                          <input
                            className="ui-input"
                            value={l.description}
                            onChange={e => patch(i, { description: e.target.value })}
                            disabled={!editable}
                            aria-label="Line description"
                            maxLength={500}
                          />
                          {l.poLabel && <span className="muted">{l.poLabel}</span>}
                        </td>
                        {l.poLineId ? (
                          <>
                            <td className="num min-num">
                              <UiNumber
                                value={l.quantity}
                                onChange={v => patch(i, { quantity: v })}
                                min={0}
                                maxFractionDigits={4}
                                disabled={!editable}
                                ariaLabel="Quantity"
                              />
                            </td>
                            <td className="num min-num">
                              <UiNumber
                                value={l.unitPrice}
                                onChange={v => patch(i, { unitPrice: v })}
                                min={0}
                                maxFractionDigits={6}
                                disabled={!editable}
                                ariaLabel="Unit price"
                              />
                            </td>
                            <td className="num">{fmtNumber(preview(l).amount, '1.2-2')}</td>
                            <td>{l.accountCode ?? 'PO accrual / charge'}</td>
                          </>
                        ) : (
                          <>
                            <td></td>
                            <td></td>
                            <td className="num min-num">
                              <UiNumber
                                value={l.amount}
                                onChange={v => patch(i, { amount: v })}
                                maxFractionDigits={2}
                                disabled={!editable}
                                ariaLabel="Amount"
                              />
                            </td>
                            <td className="min-acc">
                              {type === 'Prepayment' ? (
                                <span className="muted">Prepayment account</span>
                              ) : (
                                <ApAccountPicker
                                  ouId={ouId}
                                  ariaLabel={`GL account line ${i + 1}`}
                                  code={l.accountCode}
                                  value={l.accountId}
                                  onChange={v => patch(i, { accountId: v })}
                                />
                              )}
                            </td>
                          </>
                        )}
                        <td>
                          <UiSelect
                            options={vatCodes}
                            value={l.taxCode}
                            onChange={v => patch(i, { taxCode: v })}
                            showClear
                            placeholder={l.poLineId ? 'PO default' : 'Tax code'}
                            disabled={!editable}
                            ariaLabel="Tax code"
                          />
                        </td>
                        <td>
                          {!l.poLineId && (
                            <UiSelect
                              options={whtCodes}
                              value={l.whtCode}
                              onChange={v => patch(i, { whtCode: v })}
                              showClear
                              placeholder="None"
                              disabled={!editable}
                              ariaLabel="WHT code"
                            />
                          )}
                        </td>
                        <td className="num">{fmtNumber(l.id && !dirty ? l.taxAmount : preview(l).tax, '1.2-2')}</td>
                        {id && <td>{l.poLineId && <UiTag value={l.matchBasis} severity="info" />}</td>}
                        <td className="actions">
                          {editable && <UiButton icon="trash" text severity="danger" ariaLabel="Remove line" onClick={() => remove(i)} />}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
          {editable && (
            <div className="bar mt-2">
              <UiButton icon="plus" label="Add line" size="small" outlined onClick={add} />
              {type !== 'Prepayment' && <UiButton icon="search" label="Match to PO" size="small" outlined disabled={!supplier} onClick={openMatch} />}
            </div>
          )}
          <div className="totals">
            <div>
              <span>Subtotal</span>
              <span>{fmtNumber(totals.sub, '1.2-2')}</span>
            </div>
            <div>
              <span>VAT</span>
              <span>{fmtNumber(totals.tax, '1.2-2')}</span>
            </div>
            <div className="grand">
              <span>Total {inv?.currency ?? currency ?? ''}</span>
              <span>{fmtNumber(totals.sub + totals.tax, '1.2-2')}</span>
            </div>
            {inv && (
              <>
                {inv.whtAmount ? (
                  <div className="muted">
                    <span>WHT withheld at payment</span>
                    <span>{fmtNumber(inv.whtAmount, '1.2-2')}</span>
                  </div>
                ) : null}
                {inv.prepaymentApplied && inv.type !== 'Prepayment' ? (
                  <div className="muted">
                    <span>Prepayment applied</span>
                    <span>{fmtNumber(inv.prepaymentApplied, '1.2-2')}</span>
                  </div>
                ) : null}
                <div className="muted">
                  <span>Open balance</span>
                  <span>{fmtNumber(inv.openBalance, '1.2-2')}</span>
                </div>
                <div className="muted">
                  <span>Total {inv.functionalCurrency}</span>
                  <span>{fmtNumber(inv.functionalTotal, '1.2-2')}</span>
                </div>
              </>
            )}
          </div>
        </UiTab>

        {id && (
          <>
            <UiTab value="holds" label={`Holds${openHolds ? ` (${openHolds})` : ''}`}>
              <div className="ui-table-wrap">
                <table className="ui-table">
                  <thead>
                    <tr>
                      <th>Hold</th>
                      <th>Reason</th>
                      <th>Status</th>
                      <th>Released</th>
                      <th className="actions"></th>
                    </tr>
                  </thead>
                  <tbody>
                    {(inv?.holds ?? []).length === 0 ? (
                      <tr>
                        <td colSpan={5} className="muted">
                          No holds.
                        </td>
                      </tr>
                    ) : (
                      inv.holds.map(h => (
                        <tr key={h.id}>
                          <td>
                            <UiTag value={h.holdCode} severity={h.status === 'Open' ? 'danger' : 'success'} />
                          </td>
                          <td>{label(h.reason)}</td>
                          <td>{label(h.status)}</td>
                          <td>
                            {h.releasedAt && (
                              <>
                                {h.releasedAt.slice(0, 10)} · {h.releasedBy ?? 'system'}: {label(h.releaseReason)}
                              </>
                            )}
                          </td>
                          <td className="actions">
                            {h.status === 'Open' && auth.can('AP.HOLD_RELEASE') && (
                              <UiButton label="Release" size="small" outlined onClick={() => ask('release', h.id)} />
                            )}
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </UiTab>

            <UiTab value="payments" label="Payments">
              <div className="ui-table-wrap">
                <table className="ui-table">
                  <thead>
                    <tr>
                      <th>Payment</th>
                      <th>Date</th>
                      <th>Method</th>
                      <th>Status</th>
                      <th className="num">Paid</th>
                      <th className="num">WHT</th>
                      <th className="num">Discount</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(inv?.payments ?? []).length === 0 ? (
                      <tr>
                        <td colSpan={7} className="muted">
                          No payments yet.
                        </td>
                      </tr>
                    ) : (
                      inv.payments.map(p => (
                        <tr key={p.paymentId}>
                          <td>{p.number}</td>
                          <td>{p.paymentDate}</td>
                          <td>{label(p.method)}</td>
                          <td>{label(p.status)}</td>
                          <td className="num">{fmtNumber(p.amountPaid, '1.2-2')}</td>
                          <td className="num">{fmtNumber(p.whtWithheld, '1.2-2')}</td>
                          <td className="num">{fmtNumber(p.discountTaken, '1.2-2')}</td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </UiTab>

            <UiTab value="accounting" label="Accounting">
              {inv?.glJournalId ? (
                <p>
                  Journal <b>{inv.journalNumber}</b>{' '}
                  <UiButton label="Open journal" size="small" outlined onClick={() => navigate('/gl/journals/' + inv.glJournalId)} />
                </p>
              ) : (
                <p className="muted">Not accounted yet. Validate the invoice to post it to the general ledger.</p>
              )}
              <h3 className="card-title mt-4">Prepayment applications</h3>
              <div className="ui-table-wrap">
                <table className="ui-table">
                  <thead>
                    <tr>
                      <th>Prepayment</th>
                      <th>Invoice</th>
                      <th className="num">Amount</th>
                      <th>GL date</th>
                      <th>Journal</th>
                      <th className="actions"></th>
                    </tr>
                  </thead>
                  <tbody>
                    {(inv?.prepaymentApplications ?? []).length === 0 ? (
                      <tr>
                        <td colSpan={6} className="muted">
                          No prepayment applied.
                        </td>
                      </tr>
                    ) : (
                      inv.prepaymentApplications.map(a => (
                        <tr key={a.id}>
                          <td>{a.prepaymentNumber}</td>
                          <td>{a.invoiceNumber}</td>
                          <td className="num">{fmtNumber(a.amount, '1.2-2')}</td>
                          <td>{a.glDate}</td>
                          <td>
                            {a.glJournalId && (
                              <UiButton label="Open" size="small" text onClick={() => navigate('/gl/journals/' + a.glJournalId)} />
                            )}
                          </td>
                          <td className="actions">
                            {a.invoiceId === id && auth.can('AP.INVOICE_ENTER') && (
                              <UiButton label="Unapply" size="small" outlined severity="danger" onClick={() => unapply(a.id)} />
                            )}
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </UiTab>

            <UiTab value="files" label="Attachments">
              <Attachments entityType="AP_INVOICE" entityId={id} />
            </UiTab>

            <UiTab value="history" label="Approval history">
              {(inv?.history ?? []).length === 0 ? (
                <p className="muted">No approval workflow has run for this invoice.</p>
              ) : (
                inv.history.map(h => (
                  <div key={h.instanceId}>
                    <p>
                      <b>{label(h.status)}</b> · {fmtNumber(h.amount, '1.2-2')} · submitted by {h.submittedBy}
                    </p>
                    <ul className="plain">
                      {h.steps.map(s => (
                        <li key={s.seq}>
                          {s.seq}. {s.approver}: {label(s.status)}
                          {s.comment ? ` (${s.comment})` : ''}
                        </li>
                      ))}
                    </ul>
                  </div>
                ))
              )}
            </UiTab>
          </>
        )}
      </UiTabs>

      {auth.can('AP.INVOICE_ENTER') && (
        <div className="bar">
          {editable && <UiButton label="Save" icon="save" loading={busy} onClick={save} />}
          {id && inv?.status !== 'Cancelled' && (
            <UiButton
              label={inv?.status === 'Draft' ? 'Validate' : 'Re-validate'}
              icon="check-circle"
              severity="success"
              loading={busy}
              disabled={dirty || inv?.approvalStatus === 'Pending'}
              onClick={() => run('validate')}
            />
          )}
          {inv?.status === 'Validated' && (inv?.approvalStatus === 'Required' || inv?.approvalStatus === 'Rejected') && (
            <UiButton label="Submit for approval" icon="send" loading={busy} disabled={dirty} onClick={() => run('submit-approval')} />
          )}
          {inv?.status === 'Validated' && inv?.type === 'Standard' && (
            <UiButton label="Apply prepayment" icon="wallet" severity="secondary" outlined onClick={openPrepay} />
          )}
          {id && inv?.status !== 'Cancelled' && (
            <UiButton label="Hold" icon="ban" severity="secondary" outlined onClick={() => ask('hold')} />
          )}
          {id && inv?.status !== 'Cancelled' && (
            <UiButton label="Cancel invoice" icon="ban" severity="danger" outlined onClick={() => ask('cancel')} />
          )}
        </div>
      )}

      <UiDialog
        header="Match to purchase order"
        visible={matchOpen}
        onVisibleChange={setMatchOpen}
        width="min(70rem, 95vw)"
        footer={<UiButton label="Done" onClick={() => setMatchOpen(false)} />}
      >
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="m-po">PO number</label>
            <input
              id="m-po"
              className="ui-input"
              value={poNumber}
              onChange={e => setPoNumber(e.target.value)}
              onKeyDown={e => e.key === 'Enter' && loadCandidates()}
              placeholder="Part of the PO number, empty for all"
            />
          </div>
          <div className="field check">
            <UiButton label="Find" icon="search" severity="secondary" outlined onClick={loadCandidates} />
          </div>
        </div>
        <div className="ui-table-wrap">
          <table className="ui-table">
            <thead>
              <tr>
                <th>PO / line</th>
                <th>Description</th>
                <th className="num">Ordered</th>
                <th className="num">Delivered</th>
                <th className="num">Billed</th>
                <th className="num">PO price</th>
                <th>Receipts</th>
                <th>Basis</th>
                <th className="num">Invoice qty</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {candidates.length === 0 ? (
                <tr>
                  <td colSpan={10} className="muted">
                    No billable purchase order lines for this supplier.
                  </td>
                </tr>
              ) : (
                candidates.map((c, idx) => (
                  <tr key={`${c.poLineId}-${c.poDistributionId ?? idx}`}>
                    <td>
                      {c.poNumber} / {c.lineNumber}
                    </td>
                    <td>{c.description}</td>
                    <td className="num">{fmtNumber(c.ordered, '1.0-4')}</td>
                    <td className="num">{fmtNumber(c.delivered, '1.0-4')}</td>
                    <td className="num">{fmtNumber(c.billed, '1.0-4')}</td>
                    <td className="num">
                      {c.currency} {fmtNumber(c.unitPrice, '1.2-6')}
                    </td>
                    <td>
                      {c.receipts.map((r, rIdx) => (
                        <div key={`${r.number}-${rIdx}`} className="muted">
                          {r.number} · {r.date} · {fmtNumber(r.quantity, '1.0-4')}
                        </div>
                      ))}
                    </td>
                    <td>
                      <UiTag value={c.matchBasis} severity="info" />
                    </td>
                    <td className="num min-num">
                      <UiNumber
                        value={qtyFor(c)}
                        onChange={v => setPick(c.poLineId, v)}
                        min={0}
                        maxFractionDigits={4}
                        ariaLabel="Quantity to invoice"
                      />
                    </td>
                    <td>
                      <UiButton label="Add" size="small" disabled={!qtyFor(c)} onClick={() => addMatched(c)} />
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </UiDialog>

      <UiDialog
        header="Apply prepayment"
        visible={prepayOpen}
        onVisibleChange={setPrepayOpen}
        width="min(40rem, 95vw)"
        footer={<UiButton label="Close" severity="secondary" text onClick={() => setPrepayOpen(false)} />}
      >
        <div className="ui-table-wrap">
          <table className="ui-table">
            <thead>
              <tr>
                <th>Prepayment</th>
                <th className="num">Available</th>
                <th className="num">Apply</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {prepayments.length === 0 ? (
                <tr>
                  <td colSpan={4} className="muted">
                    No fully paid prepayment with a balance for this supplier.
                  </td>
                </tr>
              ) : (
                prepayments.map(p => (
                  <tr key={p.id}>
                    <td>{p.number}</td>
                    <td className="num">
                      {p.currency} {fmtNumber(p.amount - p.prepaymentApplied, '1.2-2')}
                    </td>
                    <td className="num">
                      <UiNumber
                        value={applyFor(p)}
                        onChange={v => setApply(p.id, v)}
                        min={0}
                        maxFractionDigits={2}
                        ariaLabel="Amount to apply"
                      />
                    </td>
                    <td>
                      <UiButton label="Apply" size="small" disabled={!applyFor(p)} onClick={() => apply(p)} />
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </UiDialog>

      <UiDialog
        header={reasonHeader}
        visible={askOpen}
        onVisibleChange={setAskOpen}
        width="min(32rem, 95vw)"
        footer={
          <>
            <UiButton label="Close" severity="secondary" text onClick={() => setAskOpen(false)} />
            <UiButton label="Confirm" loading={busy} disabled={!reason.trim()} onClick={confirmAsk} />
          </>
        }
      >
        <div className="field">
          <label htmlFor="ap-reason">Reason</label>
          <input id="ap-reason" className="ui-input" value={reason} onChange={e => setReason(e.target.value)} maxLength={500} />
        </div>
      </UiDialog>
    </div>
  );
}
