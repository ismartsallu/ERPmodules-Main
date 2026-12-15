import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import {
  EmptyState,
  PageHeader,
  UiAutocomplete,
  UiButton,
  UiDialog,
  UiMessage,
  UiNumber,
  UiSelect,
  UiTab,
  UiTableWrap,
  UiTabs,
  UiTag,
  fmtNumber,
  humanize,
  useToast,
} from '@/components/ui';
import { lineSeverity, orderSeverity, round2, today } from './om-util';

const blank = () => ({
  id: null,
  item: null,
  description: '',
  uomId: null,
  quantity: 1,
  listPrice: 0,
  discountPercent: 0,
  unitPrice: null,
  priceEdited: false,
  taxCode: '',
  taxAmount: 0,
  amount: 0,
  status: 'Draft',
  quantityReserved: 0,
  requestDate: null,
  priceSource: '',
});

/** Quote / sales order entry and detail: header, priced lines, booking with availability and credit result, holds, cancel, convert. */
export function OrderDetail() {
  const { id } = useParams();
  const [searchParams] = useSearchParams();
  const isQuote = searchParams.get('quote') === '1';
  const navigate = useNavigate();
  const auth = useAuth();
  const toast = useToast();

  const [d, setD] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [dlgError, setDlgError] = useState('');
  const [tab, setTab] = useState('lines');
  const [lines, setLines] = useState(() => [blank()]);
  const linesRef = useRef(lines);
  linesRef.current = lines;

  const [fulfil, setFulfil] = useState([]);
  const [avail, setAvail] = useState([]);
  const [credit, setCredit] = useState(null);
  const [history, setHistory] = useState([]);

  const [types, setTypes] = useState([]);
  const [orgs, setOrgs] = useState([]);
  const [priceLists, setPriceLists] = useState([]);
  const [currencies, setCurrencies] = useState([]);
  const [terms, setTerms] = useState([]);
  const [uoms, setUoms] = useState([]);
  const [customer, setCustomerState] = useState(null);
  const [sites, setSites] = useState([]);
  const [found, setFound] = useState([]);
  const [items, setItems] = useState([]);

  const [typeId, setTypeId] = useState(null);
  const [billToId, setBillToId] = useState(null);
  const [shipToId, setShipToId] = useState(null);
  const [warehouseId, setWarehouseId] = useState(null);
  const [priceListId, setPriceListId] = useState(null);
  const [currency, setCurrency] = useState(null);
  const [termId, setTermId] = useState(null);
  const [orderDate, setOrderDate] = useState(() => today());
  const [requestDate, setRequestDate] = useState('');
  const [expiry, setExpiry] = useState('');
  const [customerPo, setCustomerPo] = useState('');
  const [salesperson, setSalesperson] = useState('');
  const [description, setDescription] = useState('');

  const [holdOpen, setHoldOpen] = useState(false);
  const [releaseOpen, setReleaseOpen] = useState(false);
  const [releasing, setReleasing] = useState(null);
  const [cancelOpen, setCancelOpen] = useState(false);
  const [cancelLine, setCancelLine] = useState(null);
  const [reason, setReason] = useState('');

  const canEnter = auth.can('OM.ORDER_ENTER');
  const canPrice = auth.can('OM.PRICE_LIST');
  const editable = !d || d.status === 'Draft' || d.status === 'Quote';
  const isQuoteDoc = d ? d.status === 'Quote' || (d.status === 'Closed' && !!d.quoteExpiryDate) : isQuote;
  const expired = !!d?.quoteExpiryDate && d.quoteExpiryDate < today();
  const subtotal = useMemo(() => round2(lines.reduce((s, l) => s + l.amount, 0)), [lines]);
  const shownCurrency = d?.currency ?? currency ?? '';

  useEffect(() => {
    const get = (url, setter) => http.get(url).then(setter).catch(() => undefined);
    get('/api/om/order-types?active=true', v => setTypes(v.filter(t => t.category === 'Order')));
    get('/api/inv/orgs', setOrgs);
    get('/api/om/price-lists?active=true', setPriceLists);
    get('/api/org/currencies', v => setCurrencies(v.map(c => c.code)));
    get('/api/po/payment-terms', setTerms);
    get('/api/inv/uoms', setUoms);
  }, []);

  // ---- lookups
  const billSites = useMemo(
    () => sites.filter(s => s.isBillTo).map(s => ({ ...s, label: `${s.code} - ${s.name}, ${s.city}` })),
    [sites],
  );
  const shipSites = useMemo(() => {
    const billOu = sites.find(b => b.id === billToId)?.operatingUnitId;
    return sites
      .filter(s => s.isShipTo && (!billToId || s.operatingUnitId === billOu))
      .map(s => ({ ...s, label: `${s.code} - ${s.name}, ${s.city}` }));
  }, [sites, billToId]);
  const warehouses = useMemo(() => {
    const ou = d?.operatingUnitId ?? sites.find(s => s.id === billToId)?.operatingUnitId;
    return orgs.filter(o => !o.isItemMaster && (!ou || o.operatingUnitId === ou));
  }, [d, sites, billToId, orgs]);
  const uomCode = uomId => uoms.find(u => u.id === uomId)?.code ?? '';

  const searchCustomers = async q => {
    try {
      const list = await http.get('/api/om/lookups/customers', { params: { q } });
      setFound(list.map(c => ({ ...c, label: `${c.number} - ${c.name}` })));
    } catch {
      setFound([]);
    }
  };

  const searchItems = async q => {
    try {
      const res = await http.get('/api/inv/items', { params: { q, pageSize: '15' } });
      setItems(res.rows.map(x => ({ ...x, label: `${x.code} - ${x.description}` })));
    } catch {
      setItems([]);
    }
  };

  const loadSites = async customerId => {
    try {
      const s = await http.get(`/api/om/lookups/customers/${customerId}/sites`);
      setSites(s);
      return s;
    } catch {
      setSites([]);
      return [];
    }
  };

  const loadHistory = async (customerId, currentOrderId) => {
    try {
      const res = await http.get(`/api/om/customers/${customerId}/orders`, { params: { pageSize: '10' } });
      setHistory(res.rows.filter(r => r.id !== currentOrderId));
    } catch {
      setHistory([]);
    }
  };

  const applyBill = (nextBillId, sitesList = sites, curTypeId = typeId, curWhId = warehouseId) => {
    const ou = sitesList.find(s => s.id === nextBillId)?.operatingUnitId;
    const ships = sitesList.filter(s => s.isShipTo && s.operatingUnitId === ou);
    if (!ships.some(s => s.id === shipToId)) {
      setShipToId(ships.find(s => s.isPrimary)?.id ?? ships[0]?.id ?? null);
    }
    const availWh = orgs.filter(o => !o.isItemMaster && (!ou || o.operatingUnitId === ou));
    if (!availWh.some(w => w.id === curWhId)) {
      const t = types.find(x => x.id === curTypeId);
      const defWh = t?.defaultWarehouseId && availWh.some(w => w.id === t.defaultWarehouseId) ? t.defaultWarehouseId : null;
      setWarehouseId(defWh);
    }
  };

  const onType = nextTypeId => {
    setTypeId(nextTypeId);
    const t = types.find(x => x.id === nextTypeId);
    if (t?.defaultWarehouseId && !warehouseId && warehouses.some(w => w.id === t.defaultWarehouseId)) {
      setWarehouseId(t.defaultWarehouseId);
    }
  };

  const onBill = nextBillId => {
    setBillToId(nextBillId);
    applyBill(nextBillId);
  };

  // ---- lines
  const patch = (i, p) => {
    setLines(ls =>
      ls.map((l, k) => {
        if (k !== i) return l;
        const n = { ...l, ...p };
        n.amount = round2((n.quantity ?? 0) * (n.unitPrice ?? 0));
        return n;
      }),
    );
  };

  const addLine = () => setLines(ls => [...ls, blank()]);
  const remove = i => setLines(ls => (ls.length > 1 ? ls.filter((_, k) => k !== i) : [blank()]));

  /** Live pricing from the pricing endpoint; a price the user typed is kept. */
  const reprice = async (i, lineOverride, cust = customer, dateStr = orderDate, plId = priceListId) => {
    const l = lineOverride ?? linesRef.current[i];
    if (!l?.item || !l.uomId || !l.quantity || !cust) return;
    try {
      const r = await http.get('/api/om/pricing/quote', {
        params: {
          customerId: String(cust.id),
          itemId: String(l.item.id),
          uomId: String(l.uomId),
          quantity: String(l.quantity),
          date: dateStr || today(),
          ...(plId ? { priceListId: String(plId) } : {}),
        },
      });
      setLines(ls =>
        ls.map((cur, k) => {
          if (k !== i || cur.item?.id !== l.item.id || cur.quantity !== l.quantity || cur.uomId !== l.uomId) return cur;
          const n = {
            ...cur,
            listPrice: r.listPrice,
            discountPercent: r.discountPercent,
            priceSource: r.source,
            ...(cur.priceEdited ? {} : { unitPrice: r.unitPrice }),
          };
          n.amount = round2((n.quantity ?? 0) * (n.unitPrice ?? 0));
          return n;
        }),
      );
    } catch {
      /* the save validates again */
    }
  };

  const repriceAll = (currentLines = linesRef.current, cust = customer, dateStr = orderDate, plId = priceListId) => {
    currentLines.forEach((l, i) => reprice(i, l, cust, dateStr, plId));
  };

  const setCustomer = async c => {
    const cust = c && typeof c === 'object' ? c : null;
    setCustomerState(cust);
    setSites([]);
    setBillToId(null);
    setShipToId(null);
    setHistory([]);
    if (!cust) return;
    setTermId(cust.paymentTermId);
    const loadedSites = await loadSites(cust.id);
    const nextBillId =
      loadedSites.find(s => s.isBillTo && s.isPrimary)?.id ?? loadedSites.find(s => s.isBillTo)?.id ?? null;
    setBillToId(nextBillId);
    applyBill(nextBillId, loadedSites, typeId, warehouseId);
    loadHistory(cust.id, d?.id);
    repriceAll(linesRef.current, cust, orderDate, priceListId);
  };

  const pickItem = (i, v) => {
    const item = v && typeof v === 'object' ? v : null;
    const p = {
      item,
      ...(item ? { description: item.description ?? '', uomId: item.primaryUomId ?? null, priceEdited: false } : {}),
    };
    const nextLine = { ...linesRef.current[i], ...p };
    patch(i, p);
    reprice(i, nextLine);
  };

  const onUomChange = (i, uomId) => {
    const nextLine = { ...linesRef.current[i], uomId };
    patch(i, { uomId });
    reprice(i, nextLine);
  };

  const onQtyChange = (i, quantity) => {
    const nextLine = { ...linesRef.current[i], quantity };
    patch(i, { quantity });
    reprice(i, nextLine);
  };

  const setPrice = (i, v) => patch(i, { unitPrice: v, priceEdited: true });

  // ---- load / save
  const apply = useCallback(o => {
    setD(o);
    breadcrumbService.setDetail(o.number);
    setTypeId(o.orderTypeId);
    setBillToId(o.billToSiteId);
    setShipToId(o.shipToSiteId);
    setWarehouseId(o.warehouseId);
    setPriceListId(o.priceListId);
    setCurrency(o.currency);
    setTermId(o.paymentTermId);
    setOrderDate(o.orderDate);
    setRequestDate(o.requestDate ?? '');
    setExpiry(o.quoteExpiryDate ?? '');
    setCustomerPo(o.customerPo ?? '');
    setSalesperson(o.salesperson ?? '');
    setDescription(o.description ?? '');
    const mapped = o.lines.map(l => ({
      id: l.id,
      item: {
        id: l.itemId,
        code: l.itemCode,
        description: l.description,
        label: `${l.itemCode} - ${l.description}`,
      },
      description: l.description,
      uomId: l.uomId,
      quantity: l.quantity,
      listPrice: l.listPrice,
      discountPercent: l.discountPercent,
      unitPrice: l.unitPrice,
      priceEdited: Math.abs(l.unitPrice - (l.listPrice * (100 - l.discountPercent)) / 100) > 0.000001,
      taxCode: l.taxCode,
      taxAmount: l.taxAmount,
      amount: l.amount,
      status: l.status,
      quantityReserved: l.quantityReserved,
      requestDate: l.requestDate,
      priceSource: '',
    }));
    setLines(mapped.length ? mapped : [blank()]);
  }, []);

  const loadFulfil = useCallback(async orderId => {
    try {
      setFulfil(await http.get(`/api/om/orders/${orderId}/deliveries`));
    } catch {
      setFulfil([]);
    }
  }, []);

  const loadAvailability = useCallback(async orderId => {
    try {
      setAvail(await http.get(`/api/om/orders/${orderId}/availability`));
    } catch {
      setAvail([]);
    }
  }, []);

  const load = useCallback(
    async orderId => {
      setError('');
      setAvail([]);
      setCredit(null);
      setFulfil([]);
      try {
        const o = await http.get(`/api/om/orders/${orderId}`);
        apply(o);
        setCustomerState({
          id: o.customerId,
          number: o.customerNumber,
          name: o.customer,
          currency: o.currency,
          creditHold: false,
          creditLimit: null,
          defaultPriceListId: null,
          paymentTermId: null,
          label: `${o.customerNumber} - ${o.customer}`,
        });
        await loadSites(o.customerId);
        loadHistory(o.customerId, o.id);
        if (o.status === 'Booked') loadAvailability(o.id);
        if (o.status === 'Booked' || o.status === 'Closed') loadFulfil(o.id);
      } catch (e) {
        setError(errorText(e));
      }
    },
    [apply, loadAvailability, loadFulfil],
  );

  useEffect(() => {
    if (id) load(id);
  }, [id, load]);

  const buildBody = () => {
    const bill = sites.find(s => s.id === billToId);
    return {
      orderTypeId: typeId,
      customerId: customer?.id,
      operatingUnitId: d?.operatingUnitId ?? bill?.operatingUnitId ?? null,
      billToSiteId: billToId,
      shipToSiteId: shipToId,
      warehouseId,
      priceListId,
      currency,
      paymentTermId: termId,
      orderDate: orderDate || null,
      requestDate: requestDate || null,
      quoteExpiryDate: expiry || null,
      customerPo: customerPo || null,
      salesperson: salesperson || null,
      description: description || null,
      isQuote: d ? d.status === 'Quote' : isQuote,
      lines: lines
        .filter(l => l.item)
        .map(l => ({
          id: l.id,
          itemId: l.item.id,
          uomId: l.uomId,
          quantity: l.quantity,
          unitPrice: l.priceEdited ? l.unitPrice : null,
          description: l.description || null,
          requestDate: l.requestDate,
        })),
    };
  };

  const persist = async () => {
    setError('');
    if (!customer || !typeId) {
      setError('Choose an order type and a customer.');
      return null;
    }
    const payload = buildBody();
    if (!payload.lines.length) {
      setError('Add at least one line with an item.');
      return null;
    }
    const cur = d;
    try {
      const o = await (cur ? http.put(`/api/om/orders/${cur.id}`, payload) : http.post('/api/om/orders', payload));
      if (!cur) {
        navigate(`/om/orders/${o.id}`, { replace: true });
        return null;
      }
      apply(o);
      return o;
    } catch (e) {
      setError(errorText(e));
      return null;
    }
  };

  const save = async () => {
    setBusy(true);
    try {
      const o = await persist();
      if (o) toast.add({ severity: 'success', summary: 'Saved', detail: o.number });
    } finally {
      setBusy(false);
    }
  };

  const book = async () => {
    setBusy(true);
    try {
      const o = await persist();
      if (!o) return;
      const r = await http.post(`/api/om/orders/${o.id}/book`, {});
      apply(r.order);
      setAvail(r.availability);
      setCredit(r.credit);
      setTab('availability');
      const short = r.availability.some(a => a.shortage > 0);
      toast.add({
        severity: r.order.onHold || short ? 'warn' : 'success',
        summary: `Order ${r.order.number} booked`,
        detail: [r.order.onHold ? 'The order is on hold.' : '', short ? 'Some lines are short of stock.' : ''].filter(Boolean).join(' ') || undefined,
      });
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const convert = async () => {
    setBusy(true);
    setError('');
    try {
      const o = await http.post(`/api/om/orders/${d.id}/convert`, {});
      toast.add({ severity: 'success', summary: 'Quote converted', detail: o.number });
      navigate(`/om/orders/${o.id}`);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const post = async (path, body, close) => {
    setBusy(true);
    setDlgError('');
    try {
      const o = await http.post(`/api/om/${path}`, body);
      apply(o);
      close();
      if (o?.status === 'Booked') loadAvailability(o.id);
    } catch (e) {
      setDlgError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const openHold = () => {
    setReason('');
    setDlgError('');
    setHoldOpen(true);
  };
  const applyHold = () =>
    post(`orders/${d.id}/holds`, { reason: reason.trim() }, () => {
      setHoldOpen(false);
      setTab('holds');
    });
  const askRelease = h => {
    setReleasing(h);
    setReason('');
    setDlgError('');
    setReleaseOpen(true);
  };
  const release = () => post(`holds/${releasing.id}/release`, { reason: reason.trim() }, () => setReleaseOpen(false));
  const askCancel = lineId => {
    setCancelLine(lineId);
    setReason('');
    setDlgError('');
    setCancelOpen(true);
  };
  const cancel = () => {
    const orderId = d.id;
    return post(
      cancelLine ? `orders/${orderId}/lines/${cancelLine}/cancel` : `orders/${orderId}/cancel`,
      { reason: reason.trim() || null },
      () => setCancelOpen(false),
    );
  };

  return (
    <div className="p-om-order-detail">
      <style>{`
        .p-om-order-detail .muted { color: var(--ui-text-muted); font-size: .8rem; }
        .p-om-order-detail .totals { display: grid; grid-template-columns: auto auto; gap: 4px 24px; justify-content: end; margin-top: 12px; }
      `}</style>
      <PageHeader
        title={d ? `${d.status === 'Quote' ? 'Quote ' : 'Order '}${d.number}` : isQuote ? 'New quote' : 'New order'}
        subtitle={d?.customer ?? ''}
      >
        {d && (
          <>
            <UiTag value={d.status} severity={orderSeverity(d.status)} />
            {d.onHold && <UiTag value="On hold" severity="danger" />}
          </>
        )}
        {canEnter && (
          <>
            {editable && <UiButton label="Save" icon="check" severity="secondary" outlined loading={busy} onClick={save} />}
            {d?.status === 'Draft' && <UiButton label="Book" icon="send" loading={busy} onClick={book} />}
            {d?.status === 'Quote' && (
              <UiButton label="Convert to order" icon="send" loading={busy} disabled={expired} onClick={convert} />
            )}
            {(d?.status === 'Draft' || d?.status === 'Booked') && (
              <UiButton label="Apply hold" severity="secondary" outlined onClick={openHold} />
            )}
            {d && ['Quote', 'Draft', 'Booked'].includes(d.status) && (
              <UiButton label="Cancel" severity="danger" outlined onClick={() => askCancel(null)} />
            )}
          </>
        )}
      </PageHeader>
      {error && <UiMessage severity="error">{error}</UiMessage>}
      {d?.status === 'Quote' && expired && (
        <UiMessage severity="warn">This quote expired on {d.quoteExpiryDate} and can no longer be converted.</UiMessage>
      )}
      {d?.quoteNumber && <UiMessage severity="info">Created from quote {d.quoteNumber}.</UiMessage>}
      {d?.convertedTo && (
        <UiMessage severity="success">
          Converted to order <Link to={`/om/orders/${d.convertedTo.id}`}>{d.convertedTo.number}</Link>.
        </UiMessage>
      )}
      {customer?.creditHold && editable && (
        <UiMessage severity="warn">This customer is on credit hold: a booked order will be placed on hold.</UiMessage>
      )}

      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="so-type">
              Order type<span className="req">*</span>
            </label>
            <UiSelect
              inputId="so-type"
              options={types}
              optionLabel="code"
              optionValue="id"
              value={typeId}
              onChange={onType}
              disabled={!!d || !editable}
              ariaLabel="Order type"
            />
          </div>
          <div className="field">
            <label htmlFor="so-cust">
              Customer<span className="req">*</span>
            </label>
            <UiAutocomplete
              inputId="so-cust"
              value={customer}
              onChange={setCustomer}
              suggestions={found}
              optionLabel="label"
              forceSelection
              completeMethod={searchCustomers}
              disabled={!!d || !editable}
              placeholder="Search customer"
              ariaLabel="Customer"
            />
          </div>
          <div className="field">
            <label htmlFor="so-po">Customer PO</label>
            <input
              id="so-po"
              className="ui-input"
              value={customerPo}
              onChange={e => setCustomerPo(e.target.value)}
              maxLength={50}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="so-bill">
              Bill-to site<span className="req">*</span>
            </label>
            <UiSelect
              inputId="so-bill"
              options={billSites}
              optionLabel="label"
              optionValue="id"
              value={billToId}
              onChange={onBill}
              disabled={!editable || !!d}
              ariaLabel="Bill-to site"
            />
          </div>
          <div className="field">
            <label htmlFor="so-ship">
              Ship-to site<span className="req">*</span>
            </label>
            <UiSelect
              inputId="so-ship"
              options={shipSites}
              optionLabel="label"
              optionValue="id"
              value={shipToId}
              onChange={setShipToId}
              disabled={!editable}
              ariaLabel="Ship-to site"
            />
          </div>
          <div className="field">
            <label htmlFor="so-wh">
              Warehouse<span className="req">*</span>
            </label>
            <UiSelect
              inputId="so-wh"
              options={warehouses}
              optionLabel="name"
              optionValue="id"
              value={warehouseId}
              onChange={setWarehouseId}
              disabled={!editable}
              placeholder="Order type default"
              ariaLabel="Warehouse"
            />
          </div>
          <div className="field">
            <label htmlFor="so-pl">Price list</label>
            <UiSelect
              inputId="so-pl"
              options={priceLists}
              optionLabel="code"
              optionValue="id"
              value={priceListId}
              onChange={v => {
                setPriceListId(v);
                repriceAll(linesRef.current, customer, orderDate, v);
              }}
              showClear
              disabled={!editable}
              placeholder="Automatic (customer / default)"
              ariaLabel="Price list"
            />
          </div>
          <div className="field">
            <label htmlFor="so-cur">Currency</label>
            <UiSelect
              inputId="so-cur"
              options={currencies}
              value={currency}
              onChange={setCurrency}
              showClear
              disabled={!!d || !editable}
              placeholder="Price list / customer currency"
              ariaLabel="Currency"
            />
          </div>
          <div className="field">
            <label htmlFor="so-terms">Payment terms</label>
            <UiSelect
              inputId="so-terms"
              options={terms}
              optionLabel="name"
              optionValue="id"
              value={termId}
              onChange={setTermId}
              showClear
              disabled={!editable}
              placeholder="Customer default"
              ariaLabel="Payment terms"
            />
          </div>
          <div className="field">
            <label htmlFor="so-date">Order date</label>
            <input
              id="so-date"
              className="ui-input"
              type="date"
              value={orderDate}
              onChange={e => {
                const v = e.target.value;
                setOrderDate(v);
                repriceAll(linesRef.current, customer, v, priceListId);
              }}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="so-req">Request date</label>
            <input
              id="so-req"
              className="ui-input"
              type="date"
              value={requestDate}
              onChange={e => setRequestDate(e.target.value)}
              disabled={!editable}
            />
          </div>
          {isQuoteDoc && (
            <div className="field">
              <label htmlFor="so-exp">Quote valid until</label>
              <input
                id="so-exp"
                className="ui-input"
                type="date"
                value={expiry}
                onChange={e => setExpiry(e.target.value)}
                disabled={!editable}
              />
            </div>
          )}
          <div className="field">
            <label htmlFor="so-sp">Salesperson</label>
            <input
              id="so-sp"
              className="ui-input"
              value={salesperson}
              onChange={e => setSalesperson(e.target.value)}
              maxLength={150}
              disabled={!editable}
            />
          </div>
          <div className="field span-all">
            <label htmlFor="so-desc">Description</label>
            <input
              id="so-desc"
              className="ui-input"
              value={description}
              onChange={e => setDescription(e.target.value)}
              maxLength={500}
              disabled={!editable}
            />
          </div>
        </div>
      </div>

      <div className="surface-card">
        <UiTabs value={tab} onValueChange={setTab}>
          <UiTab value="lines" label="Lines" icon="list">
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>#</th>
                    <th className="min-w-56">Item</th>
                    <th>UOM</th>
                    <th className="num">Quantity</th>
                    <th className="num">List price</th>
                    <th className="num">Disc %</th>
                    <th className="num">Unit price</th>
                    <th className="num">Amount</th>
                    <th className="num">VAT</th>
                    <th>Status</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {lines.length === 0 ? (
                    <tr>
                      <td colSpan={11}>
                        <EmptyState title="No lines" message="Add a line to start the order." />
                      </td>
                    </tr>
                  ) : (
                    lines.map((l, i) => (
                      <tr key={i}>
                        <td>{i + 1}</td>
                        <td>
                          {editable ? (
                            <UiAutocomplete
                              value={l.item}
                              onChange={v => pickItem(i, v)}
                              suggestions={items}
                              optionLabel="label"
                              forceSelection
                              completeMethod={searchItems}
                              placeholder="Item code or description"
                              ariaLabel="Item"
                            />
                          ) : (
                            <>
                              <b className="whitespace-nowrap">{l.item?.code}</b> {l.description}
                            </>
                          )}
                        </td>
                        <td>
                          {editable ? (
                            <UiSelect
                              options={uoms}
                              optionLabel="code"
                              optionValue="id"
                              value={l.uomId}
                              onChange={v => onUomChange(i, v)}
                              ariaLabel="Unit of measure"
                            />
                          ) : (
                            uomCode(l.uomId)
                          )}
                        </td>
                        <td className="num">
                          {editable ? (
                            <UiNumber
                              value={l.quantity}
                              onChange={v => onQtyChange(i, v)}
                              min={0}
                              maxFractionDigits={4}
                              ariaLabel="Quantity"
                            />
                          ) : (
                            fmtNumber(l.quantity, '1.0-4')
                          )}
                        </td>
                        <td className="num">
                          {fmtNumber(l.listPrice, '1.2-4')}
                          {l.priceSource === 'NONE' && l.item && (
                            <>
                              <br />
                              <span className="muted">not on a price list</span>
                            </>
                          )}
                        </td>
                        <td className="num">{fmtNumber(l.discountPercent, '1.0-2')}</td>
                        <td className="num">
                          {editable && canPrice ? (
                            <UiNumber
                              value={l.unitPrice}
                              onChange={v => setPrice(i, v)}
                              min={0}
                              maxFractionDigits={6}
                              ariaLabel="Unit price"
                            />
                          ) : (
                            fmtNumber(l.unitPrice, '1.2-4')
                          )}
                        </td>
                        <td className="num">{fmtNumber(l.amount, '1.2-2')}</td>
                        <td className="num">{fmtNumber(l.taxAmount, '1.2-2')}</td>
                        <td>
                          <UiTag value={l.status} severity={lineSeverity(l.status)} />
                          {!!l.quantityReserved && (
                            <>
                              <br />
                              <span className="muted">reserved {fmtNumber(l.quantityReserved, '1.0-4')}</span>
                            </>
                          )}
                        </td>
                        <td className="actions">
                          {editable ? (
                            <UiButton icon="trash" text severity="danger" ariaLabel="Remove line" onClick={() => remove(i)} />
                          ) : canEnter && d?.status === 'Booked' && l.status !== 'Cancelled' && l.id ? (
                            <UiButton label="Cancel" text severity="danger" ariaLabel="Cancel line" onClick={() => askCancel(l.id)} />
                          ) : null}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
            {editable && (
              <div className="mt-3">
                <UiButton label="Add line" icon="plus" severity="secondary" outlined onClick={addLine} />
              </div>
            )}
            <div className="totals">
              <span className="text-muted">Subtotal</span>
              <b className="num">
                {fmtNumber(subtotal, '1.2-2')} {shownCurrency}
              </b>
              <span className="text-muted">VAT</span>
              <b className="num">{d ? fmtNumber(d.taxTotal, '1.2-2') : '-'}</b>
              <span className="text-muted">Total</span>
              <b className="num">{d ? fmtNumber(d.total, '1.2-2') : '-'}</b>
            </div>
            {editable && <p className="muted text-end">VAT and the total are calculated when the order is saved.</p>}
          </UiTab>

          <UiTab value="holds" label="Holds" icon="lock">
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Hold</th>
                    <th>Reason</th>
                    <th>Placed</th>
                    <th>Status</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {(d?.holds ?? []).length === 0 ? (
                    <tr>
                      <td colSpan={5}>
                        <EmptyState title="No holds" message="Nothing is holding this order." />
                      </td>
                    </tr>
                  ) : (
                    (d?.holds ?? []).map(h => (
                      <tr key={h.id}>
                        <td>
                          <UiTag value={h.holdCode} severity={h.holdCode === 'MANUAL' ? 'secondary' : 'warn'} />
                        </td>
                        <td>
                          {humanize(h.reason)}
                          {h.releaseReason && (
                            <>
                              <br />
                              <span className="muted">Released: {humanize(h.releaseReason)}</span>
                            </>
                          )}
                        </td>
                        <td>{h.createdAt.slice(0, 10)}</td>
                        <td>
                          <UiTag value={h.status} severity={h.status === 'Open' ? 'danger' : 'success'} />
                        </td>
                        <td className="actions">
                          {h.status === 'Open' && auth.can('OM.HOLD_RELEASE') && (
                            <UiButton label="Release" severity="secondary" outlined onClick={() => askRelease(h)} />
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>

          <UiTab value="availability" label="Availability" icon="box">
            {credit && (
              <UiMessage severity={credit.exceeded ? 'warn' : 'info'}>
                {!credit.checked ? (
                  'Credit check was not applied to this order.'
                ) : (
                  <>
                    Credit exposure {fmtNumber(credit.exposure, '1.2-2')} (open invoices {fmtNumber(credit.openAr, '1.2-2')} + open orders{' '}
                    {fmtNumber(credit.openOrders, '1.2-2')})
                    {credit.limit !== null ? ` against a limit of ${fmtNumber(credit.limit, '1.2-2')}.` : ' - no credit limit.'}
                  </>
                )}
              </UiMessage>
            )}
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>#</th>
                    <th>Item</th>
                    <th>UOM</th>
                    <th className="num">Open quantity</th>
                    <th className="num">Reserved</th>
                    <th className="num">Available now</th>
                    <th className="num">Short</th>
                    <th>Result</th>
                  </tr>
                </thead>
                <tbody>
                  {avail.length === 0 ? (
                    <tr>
                      <td colSpan={8}>
                        <EmptyState title="No availability result" message="Book the order to check availability and reserve stock." />
                      </td>
                    </tr>
                  ) : (
                    avail.map(a => (
                      <tr key={a.lineId}>
                        <td>{a.lineNumber}</td>
                        <td>
                          <b className="whitespace-nowrap">{a.itemCode}</b>
                        </td>
                        <td>{a.uom}</td>
                        <td className="num">{fmtNumber(a.requested, '1.0-4')}</td>
                        <td className="num">{fmtNumber(a.reserved, '1.0-4')}</td>
                        <td className="num">{fmtNumber(a.available, '1.0-4')}</td>
                        <td className="num">{fmtNumber(a.shortage, '1.0-4')}</td>
                        <td>
                          <UiTag
                            value={a.status}
                            severity={a.shortage > 0 ? 'danger' : a.status === 'Reserved' ? 'success' : 'info'}
                          />
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>

          <UiTab value="fulfil" label="Fulfilment" icon="box">
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>#</th>
                    <th>Item</th>
                    <th>Status</th>
                    <th className="num">Ordered</th>
                    <th className="num">Reserved</th>
                    <th className="num">Picked</th>
                    <th className="num">Shipped</th>
                    <th className="num">Invoiced</th>
                  </tr>
                </thead>
                <tbody>
                  {(d?.lines ?? []).map(l => (
                    <tr key={l.id}>
                      <td>{l.lineNumber}</td>
                      <td>
                        <b className="whitespace-nowrap">{l.itemCode}</b>
                      </td>
                      <td>
                        <UiTag value={l.status} severity={lineSeverity(l.status)} />
                      </td>
                      <td className="num">{fmtNumber(l.quantity, '1.0-4')}</td>
                      <td className="num">{fmtNumber(l.quantityReserved, '1.0-4')}</td>
                      <td className="num">{fmtNumber(l.quantityPicked, '1.0-4')}</td>
                      <td className="num">{fmtNumber(l.quantityShipped, '1.0-4')}</td>
                      <td className="num">{fmtNumber(l.quantityInvoiced, '1.0-4')}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </UiTableWrap>
            <h3 className="form-section">Deliveries</h3>
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Delivery</th>
                    <th>Status</th>
                    <th>Lines</th>
                    <th>Ship date</th>
                    <th>Carrier / waybill</th>
                    <th>Invoice</th>
                  </tr>
                </thead>
                <tbody>
                  {fulfil.length === 0 ? (
                    <tr>
                      <td colSpan={6}>
                        <EmptyState title="No deliveries" message="Release the order for picking from the Shipping workbench." />
                      </td>
                    </tr>
                  ) : (
                    fulfil.map(f => (
                      <tr key={f.id}>
                        <td>
                          <Link to={`/om/deliveries/${f.id}`}>
                            <b className="whitespace-nowrap">{f.number}</b>
                          </Link>
                        </td>
                        <td>
                          <UiTag
                            value={f.status}
                            severity={f.status === 'Shipped' ? 'success' : f.status === 'Cancelled' ? 'danger' : 'info'}
                          />
                        </td>
                        <td>
                          {f.lines.map((dl, dlIdx) => (
                            <div key={dlIdx}>
                              #{dl.lineNumber} {dl.itemCode}:{' '}
                              {fmtNumber(
                                f.status === 'Shipped'
                                  ? dl.shippedQuantity
                                  : f.status === 'Picked'
                                    ? dl.pickedQuantity
                                    : dl.requestedQuantity,
                                '1.0-4',
                              )}
                              {dl.lotNumber && <span className="muted"> lot {dl.lotNumber}</span>}
                            </div>
                          ))}
                        </td>
                        <td>{f.shipDate ?? '-'}</td>
                        <td>
                          {f.carrier ?? '-'} {f.waybill ?? ''}
                        </td>
                        <td>
                          {f.arTransactionId ? (
                            <Link to={`/ar/transactions/${f.arTransactionId}`}>{f.invoiceNumber}</Link>
                          ) : f.status === 'Shipped' ? (
                            <UiTag value="Not invoiced" severity="warn" />
                          ) : (
                            '-'
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>

          <UiTab value="history" label="Customer orders" icon="history">
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Number</th>
                    <th>Date</th>
                    <th>Status</th>
                    <th className="num">Total</th>
                  </tr>
                </thead>
                <tbody>
                  {history.length === 0 ? (
                    <tr>
                      <td colSpan={4}>
                        <EmptyState title="No other orders" message="Select a customer to see their order history." />
                      </td>
                    </tr>
                  ) : (
                    history.map(h => (
                      <tr key={h.id}>
                        <td>
                          <Link to={`/om/orders/${h.id}`}>
                            <b className="whitespace-nowrap">{h.number}</b>
                          </Link>
                        </td>
                        <td>{h.orderDate}</td>
                        <td>
                          <UiTag value={h.status} severity={orderSeverity(h.status)} />
                          {h.onHold && (
                            <>
                              {' '}
                              <UiTag value="On hold" severity="danger" />
                            </>
                          )}
                        </td>
                        <td className="num">
                          {fmtNumber(h.total, '1.2-2')} {h.currency}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>
        </UiTabs>
      </div>

      <UiDialog
        header="Apply hold"
        visible={holdOpen}
        onVisibleChange={setHoldOpen}
        width="min(32rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setHoldOpen(false)} />
            <UiButton label="Apply hold" loading={busy} disabled={!reason.trim()} onClick={applyHold} />
          </>
        }
      >
        <div className="field">
          <label htmlFor="hd-reason">
            Reason<span className="req">*</span>
          </label>
          <input id="hd-reason" className="ui-input" value={reason} onChange={e => setReason(e.target.value)} maxLength={500} />
        </div>
        {dlgError && <UiMessage severity="error">{dlgError}</UiMessage>}
      </UiDialog>

      <UiDialog
        header="Release hold"
        visible={releaseOpen}
        onVisibleChange={setReleaseOpen}
        width="min(32rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setReleaseOpen(false)} />
            <UiButton label="Release" loading={busy} disabled={!reason.trim()} onClick={release} />
          </>
        }
      >
        <p>
          Release <b>{releasing?.holdCode}</b>? Your name and the reason are recorded.
        </p>
        <div className="field">
          <label htmlFor="rl-reason">
            Reason<span className="req">*</span>
          </label>
          <input id="rl-reason" className="ui-input" value={reason} onChange={e => setReason(e.target.value)} maxLength={500} />
        </div>
        {dlgError && <UiMessage severity="error">{dlgError}</UiMessage>}
      </UiDialog>

      <UiDialog
        header={cancelLine ? 'Cancel line' : `Cancel ${d?.status === 'Quote' ? 'quote' : 'order'}`}
        visible={cancelOpen}
        onVisibleChange={setCancelOpen}
        width="min(32rem, 95vw)"
        footer={
          <>
            <UiButton label="Keep" severity="secondary" text onClick={() => setCancelOpen(false)} />
            <UiButton label="Cancel it" severity="danger" loading={busy} onClick={cancel} />
          </>
        }
      >
        <p>
          {cancelLine
            ? 'The line is cancelled and its stock reservation released.'
            : 'All open lines are cancelled and their stock reservations released.'}
        </p>
        <div className="field">
          <label htmlFor="cn-reason">Reason</label>
          <input id="cn-reason" className="ui-input" value={reason} onChange={e => setReason(e.target.value)} maxLength={500} />
        </div>
        {dlgError && <UiMessage severity="error">{dlgError}</UiMessage>}
      </UiDialog>
    </div>
  );
}
