import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { searchItems } from '@/features/inventory/item-tools/shared';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiAutocomplete, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { AR_CLASSES, ZATCA_KINDS, addDays, arSeverity, classLabel, previewLine } from './ar-util';

const LINE_TYPES = ['Item', 'Freight', 'Misc'];

const blankLine = () => ({
  type: 'Item',
  itemId: null,
  item: null,
  description: '',
  quantity: 1,
  uomCode: null,
  unitPrice: null,
  taxCode: null,
  revenueAccountId: null,
});

const today = () => new Date().toISOString().slice(0, 10);

/** Invoice / credit memo / debit memo workbench: header, editable lines while a draft, totals, complete / cancel, credit memo from an invoice, e-invoice status. */
export function TxnDetail() {
  const toast = useToast();
  const { id: paramId } = useParams();
  const navigate = useNavigate();
  const auth = useAuth();
  const id = paramId ? Number(paramId) : null;

  const [txn, setTxn] = useState(null);
  const [lines, setLines] = useState([blankLine()]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [dirty, setDirty] = useState(false);

  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [cls, setCls] = useState('Invoice');
  const [customer, setCustomer] = useState(null);
  const [found, setFound] = useState([]);
  const [sites, setSites] = useState([]);
  const [billToSiteId, setBillToSiteId] = useState(null);
  const [shipToSiteId, setShipToSiteId] = useState(null);
  const [zatcaKind, setZatcaKind] = useState('Standard');
  const [transactionDate, setTransactionDate] = useState(today);
  const [glDate, setGlDate] = useState('');
  const [supplyDate, setSupplyDate] = useState('');
  const [currency, setCurrency] = useState(null);
  const [currencies, setCurrencies] = useState([]);
  const [terms, setTerms] = useState([]);
  const [paymentTermId, setPaymentTermId] = useState(null);
  const [customerTermId, setCustomerTermId] = useState(null);
  const [customerPo, setCustomerPo] = useState('');
  const [description, setDescription] = useState('');
  const [creditReason, setCreditReason] = useState('');
  const [referenceId, setReferenceId] = useState(null);
  const [invoices, setInvoices] = useState([]);
  const [vatCodes, setVatCodes] = useState(['VAT15', 'VAT0', 'EXEMPT']);
  const [customerTax, setCustomerTax] = useState(null);
  const [itemsFound, setItemsFound] = useState([]);

  const [creditOpen, setCreditOpen] = useState(false);
  const [creditRows, setCreditRows] = useState([]);
  const [cmReason, setCmReason] = useState('');
  const [cmDate, setCmDate] = useState(today);
  const [dlgError, setDlgError] = useState('');

  const billSites = useMemo(() => sites.filter(s => s.isBillTo), [sites]);
  const shipSites = useMemo(() => sites.filter(s => s.isShipTo), [sites]);
  const editable = useMemo(() => (!id || txn?.status === 'Draft') && auth.can('AR.TXN_ENTER'), [id, txn, auth]);

  const amountOf = useCallback(
    l => {
      if (l.id && !dirty && l.amount !== undefined) return { amount: l.amount, tax: l.taxAmount ?? 0 };
      return previewLine(cls, l.quantity, l.unitPrice, l.taxCode, customerTax);
    },
    [cls, customerTax, dirty],
  );

  const totals = useMemo(
    () =>
      lines.reduce(
        (t, l) => {
          const p = amountOf(l);
          return { sub: t.sub + p.amount, tax: t.tax + p.tax };
        },
        { sub: 0, tax: 0 },
      ),
    [lines, amountOf],
  );

  const dueDate = useMemo(() => {
    const term = terms.find(t => t.id === (paymentTermId ?? customerTermId));
    return term && transactionDate ? addDays(transactionDate, term.dueDays) : null;
  }, [terms, paymentTermId, customerTermId, transactionDate]);

  const loadSites = useCallback(async (cust, ou, pickDefaults = true) => {
    if (!cust) return;
    const params = ou ? { ouId: String(ou) } : {};
    const list = await http.get(`/api/ar/customers/${cust.id}/sites/options`, { params });
    setSites(list);
    if (pickDefaults) {
      const bills = list.filter(s => s.isBillTo);
      setBillToSiteId((bills.find(s => s.isPrimary) ?? bills[0])?.id ?? null);
      setShipToSiteId(null);
    }
  }, []);

  const applyCustomer = useCallback(
    async (v, ou, keepDefaults = false) => {
      const c = v && typeof v === 'object' ? v : null;
      setCustomer(c);
      if (!keepDefaults) setDirty(true);
      setSites([]);
      setInvoices([]);
      if (!keepDefaults) setReferenceId(null);
      if (!c) return;
      try {
        const d = await http.get('/api/ar/customers/' + c.id);
        setCustomerTermId(d.customer.paymentTermId);
        setCustomerTax(d.customer.defaultTaxCode);
        if (!keepDefaults) {
          setCurrency(d.customer.currency);
          setZatcaKind(d.customer.invoiceKind);
        }
        await loadSites(c, ou, !keepDefaults);
        const inv = await http.get('/api/ar/transactions', {
          params: { customerId: String(c.id), class: 'Invoice', status: 'Complete', pageSize: '100' },
        });
        setInvoices(inv.rows.map(r => ({ id: r.id, label: `${r.number} (${r.currency} ${r.amount.toFixed(2)})` })));
      } catch (e) {
        setError(errorText(e));
      }
    },
    [loadSites],
  );

  const load = useCallback(
    async targetId => {
      try {
        const d = await http.get('/api/ar/transactions/' + targetId);
        setTxn(d);
        breadcrumbService.setDetail(d.number);
        setOuId(d.ouId);
        setCls(d.class);
        setZatcaKind(d.zatcaKind);
        setTransactionDate(d.transactionDate);
        setGlDate(d.glDate === d.transactionDate ? '' : d.glDate);
        setSupplyDate(d.supplyDate ?? '');
        setCurrency(d.currency);
        setPaymentTermId(d.paymentTermId);
        setCustomerPo(d.customerPo ?? '');
        setDescription(d.description ?? '');
        setCreditReason(d.creditReason ?? '');
        setReferenceId(d.referenceTransactionId);
        const memoSign = d.class === 'CreditMemo' ? -1 : 1; // stored negative, entered positive
        setLines(
          d.lines.map(l => ({
            id: l.id,
            lineNumber: l.lineNumber,
            type: l.type,
            itemId: l.itemId,
            item: l.itemId ? { id: l.itemId, code: '#' + l.itemId, description: l.description } : null,
            description: l.description,
            quantity: memoSign * l.quantity,
            uomCode: l.uomCode,
            unitPrice: l.unitPrice,
            taxCode: l.taxCode,
            revenueAccountId: l.revenueAccountId,
            amount: l.amount,
            taxAmount: l.taxAmount,
          })),
        );
        setDirty(false);
        await applyCustomer(
          { id: d.customerId, number: d.customerNumber, name: d.customerName, label: `${d.customerNumber} - ${d.customerName}` },
          d.ouId,
          true,
        );
        setBillToSiteId(d.billToSiteId);
        setShipToSiteId(d.shipToSiteId);
        setReferenceId(d.referenceTransactionId);
        setDirty(false);
      } catch (e) {
        setError(errorText(e));
      }
    },
    [applyCustomer],
  );

  useEffect(() => {
    const get = (url, set) => http.get(url).then(set).catch(() => {});
    get('/api/org/operating-units', v => {
      setOus(v);
      if (!paramId && v.length === 1) {
        setOuId(v[0].id);
        setDirty(true);
      }
    });
    get('/api/org/currencies', v => setCurrencies(v.map(c => c.code)));
    get('/api/po/payment-terms', v => setTerms(v));
    get('/api/tax/codes', v => {
      const c = v.filter(x => x.taxType === 'Vat').map(x => x.code);
      if (c.length) setVatCodes(c);
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (id) {
      load(id);
    } else {
      setTxn(null);
      setLines([blankLine()]);
      setError('');
      setDirty(false);
      setCls('Invoice');
      setCustomer(null);
      setSites([]);
      setBillToSiteId(null);
      setShipToSiteId(null);
      setZatcaKind('Standard');
      setTransactionDate(today());
      setGlDate('');
      setSupplyDate('');
      setCurrency(null);
      setPaymentTermId(null);
      setCustomerTermId(null);
      setCustomerPo('');
      setDescription('');
      setCreditReason('');
      setReferenceId(null);
      setInvoices([]);
      setCustomerTax(null);
      breadcrumbService.setDetail(null);
    }
  }, [id, load]);

  const patch = (i, p) => {
    setLines(a => a.map((x, n) => (n === i ? { ...x, ...p } : x)));
    setDirty(true);
  };
  const add = () => {
    setLines(a => [...a, blankLine()]);
    setDirty(true);
  };
  const remove = i => {
    setLines(a => a.filter((_, n) => n !== i));
    setDirty(true);
  };

  const searchItem = async q => {
    try {
      setItemsFound(await searchItems(q));
    } catch {
      setItemsFound([]);
    }
  };

  const pickItem = (i, v) => {
    const item = v && typeof v === 'object' ? v : null;
    setLines(a =>
      a.map((cur, n) =>
        n === i
          ? { ...cur, item, itemId: item?.id ?? null, description: item && !cur.description ? item.description : cur.description }
          : cur,
      ),
    );
    setDirty(true);
  };

  const setOu = nextOuId => {
    setOuId(nextOuId);
    setDirty(true);
    if (customer) loadSites(customer, nextOuId);
  };

  const search = async q => {
    try {
      const r = await http.get('/api/ar/customers/options', { params: { q, take: '15' } });
      setFound(r.map(c => ({ ...c, label: `${c.number} - ${c.name}` })));
    } catch {
      setFound([]);
    }
  };

  const body = () => ({
    class: cls,
    operatingUnitId: ouId,
    customerId: customer?.id,
    billToSiteId,
    shipToSiteId,
    transactionDate,
    glDate: glDate || null,
    supplyDate: supplyDate || null,
    currency: currency || null,
    paymentTermId,
    zatcaKind,
    referenceTransactionId: cls === 'Invoice' ? null : referenceId,
    creditReason: cls === 'Invoice' ? null : creditReason.trim() || null,
    customerPo: customerPo.trim() || null,
    description: description.trim() || null,
    lines: lines.map(l => ({
      type: l.type,
      itemId: l.itemId,
      description: l.description,
      quantity: l.quantity ?? 0,
      uomCode: l.uomCode,
      unitPrice: l.unitPrice ?? 0,
      taxCode: l.taxCode,
      revenueAccountId: l.revenueAccountId,
    })),
  });

  const save = async () => {
    if (!ouId || !customer) {
      setError('Choose the operating unit and the customer.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      const d = await (id ? http.put('/api/ar/transactions/' + id, body()) : http.post('/api/ar/transactions', body()));
      toast.add({ severity: 'success', summary: 'Draft saved', detail: d.number });
      if (!id) navigate('/ar/transactions/' + d.id);
      else await load(d.id);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const act = async (path, done) => {
    setBusy(true);
    setError('');
    try {
      const d = await http.post(`/api/ar/transactions/${id}/${path}`, {});
      toast.add({ severity: 'success', summary: done, detail: d.number });
      await load(d.id);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };
  const complete = () => act('complete', 'Transaction completed');
  const cancel = () => act('cancel', 'Draft cancelled');

  const openCredit = () => {
    setCmReason('');
    setCmDate(today());
    setDlgError('');
    setCreditRows(lines.map(l => ({ lineNumber: l.lineNumber, label: `${l.lineNumber}. ${l.description}`, max: l.quantity ?? 0, quantity: l.quantity })));
    setCreditOpen(true);
  };
  const patchCredit = (i, q) => setCreditRows(rows => rows.map((r, n) => (n === i ? { ...r, quantity: q } : r)));

  const createCredit = async () => {
    setBusy(true);
    setDlgError('');
    try {
      const d = await http.post(`/api/ar/transactions/${id}/credit-memo`, {
        reason: cmReason.trim(),
        transactionDate: cmDate,
        lines: creditRows.map(r => ({ lineNumber: r.lineNumber, quantity: r.quantity ?? 0 })),
      });
      setCreditOpen(false);
      toast.add({ severity: 'success', summary: 'Draft credit memo created', detail: d.number });
      navigate('/ar/transactions/' + d.id);
    } catch (e) {
      setDlgError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="p-ar-txn-detail">
      <style>{`
        .p-ar-txn-detail table.ui-table td { vertical-align: top; }
        .p-ar-txn-detail .min-desc { min-width: 12rem; }
        .p-ar-txn-detail .min-num { min-width: 7rem; }
        .p-ar-txn-detail .min-item { min-width: 10rem; }
        .p-ar-txn-detail .totals { margin-inline-start: auto; width: 20rem; max-width: 100%; }
        .p-ar-txn-detail .totals div { display: flex; justify-content: space-between; padding: .2rem 0; }
        .p-ar-txn-detail .totals .grand { border-top: 1px solid var(--ui-border); font-weight: 700; }
        .p-ar-txn-detail .bar { display: flex; flex-wrap: wrap; gap: .5rem; margin-top: 1rem; }
        .p-ar-txn-detail .muted { color: var(--ui-text-muted); font-size: .8rem; }
      `}</style>
      <PageHeader
        title={id ? `${classLabel(cls)} ${txn?.number ?? ''}` : `New ${classLabel(cls).toLowerCase()}`}
        subtitle={txn ? txn.customerName : ''}
      >
        {txn && (
          <>
            <UiTag value={txn.status} severity={arSeverity(txn.status)} />
            {txn.status === 'Complete' && <UiTag value={txn.dueStatus} severity={arSeverity(txn.dueStatus)} />}
            {txn.einvoice && <UiTag value={`E-invoice ${txn.einvoice.status}`} severity={arSeverity(txn.einvoice.status)} />}
          </>
        )}
      </PageHeader>

      {error && <UiMessage severity="error">{error}</UiMessage>}
      {txn?.einvoice?.errors && <UiMessage severity="error">E-invoice errors: {txn.einvoice.errors}</UiMessage>}
      {txn?.status === 'Complete' && (
        <UiMessage severity="info">A completed transaction is never edited. Correct it with a credit memo or a debit memo.</UiMessage>
      )}

      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="tx-ou">Operating unit</label>
            <UiSelect
              inputId="tx-ou"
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
            <label htmlFor="tx-class">Class</label>
            <UiSelect
              inputId="tx-class"
              options={AR_CLASSES}
              optionLabel="label"
              optionValue="value"
              value={cls}
              onChange={setCls}
              disabled={!!id}
              ariaLabel="Class"
            />
          </div>
          <div className="field">
            <label htmlFor="tx-cust">Customer</label>
            <UiAutocomplete
              inputId="tx-cust"
              value={customer}
              onChange={v => applyCustomer(v, ouId)}
              suggestions={found}
              optionLabel="label"
              forceSelection
              completeMethod={search}
              disabled={!!id}
              placeholder="Search customer"
              ariaLabel="Customer"
            />
          </div>
          <div className="field">
            <label htmlFor="tx-bill">Bill-to site</label>
            <UiSelect
              inputId="tx-bill"
              options={billSites}
              optionLabel="code"
              optionValue="id"
              value={billToSiteId}
              onChange={v => {
                setBillToSiteId(v);
                setDirty(true);
              }}
              disabled={!editable}
              placeholder="Customer primary"
              ariaLabel="Bill-to site"
            />
          </div>
          <div className="field">
            <label htmlFor="tx-ship">Ship-to site</label>
            <UiSelect
              inputId="tx-ship"
              options={shipSites}
              optionLabel="code"
              optionValue="id"
              value={shipToSiteId}
              onChange={v => {
                setShipToSiteId(v);
                setDirty(true);
              }}
              showClear
              disabled={!editable}
              placeholder="None"
              ariaLabel="Ship-to site"
            />
          </div>
          <div className="field">
            <label htmlFor="tx-kind">E-invoice kind</label>
            <UiSelect
              inputId="tx-kind"
              options={ZATCA_KINDS}
              optionLabel="label"
              optionValue="value"
              value={zatcaKind}
              onChange={v => {
                setZatcaKind(v);
                setDirty(true);
              }}
              disabled={!editable}
              ariaLabel="E-invoice kind"
            />
          </div>
          <div className="field">
            <label htmlFor="tx-date">Transaction date</label>
            <input
              id="tx-date"
              className="ui-input"
              type="date"
              value={transactionDate}
              onChange={e => {
                setTransactionDate(e.target.value);
                setDirty(true);
              }}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="tx-gl">GL date</label>
            <input
              id="tx-gl"
              className="ui-input"
              type="date"
              value={glDate}
              onChange={e => {
                setGlDate(e.target.value);
                setDirty(true);
              }}
              disabled={!editable}
            />
            <small className="hint">Empty = transaction date. Must be in an open AR period.</small>
          </div>
          <div className="field">
            <label htmlFor="tx-supply">Supply date</label>
            <input
              id="tx-supply"
              className="ui-input"
              type="date"
              value={supplyDate}
              onChange={e => {
                setSupplyDate(e.target.value);
                setDirty(true);
              }}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="tx-cur">Currency</label>
            <UiSelect
              inputId="tx-cur"
              options={currencies}
              value={currency}
              onChange={v => {
                setCurrency(v);
                setDirty(true);
              }}
              disabled={!!id || !editable}
              showClear
              placeholder="Customer currency"
              ariaLabel="Currency"
            />
            {txn && txn.rate !== 1 && <small className="hint">Rate {fmtNumber(txn.rate, '1.2-6')}</small>}
          </div>
          <div className="field">
            <label htmlFor="tx-term">Payment term</label>
            <UiSelect
              inputId="tx-term"
              options={terms}
              optionLabel="name"
              optionValue="id"
              value={paymentTermId}
              onChange={v => {
                setPaymentTermId(v);
                setDirty(true);
              }}
              showClear
              disabled={!editable}
              placeholder="Customer default"
              ariaLabel="Payment term"
            />
            <small className="hint">Due {dueDate ?? 'on the transaction date'}</small>
          </div>
          <div className="field">
            <label htmlFor="tx-po">Customer PO</label>
            <input
              id="tx-po"
              className="ui-input"
              maxLength={50}
              value={customerPo}
              onChange={e => {
                setCustomerPo(e.target.value);
                setDirty(true);
              }}
              disabled={!editable}
            />
          </div>
          {cls !== 'Invoice' && (
            <>
              <div className="field">
                <label htmlFor="tx-ref">Reference invoice</label>
                <UiSelect
                  inputId="tx-ref"
                  options={invoices}
                  optionLabel="label"
                  optionValue="id"
                  value={referenceId}
                  onChange={v => {
                    setReferenceId(v);
                    setDirty(true);
                  }}
                  showClear
                  disabled={!editable}
                  placeholder="None"
                  ariaLabel="Reference invoice"
                />
              </div>
              <div className="field span-2">
                <label htmlFor="tx-reason">
                  Reason<span className="req">*</span>
                </label>
                <input
                  id="tx-reason"
                  className="ui-input"
                  maxLength={500}
                  value={creditReason}
                  onChange={e => {
                    setCreditReason(e.target.value);
                    setDirty(true);
                  }}
                  disabled={!editable}
                />
              </div>
            </>
          )}
          <div className="field span-all">
            <label htmlFor="tx-desc">Description</label>
            <input
              id="tx-desc"
              className="ui-input"
              maxLength={500}
              value={description}
              onChange={e => {
                setDescription(e.target.value);
                setDirty(true);
              }}
              disabled={!editable}
            />
          </div>
        </div>
      </div>

      <div className="surface-card mt-4">
        <h3 className="card-title">Lines</h3>
        <UiTableWrap maxHeight="none">
          <table className="ui-table">
            <thead>
              <tr>
                <th>#</th>
                <th>Type</th>
                <th>Item</th>
                <th>Description</th>
                <th className="num">Qty</th>
                <th className="num">Unit price</th>
                <th>Tax code</th>
                <th className="num">Amount</th>
                <th className="num">VAT</th>
                <th className="actions"></th>
              </tr>
            </thead>
            <tbody>
              {lines.length === 0 ? (
                <tr>
                  <td colSpan={10} className="muted">
                    Add a line.
                  </td>
                </tr>
              ) : (
                lines.map((l, i) => {
                  const amt = amountOf(l);
                  return (
                    <tr key={i}>
                      <td>{i + 1}</td>
                      <td>
                        <UiSelect
                          options={LINE_TYPES}
                          value={l.type}
                          onChange={v => patch(i, { type: v })}
                          disabled={!editable}
                          ariaLabel="Line type"
                        />
                      </td>
                      <td className="min-item">
                        <UiAutocomplete
                          value={l.item}
                          onChange={v => pickItem(i, v)}
                          suggestions={itemsFound}
                          optionLabel="code"
                          forceSelection
                          completeMethod={searchItem}
                          disabled={!editable}
                          placeholder="Optional"
                          ariaLabel={`Item line ${i + 1}`}
                        />
                      </td>
                      <td className="min-desc">
                        <input
                          className="ui-input"
                          value={l.description}
                          onChange={e => patch(i, { description: e.target.value })}
                          disabled={!editable}
                          aria-label="Line description"
                          maxLength={500}
                        />
                      </td>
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
                      <td>
                        <UiSelect
                          options={vatCodes}
                          value={l.taxCode}
                          onChange={v => patch(i, { taxCode: v })}
                          showClear
                          placeholder="Default"
                          disabled={!editable}
                          ariaLabel="Tax code"
                        />
                      </td>
                      <td className="num">{fmtNumber(amt.amount, '1.2-2')}</td>
                      <td className="num">{fmtNumber(amt.tax, '1.2-2')}</td>
                      <td className="actions">
                        {editable && (
                          <UiButton icon="trash" text severity="danger" ariaLabel="Remove line" onClick={() => remove(i)} />
                        )}
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </UiTableWrap>
        {editable && (
          <div className="bar">
            <UiButton icon="plus" label="Add line" size="small" outlined onClick={add} />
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
            <span>Total {txn?.currency ?? currency ?? ''}</span>
            <span>{fmtNumber(totals.sub + totals.tax, '1.2-2')}</span>
          </div>
          {txn && txn.status === 'Complete' && (
            <>
              <div className="muted">
                <span>Applied</span>
                <span>{fmtNumber(txn.amountApplied, '1.2-2')}</span>
              </div>
              <div className="muted">
                <span>Amount due</span>
                <span>{fmtNumber(txn.amountDue, '1.2-2')}</span>
              </div>
            </>
          )}
        </div>
      </div>

      {auth.can('AR.TXN_ENTER') && (
        <div className="bar">
          {editable && <UiButton label="Save" icon="save" loading={busy} onClick={save} />}
          {txn?.status === 'Draft' && (
            <>
              <UiButton
                label="Complete"
                icon="check-circle"
                severity="success"
                loading={busy}
                disabled={dirty}
                onClick={complete}
              />
              <UiButton label="Cancel draft" icon="ban" severity="danger" outlined loading={busy} onClick={cancel} />
            </>
          )}
          {txn?.status === 'Complete' && txn?.class === 'Invoice' && (
            <UiButton label="Create credit memo" icon="replay" severity="secondary" outlined onClick={openCredit} />
          )}
        </div>
      )}
      {txn?.glJournalId && (
        <p className="muted mt-3">
          Journal {txn.glJournalId}{' '}
          <UiButton label="Open journal" size="small" text onClick={() => navigate('/gl/journals/' + txn.glJournalId)} />
        </p>
      )}

      <UiDialog
        header="Create credit memo"
        visible={creditOpen}
        onVisibleChange={setCreditOpen}
        width="min(46rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setCreditOpen(false)} />
            <UiButton label="Create draft" loading={busy} disabled={!cmReason.trim()} onClick={createCredit} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field span-all">
            <label htmlFor="cm-reason">
              Reason<span className="req">*</span>
            </label>
            <input id="cm-reason" className="ui-input" maxLength={500} value={cmReason} onChange={e => setCmReason(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="cm-date">Credit memo date</label>
            <input id="cm-date" className="ui-input" type="date" value={cmDate} onChange={e => setCmDate(e.target.value)} />
          </div>
        </div>
        <UiTableWrap maxHeight="none">
          <table className="ui-table mt-4">
            <thead>
              <tr>
                <th>Line</th>
                <th className="num">Invoiced</th>
                <th className="num">Credit quantity</th>
              </tr>
            </thead>
            <tbody>
              {creditRows.map((r, i) => (
                <tr key={r.lineNumber}>
                  <td>{r.label}</td>
                  <td className="num">{fmtNumber(r.max, '1.0-4')}</td>
                  <td className="num">
                    <UiNumber
                      value={r.quantity}
                      onChange={v => patchCredit(i, v)}
                      min={0}
                      max={r.max}
                      maxFractionDigits={4}
                      ariaLabel="Credit quantity"
                    />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </UiTableWrap>
        {dlgError && <UiMessage severity="error">{dlgError}</UiMessage>}
      </UiDialog>
    </div>
  );
}
