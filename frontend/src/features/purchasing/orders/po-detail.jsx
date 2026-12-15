import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { Attachments } from '@/features/admin/files/attachments';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiAutocomplete, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTab, UiTabs, UiTag, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';
import { PO_TYPES, distError, poActions, poSeverity, previewLine, progressPct } from './po-util';

const DEST_TYPES = ['Inventory', 'Expense'];

const newBlankLine = () => ({
  item: null,
  description: '',
  uomId: null,
  quantity: 1,
  unitPrice: 0,
  taxCode: null,
  needByDate: null,
  amount: 0,
  taxAmount: 0,
  status: 'Open',
  distributions: null,
  quantityReceived: 0,
  quantityAccepted: 0,
  quantityRejected: 0,
  quantityDelivered: 0,
  quantityBilled: 0,
});

/** Purchase order workbench: header, lines, distributions, totals and the status-driven actions. */
export function PoDetail() {
  const { id: routeId } = useParams();
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();

  const [id, setId] = useState(null);
  const [po, setPo] = useState(null);
  const [lines, setLines] = useState([]);
  const [tab, setTab] = useState('lines');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [warnings, setWarnings] = useState([]);
  const [dirty, setDirty] = useState(false);
  const [amending, setAmending] = useState(false);

  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [type, setType] = useState('Standard');
  const [supplier, setSupplier] = useState(null);
  const [found, setFound] = useState([]);
  const [sites, setSites] = useState([]);
  const [siteId, setSiteId] = useState(null);
  const [currency, setCurrency] = useState(null);
  const [currencies, setCurrencies] = useState([]);
  const [terms, setTerms] = useState([]);
  const [paymentTermId, setPaymentTermId] = useState(null);
  const [defaultOrg, setDefaultOrg] = useState(null);
  const [orgs, setOrgs] = useState([]);
  const [uoms, setUoms] = useState([]);
  const [taxCodes, setTaxCodes] = useState(['VAT15', 'VAT0', 'EXEMPT']);
  const [amountLimit, setAmountLimit] = useState(null);
  const [endDate, setEndDate] = useState(null);
  const [description, setDescription] = useState('');
  const [termsText, setTermsText] = useState('');
  const [items, setItems] = useState([]);
  const [subs, setSubs] = useState({});

  const [agr, setAgr] = useState(null);
  const [relOpen, setRelOpen] = useState(false);
  const [relRows, setRelRows] = useState([]);
  const [relError, setRelError] = useState('');
  const [revisions, setRevisions] = useState([]);
  const [diff, setDiff] = useState(null);

  const [distOpen, setDistOpen] = useState(false);
  const [distLine, setDistLine] = useState(-1);
  const [distRows, setDistRows] = useState([]);
  const [askOpen, setAskOpen] = useState(false);
  const [askKind, setAskKind] = useState('cancel');
  const [askLineId, setAskLineId] = useState(0);
  const [reason, setReason] = useState('');

  const acts = poActions(po?.status ?? 'Draft', po?.revision ?? 0);
  const editable = !id || acts.edit || amending;
  const canShortClose = po?.status === 'Approved' && !amending;
  const orgsOfOu = orgs.filter(o => o.operatingUnitId === ouId);
  const preview = l => previewLine(l.quantity, l.unitPrice);
  const jsonFmt = v => (v === null || v === undefined ? '-' : typeof v === 'object' ? JSON.stringify(v) : String(v));

  const totals = lines.reduce(
    (t, l) => {
      const p = l.id && !dirty ? { amount: l.amount, tax: l.taxAmount } : preview(l);
      return { sub: t.sub + p.amount, tax: t.tax + p.tax };
    },
    { sub: 0, tax: 0 },
  );
  const distProblem = distError(distRows, lines[distLine]?.quantity ?? null);
  const relReady = relRows.some(r => r.qty && r.qty > 0);
  const reasonHeader = {
    cancel: 'Cancel order',
    close: 'Close order',
    final: 'Finally close order',
    emergency: 'Emergency approval',
    amend: 'Reason for the change',
    shortclose: 'Short-close line',
  }[askKind];

  const fill = useCallback(d => {
    setPo(d);
    setId(d.id);
    breadcrumbService.setDetail(d.number);
    setOuId(d.operatingUnitId);
    setType(d.type);
    setCurrency(d.currency);
    setPaymentTermId(d.paymentTermId);
    setSiteId(d.supplierSiteId);
    setSupplier({ id: d.supplierId, number: '', name: d.supplierName, label: d.supplierName });
    setSites([{ id: d.supplierSiteId, code: d.siteCode, operatingUnitId: d.operatingUnitId, isPurchasing: true, isActive: true }]);
    setAmountLimit(d.amountLimit);
    setEndDate(d.agreementEndDate);
    setDescription(d.description ?? '');
    setTermsText(d.terms ?? '');
    setWarnings(d.warnings ?? []);
    setLines(
      (d.lines ?? []).map(l => ({
        ...l,
        item: l.itemId ? { id: l.itemId, code: l.itemCode, description: l.description } : null,
        distributions: l.distributions?.length
          ? l.distributions.map(x => ({
              id: x.id,
              quantity: x.quantity,
              destinationType: x.destinationType,
              destinationOrgId: x.destinationOrgId,
              subInventoryId: x.subInventoryId,
              chargeAccountId: x.chargeAccountId,
              requisitionLineId: x.requisitionLineId,
            }))
          : null,
      })),
    );
    setDirty(false);
    setAmending(false);
  }, []);

  const loadRevisions = useCallback(async poId => {
    try {
      setRevisions(await http.get(`/api/po/purchase-orders/${poId}/revisions`));
    } catch {
      setRevisions([]);
    }
  }, []);

  const loadAgreement = useCallback(async (poId, poType) => {
    if (poType !== 'Blanket' || !poId) return;
    try {
      setAgr(await http.get(`/api/po/purchase-orders/${poId}/agreement`));
    } catch {
      setAgr(null);
    }
  }, []);

  const loadPo = useCallback(
    async poId => {
      setId(poId);
      try {
        const d = await http.get('/api/po/purchase-orders/' + poId);
        fill(d);
        loadRevisions(poId);
        loadAgreement(poId, d.type);
      } catch (e) {
        setError(errorText(e));
      }
    },
    [fill, loadRevisions, loadAgreement],
  );

  useEffect(() => {
    http.get('/api/org/operating-units').then(setOus).catch(() => {});
    http.get('/api/org/currencies').then(v => setCurrencies(v.map(c => c.code))).catch(() => {});
    http.get('/api/po/payment-terms').then(setTerms).catch(() => {});
    http.get('/api/inv/orgs').then(setOrgs).catch(() => {});
    http.get('/api/inv/uoms').then(setUoms).catch(() => {});
    http
      .get('/api/tax/codes')
      .then(v => {
        const c = v.filter(x => x.taxType === 'Vat').map(x => x.code);
        if (c.length) setTaxCodes(c);
      })
      .catch(() => {});
  }, []);

  useEffect(() => {
    if (routeId && routeId !== 'new') loadPo(+routeId);
    else {
      setId(null);
      setPo(null);
      setLines([newBlankLine()]);
    }
  }, [routeId, loadPo]);

  const patch = (i, p) => {
    setLines(a => a.map((x, n) => (n === i ? { ...x, ...p } : x)));
    setDirty(true);
  };
  const add = () => {
    setLines(a => [...a, newBlankLine()]);
    setDirty(true);
  };
  const remove = i => {
    setLines(a => a.filter((_, n) => n !== i));
    setDirty(true);
  };

  const handleSupplierChange = async (v, targetOu = ouId) => {
    const s = v && typeof v === 'object' ? v : null;
    setSupplier(s);
    setSites([]);
    if (!s) {
      setSiteId(null);
      return;
    }
    const d = await http.get('/api/po/suppliers/' + s.id);
    const ok = (d.sites ?? []).filter(x => x.isActive && x.isPurchasing && x.operatingUnitId === targetOu);
    setSites(ok);
    setSiteId(prev => (ok.some(x => x.id === prev) ? prev : ok[0]?.id ?? null));
    if (!id) {
      setCurrency(c => c ?? d.supplier.currency);
      setPaymentTermId(pt => pt ?? d.supplier.paymentTermId);
    }
  };

  const handleOuChange = newOu => {
    setOuId(newOu);
    setDefaultOrg(orgs.filter(o => o.operatingUnitId === newOu)[0]?.id ?? null);
    if (supplier) handleSupplierChange(supplier, newOu);
  };

  const search = async q => {
    try {
      const r = await http.get('/api/po/suppliers', { params: { q, status: 'Active', take: '15' } });
      setFound((r.rows ?? []).map(s => ({ ...s, label: `${s.number} - ${s.name}` })));
    } catch {
      setFound([]);
    }
  };

  const searchItems = async q => {
    try {
      const r = await http.get('/api/inv/items', { params: { q, pageSize: '15' } });
      setItems((r.rows ?? []).map(x => ({ ...x, label: `${x.code} - ${x.description}` })));
    } catch {
      setItems([]);
    }
  };

  const pickItem = (i, v) => {
    const item = v && typeof v === 'object' ? v : null;
    patch(i, { item, ...(item ? { description: item.description ?? '', uomId: item.primaryUomId ?? null } : {}) });
  };

  const subsFor = orgId => {
    if (!orgId) return [];
    if (!subs[orgId]) {
      setSubs(s => ({ ...s, [orgId]: [] }));
      http
        .get(`/api/inv/orgs/${orgId}/sub-inventories`)
        .then(v => setSubs(s => ({ ...s, [orgId]: v })))
        .catch(() => {});
    }
    return subs[orgId] ?? [];
  };

  const openDist = i => {
    const l = lines[i];
    setDistLine(i);
    setDistRows(
      l.distributions?.map(d => ({ ...d })) ?? [
        { quantity: l.quantity, destinationType: l.item ? 'Inventory' : 'Expense', destinationOrgId: defaultOrg, subInventoryId: null, chargeAccountId: null, requisitionLineId: null },
      ],
    );
    setDistOpen(true);
  };
  const patchDist = (k, p) => setDistRows(a => a.map((x, n) => (n === k ? { ...x, ...p } : x)));
  const addDist = () =>
    setDistRows(a => [...a, { quantity: null, destinationType: 'Inventory', destinationOrgId: defaultOrg, subInventoryId: null, chargeAccountId: null, requisitionLineId: null }]);
  const removeDist = k => setDistRows(a => a.filter((_, n) => n !== k));
  const applyDist = () => {
    patch(distLine, { distributions: distRows });
    setDistOpen(false);
  };

  const openRelease = () => {
    setRelError('');
    setRelRows((agr?.lines ?? []).filter(l => l.status === 'Open').map(line => ({ line, qty: null, needBy: null })));
    setRelOpen(true);
  };
  const patchRel = (k, p) => setRelRows(a => a.map((x, n) => (n === k ? { ...x, ...p } : x)));

  const createRelease = async () => {
    setRelError('');
    setBusy(true);
    try {
      const rLines = relRows
        .filter(r => r.qty && r.qty > 0)
        .map(r => ({ blanketLineId: r.line.id, quantity: r.qty, needByDate: r.needBy, destinationOrgId: defaultOrg ?? orgsOfOu[0]?.id ?? null }));
      const rel = await http.post(`/api/po/purchase-orders/${id}/releases`, { lines: rLines });
      setRelOpen(false);
      toast.add({ severity: 'success', summary: 'Release ' + rel.number + ' created' });
      navigate('/po/orders/' + rel.id);
    } catch (e) {
      setRelError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const showDiff = async (from, to) => {
    try {
      setDiff(await http.get(`/api/po/purchase-orders/${id}/revisions/diff`, { params: { from, to } }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not compare revisions', detail: errorText(e) });
    }
  };

  const body = changeReason => ({
    operatingUnitId: ouId,
    type,
    supplierId: supplier?.id,
    supplierSiteId: siteId,
    currency: id ? po?.currency : currency,
    paymentTermId,
    description: description || null,
    terms: termsText || null,
    amountLimit: type === 'Standard' ? null : amountLimit,
    agreementEndDate: endDate || null,
    blanketId: po?.blanketId ?? null,
    changeReason: changeReason ?? null,
    lines: lines.map(l => ({
      id: l.id ?? null,
      itemId: l.item?.id ?? null,
      description: l.description || null,
      uomId: l.uomId,
      quantity: l.quantity,
      unitPrice: l.unitPrice,
      taxCode: l.taxCode,
      needByDate: l.needByDate || null,
      destinationOrgId: defaultOrg,
      distributions: l.distributions,
      blanketLineId: l.blanketLineId ?? null,
    })),
  });

  const save = async changeReason => {
    setError('');
    if (!ouId || !supplier || !siteId) {
      setError('Choose operating unit, supplier and site.');
      return;
    }
    if (amending && !changeReason) {
      ask('amend');
      return;
    }
    setBusy(true);
    try {
      const url = '/api/po/purchase-orders' + (id ? '/' + id : '');
      const d = await (id ? http.put(url, body(changeReason)) : http.post(url, body()));
      const created = !id;
      fill(d);
      loadRevisions(d.id);
      toast.add({ severity: 'success', summary: 'Saved ' + d.number });
      if (created) navigate('/po/orders/' + d.id, { replace: true });
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const runAction = async (action, reqBody, url) => {
    setError('');
    setBusy(true);
    try {
      const d = await http.post(url ?? `/api/po/purchase-orders/${id}/${action}`, reqBody);
      fill(d);
      loadRevisions(d.id);
      loadAgreement(d.id, d.type);
      toast.add({ severity: 'success', summary: `${d.number}: ${d.status}` });
      return true;
    } catch (e) {
      setError(errorText(e));
      return false;
    } finally {
      setBusy(false);
    }
  };

  const ask = (kind, lineId = 0) => {
    setAskKind(kind);
    setAskLineId(lineId);
    setReason('');
    setAskOpen(true);
  };

  const confirmAsk = async () => {
    const rsn = reason.trim();
    if (askKind === 'amend') {
      setAskOpen(false);
      await save(rsn);
      return;
    }
    const ok = await (askKind === 'cancel'
      ? runAction('cancel', { reason: rsn })
      : askKind === 'close'
        ? runAction('close', { reason: rsn, final: false })
        : askKind === 'final'
          ? runAction('close', { reason: rsn, final: true })
          : askKind === 'emergency'
            ? runAction('submit', { emergency: true, reason: rsn })
            : runAction('', { reason: rsn }, `/api/po/purchase-orders/${id}/lines/${askLineId}/short-close`));
    if (ok) setAskOpen(false);
  };

  const send = async () => {
    try {
      const r = await http.post(`/api/po/purchase-orders/${id}/send`, null);
      toast.add(r.sent ? { severity: 'success', summary: 'Emailed to ' + r.to } : { severity: 'warn', summary: 'Not sent', detail: r.reason });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not send', detail: errorText(e) });
    }
  };

  const print = async () => {
    try {
      const blob = await http.get(`/api/po/purchase-orders/${id}/pdf`, { responseType: 'blob' });
      window.open(URL.createObjectURL(blob), '_blank');
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not print', detail: errorText(e) });
    }
  };

  return (
    <>
      <style>{`
        .po-lines { overflow-x: auto; }
        .po-lines table.ui-table td { vertical-align: top; }
        .po-min-item { min-width: 15rem; }
        .po-min-desc { min-width: 12rem; }
        .po-min-num { min-width: 7rem; }
        .po-totals { margin-inline-start: auto; width: 20rem; max-width: 100%; }
        .po-totals div { display: flex; justify-content: space-between; padding: .2rem 0; }
        .po-totals .grand { border-top: 1px solid var(--ui-border); font-weight: 700; }
        .po-bar { display: flex; flex-wrap: wrap; gap: .5rem; margin-top: 1rem; }
        .po-bar-bg { background: var(--ui-border); border-radius: 4px; height: .5rem; width: 8rem; overflow: hidden; }
        .po-bar-bg i { display: block; height: 100%; background: var(--ui-primary); }
        .po-muted { color: var(--ui-text-muted); font-size: .8rem; }
        ul.po-plain { margin: 0; padding-inline-start: 1.1rem; }
      `}</style>

      <PageHeader
        title={id ? `Purchase order ${po?.number ?? ''}` : 'New purchase order'}
        subtitle={
          po ? `${po.supplierName}${po.revision ? ` · revision ${po.revision}` : ''}${po.blanketNumber ? ` · release of ${po.blanketNumber}` : ''}` : ''
        }
      >
        {po && (
          <>
            <UiTag value={po.status} severity={poSeverity(po.status)} />
            {po.isEmergency && <UiTag value="Emergency" severity="danger" />}
          </>
        )}
      </PageHeader>

      {warnings.map(w => (
        <UiMessage key={w} severity="warn">{w}</UiMessage>
      ))}
      {error && <UiMessage severity="error">{error}</UiMessage>}

      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="po-ou">Operating unit</label>
            <UiSelect inputId="po-ou" options={ous} optionLabel="code" optionValue="id" value={ouId} onChange={handleOuChange} disabled={!!id} ariaLabel="Operating unit" />
          </div>
          <div className="field">
            <label htmlFor="po-type">Type</label>
            <UiSelect inputId="po-type" options={PO_TYPES} value={type} onChange={setType} disabled={!!id} ariaLabel="Order type" />
          </div>
          <div className="field">
            <label htmlFor="po-sup">Supplier</label>
            <UiAutocomplete
              inputId="po-sup"
              value={supplier}
              onChange={v => handleSupplierChange(v)}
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
            <label htmlFor="po-site">Site</label>
            <UiSelect inputId="po-site" options={sites} optionLabel="code" optionValue="id" value={siteId} onChange={setSiteId} disabled={!!id || !editable} ariaLabel="Supplier site" />
          </div>
          <div className="field">
            <label htmlFor="po-cur">Currency</label>
            <UiSelect inputId="po-cur" options={currencies} value={currency} onChange={setCurrency} disabled={!!id || !editable} placeholder="Supplier currency" showClear ariaLabel="Currency" />
            {po && po.currency !== po.functionalCurrency && (
              <span className="po-muted">
                Rate {fmtNumber(po.rate, '1.2-6')} to {po.functionalCurrency}
              </span>
            )}
          </div>
          <div className="field">
            <label htmlFor="po-terms">Payment terms</label>
            <UiSelect
              inputId="po-terms"
              options={terms}
              optionLabel="name"
              optionValue="id"
              value={paymentTermId}
              onChange={setPaymentTermId}
              disabled={!editable}
              showClear
              placeholder="Supplier default"
              ariaLabel="Payment terms"
            />
          </div>
          <div className="field">
            <label htmlFor="po-org">Default receiving organisation</label>
            <UiSelect inputId="po-org" options={orgsOfOu} optionLabel="name" optionValue="id" value={defaultOrg} onChange={setDefaultOrg} disabled={!editable} ariaLabel="Default receiving organisation" />
          </div>
          {type !== 'Standard' && (
            <>
              <div className="field">
                <label htmlFor="po-limit">Amount limit</label>
                <UiNumber inputId="po-limit" value={amountLimit} onChange={setAmountLimit} min={0} disabled={!editable} ariaLabel="Amount limit" />
              </div>
              <div className="field">
                <label htmlFor="po-end">Agreement end date</label>
                <input id="po-end" className="ui-input" type="date" value={endDate ?? ''} onChange={e => setEndDate(e.target.value || null)} disabled={!editable} />
              </div>
            </>
          )}
          <div className="field span-all">
            <label htmlFor="po-desc">Description</label>
            <input id="po-desc" className="ui-input" value={description} onChange={e => setDescription(e.target.value)} maxLength={500} disabled={!editable} />
          </div>
          <div className="field span-all">
            <label htmlFor="po-tc">Terms and conditions</label>
            <textarea id="po-tc" className="ui-textarea" rows={2} value={termsText} onChange={e => setTermsText(e.target.value)} maxLength={4000} disabled={!editable} />
          </div>
        </div>
      </div>

      <UiTabs value={tab} onValueChange={setTab}>
        <UiTab value="lines" label="Lines">
          <div className="po-lines">
            <div className="ui-table-wrap">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>#</th>
                    <th>Item</th>
                    <th>Description</th>
                    <th className="num">Qty</th>
                    <th>UOM</th>
                    <th className="num">Unit price</th>
                    <th>Tax code</th>
                    <th>Need by</th>
                    <th className="num">Amount</th>
                    <th className="num">VAT</th>
                    {id && <th>Status</th>}
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {lines.map((l, i) => (
                    <tr key={l.id ?? i}>
                      <td>{i + 1}</td>
                      <td className="po-min-item">
                        {editable && !l.id ? (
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
                          <b>{l.item?.code}</b>
                        )}
                      </td>
                      <td className="po-min-desc">
                        <input
                          className="ui-input"
                          value={l.description}
                          onChange={e => patch(i, { description: e.target.value })}
                          disabled={!editable || !!l.id}
                          aria-label="Line description"
                          maxLength={500}
                        />
                      </td>
                      <td className="num po-min-num">
                        <UiNumber
                          value={l.quantity}
                          onChange={v => patch(i, { quantity: v })}
                          min={0}
                          maxFractionDigits={4}
                          disabled={!editable || l.status !== 'Open'}
                          ariaLabel="Quantity"
                        />
                      </td>
                      <td>
                        <UiSelect
                          options={uoms}
                          optionLabel="code"
                          optionValue="id"
                          value={l.uomId}
                          onChange={v => patch(i, { uomId: v })}
                          disabled={!editable || !!l.id}
                          ariaLabel="Unit of measure"
                        />
                      </td>
                      <td className="num po-min-num">
                        <UiNumber
                          value={l.unitPrice}
                          onChange={v => patch(i, { unitPrice: v })}
                          min={0}
                          maxFractionDigits={6}
                          disabled={!editable || l.status !== 'Open' || !!l.blanketLineId}
                          ariaLabel="Unit price"
                        />
                      </td>
                      <td>
                        <UiSelect
                          options={taxCodes}
                          value={l.taxCode}
                          onChange={v => patch(i, { taxCode: v })}
                          showClear
                          placeholder="Default"
                          disabled={!editable}
                          ariaLabel="Tax code"
                        />
                      </td>
                      <td>
                        <input
                          className="ui-input"
                          type="date"
                          value={l.needByDate ?? ''}
                          onChange={e => patch(i, { needByDate: e.target.value || null })}
                          disabled={!editable}
                          aria-label="Need-by date"
                        />
                      </td>
                      <td className="num">{fmtNumber(preview(l).amount, '1.2-2')}</td>
                      <td className="num">{fmtNumber(l.id && !dirty ? l.taxAmount : preview(l).tax, '1.2-2')}</td>
                      {id && (
                        <td>
                          <UiTag value={l.status} severity={l.status === 'Open' ? 'info' : 'secondary'} />
                        </td>
                      )}
                      <td className="actions">
                        {editable && !l.id && <UiButton icon="trash" text severity="danger" ariaLabel="Remove line" onClick={() => remove(i)} />}
                        {editable && type === 'Standard' && <UiButton icon="sitemap" text ariaLabel="Distributions" onClick={() => openDist(i)} />}
                        {canShortClose && l.id && l.status === 'Open' && (
                          <UiButton label="Short-close" size="small" outlined onClick={() => ask('shortclose', l.id)} />
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
          {editable && <UiButton icon="plus" label="Add line" size="small" outlined onClick={add} />}
          <div className="po-totals">
            <div>
              <span>Subtotal</span>
              <span>{fmtNumber(totals.sub, '1.2-2')}</span>
            </div>
            <div>
              <span>VAT</span>
              <span>{fmtNumber(totals.tax, '1.2-2')}</span>
            </div>
            <div className="grand">
              <span>Total {po?.currency ?? currency ?? ''}</span>
              <span>{fmtNumber(totals.sub + totals.tax, '1.2-2')}</span>
            </div>
            {po && (
              <div className="po-muted">
                <span>Total {po.functionalCurrency}</span>
                <span>{fmtNumber(po.functionalTotal, '1.2-2')}</span>
              </div>
            )}
          </div>
        </UiTab>

        {id && type === 'Blanket' && (
          <UiTab value="agreement" label="Agreement">
            {agr && (
              <>
                <div className="kpis">
                  <div className="stat-card">
                    <span className="po-muted">Amount limit</span>
                    <b>
                      {fmtNumber(agr.amountLimit, '1.2-2')} {agr.currency}
                    </b>
                  </div>
                  <div className="stat-card">
                    <span className="po-muted">Released</span>
                    <b>{fmtNumber(agr.released, '1.2-2')}</b>
                  </div>
                  <div className="stat-card">
                    <span className="po-muted">Remaining</span>
                    <b>{fmtNumber(agr.remaining, '1.2-2')}</b>
                  </div>
                  <div className="stat-card">
                    <span className="po-muted">Valid until</span>
                    <b>{agr.agreementEndDate ?? 'open'}</b>
                    {agr.expired && <UiTag value="Expired" severity="danger" />}
                  </div>
                </div>
                <h3 className="card-title">Agreement lines</h3>
                <div className="ui-table-wrap">
                  <table className="ui-table">
                    <thead>
                      <tr>
                        <th>#</th>
                        <th>Item</th>
                        <th>Description</th>
                        <th>UOM</th>
                        <th className="num">Agreed price</th>
                        <th className="num">Agreed qty</th>
                        <th className="num">Released qty</th>
                        <th className="num">Released amount</th>
                        <th className="num">Remaining qty</th>
                      </tr>
                    </thead>
                    <tbody>
                      {agr.lines.map(l => (
                        <tr key={l.id}>
                          <td>{l.lineNumber}</td>
                          <td><b>{l.itemCode}</b></td>
                          <td>{l.description}</td>
                          <td>{l.uomCode}</td>
                          <td className="num">{fmtNumber(l.agreedPrice, '1.2-6')}</td>
                          <td className="num">{l.agreedQuantity === null ? 'No cap' : fmtNumber(l.agreedQuantity, '1.0-4')}</td>
                          <td className="num">{fmtNumber(l.releasedQuantity, '1.0-4')}</td>
                          <td className="num">{fmtNumber(l.releasedAmount, '1.2-2')}</td>
                          <td className="num">{l.remainingQuantity === null ? '-' : fmtNumber(l.remainingQuantity, '1.0-4')}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <h3 className="card-title">Releases</h3>
                <div className="ui-table-wrap">
                  <table className="ui-table">
                    <thead>
                      <tr>
                        <th>Number</th>
                        <th>Status</th>
                        <th className="num">Amount</th>
                        <th>Created</th>
                      </tr>
                    </thead>
                    <tbody>
                      {agr.releases.map(r => (
                        <tr key={r.id}>
                          <td>
                            <Link to={`/po/orders/${r.id}`}><b>{r.number}</b></Link>
                          </td>
                          <td><UiTag value={r.status} severity={poSeverity(r.status)} /></td>
                          <td className="num">{fmtNumber(r.subtotal, '1.2-2')}</td>
                          <td>{r.createdAt.slice(0, 10)}</td>
                        </tr>
                      ))}
                      {!agr.releases.length && (
                        <tr>
                          <td colSpan={4}>No releases yet.</td>
                        </tr>
                      )}
                    </tbody>
                  </table>
                </div>
                {po?.status === 'Approved' && auth.can('PO.PO_ENTER') && (
                  <div className="po-bar">
                    <UiButton label="Create release" icon="plus" onClick={openRelease} />
                  </div>
                )}
              </>
            )}
          </UiTab>
        )}

        {id && (
          <UiTab value="revisions" label="Revisions">
            <div className="ui-table-wrap">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Revision</th>
                    <th>Total</th>
                    <th>Reason</th>
                    <th>By</th>
                    <th>Date</th>
                    <th></th>
                  </tr>
                </thead>
                <tbody>
                  {revisions.map(r => (
                    <tr key={r.revision}>
                      <td>
                        {r.revision}
                        {r.pending && <UiTag value="Pending" severity="warn" />}
                      </td>
                      <td className="num">{fmtNumber(r.total, '1.2-2')}</td>
                      <td>{fmtLabel(r.changeReason)}</td>
                      <td>{r.createdBy}</td>
                      <td>{r.createdAt.slice(0, 10)}</td>
                      <td>
                        {r.revision > 0 && <UiButton label="Diff vs previous" size="small" outlined onClick={() => showDiff(r.revision - 1, r.revision)} />}
                      </td>
                    </tr>
                  ))}
                  {!revisions.length && (
                    <tr>
                      <td colSpan={6}>Revision 0 is recorded when the order is first approved.</td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
            {diff && (
              <>
                <h4>Changes</h4>
                <ul className="po-plain">
                  {diff.header.map(h => (
                    <li key={h.field}>
                      <b>{h.field}</b>: {String(h.from ?? '-')} → {String(h.to ?? '-')}
                    </li>
                  ))}
                  {diff.lines.map(l => (
                    <li key={l.lineNumber}>
                      Line {l.lineNumber} {l.change}
                      <ul className="po-plain">
                        {l.fields.map(f => (
                          <li key={f.field}>
                            <b>{f.field}</b>: {jsonFmt(f.from)} → {jsonFmt(f.to)}
                          </li>
                        ))}
                      </ul>
                    </li>
                  ))}
                  {!diff.header.length && !diff.lines.length && <li>No differences.</li>}
                </ul>
              </>
            )}
          </UiTab>
        )}

        {id && (
          <UiTab value="receipts" label="Receipts">
            <div className="ui-table-wrap">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>#</th>
                    <th>Description</th>
                    <th className="num">Ordered</th>
                    <th className="num">Received</th>
                    <th className="num">Accepted</th>
                    <th className="num">Rejected</th>
                    <th className="num">Delivered</th>
                    <th className="num">Billed</th>
                    <th>Progress</th>
                  </tr>
                </thead>
                <tbody>
                  {lines.map((l, i) => (
                    <tr key={l.id ?? i}>
                      <td>{i + 1}</td>
                      <td>{l.description}</td>
                      <td className="num">{fmtNumber(l.quantity, '1.0-4')}</td>
                      <td className="num">{fmtNumber(l.quantityReceived, '1.0-4')}</td>
                      <td className="num">{fmtNumber(l.quantityAccepted, '1.0-4')}</td>
                      <td className="num">{fmtNumber(l.quantityRejected, '1.0-4')}</td>
                      <td className="num">{fmtNumber(l.quantityDelivered, '1.0-4')}</td>
                      <td className="num">{fmtNumber(l.quantityBilled, '1.0-4')}</td>
                      <td>
                        <div
                          className="po-bar-bg"
                          role="progressbar"
                          aria-valuenow={progressPct(l.quantityReceived, l.quantity ?? 0)}
                          aria-valuemin={0}
                          aria-valuemax={100}
                          aria-label="Received"
                        >
                          <i style={{ width: `${progressPct(l.quantityReceived, l.quantity ?? 0)}%` }} />
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {(po?.requisitions?.length ?? 0) > 0 && (
              <p className="po-muted">
                Requisitions:{' '}
                {po.requisitions.map(r => (
                  <span key={r.requisitionLineId}>
                    {r.number}/{r.lineNumber}{' '}
                  </span>
                ))}
              </p>
            )}
          </UiTab>
        )}

        {id && (
          <UiTab value="files" label="Attachments">
            <Attachments entityType="PO" entityId={id} />
          </UiTab>
        )}

        {id && (
          <UiTab value="history" label="Approval history">
            {(po?.history ?? []).map(h => (
              <div key={h.instanceId}>
                <p>
                  <b>{fmtLabel(h.status)}</b> · {fmtNumber(h.amount, '1.2-2')} · submitted by {h.submittedBy}
                  {h.emergency && <span> · emergency: {fmtLabel(h.reason)}</span>}
                </p>
                <ul className="po-plain">
                  {h.steps.map(s => (
                    <li key={s.seq}>
                      {s.seq}. {s.approver}: {fmtLabel(s.status)}
                      {s.comment ? ` (${s.comment})` : ''}
                    </li>
                  ))}
                </ul>
              </div>
            ))}
            {!(po?.history?.length ?? 0) && <p className="po-muted">No approval workflow has run for this order.</p>}
          </UiTab>
        )}
      </UiTabs>

      {auth.can('PO.PO_ENTER') ? (
        <div className="po-bar">
          {editable && (
            <>
              <UiButton label="Save" icon="save" loading={busy} onClick={() => save()} />
              {id && acts.submit && (
                <>
                  <UiButton label="Submit for approval" icon="send" severity="success" loading={busy} disabled={dirty} onClick={() => runAction('submit', {})} />
                  {auth.can('PO.EMERGENCY') && <UiButton label="Emergency approve" icon="bolt" severity="danger" outlined onClick={() => ask('emergency')} />}
                </>
              )}
            </>
          )}
          {acts.amend && (
            <UiButton
              label="Amend"
              icon="pencil"
              outlined
              onClick={() => {
                setAmending(true);
                setTab('lines');
              }}
            />
          )}
          {acts.cancel && <UiButton label="Cancel order" icon="ban" severity="danger" outlined onClick={() => ask('cancel')} />}
          {acts.close && <UiButton label="Close" icon="lock" severity="secondary" outlined onClick={() => ask('close')} />}
          {acts.finalClose && <UiButton label="Finally close" icon="lock" severity="secondary" outlined onClick={() => ask('final')} />}
          {acts.send && <UiButton label="Email to supplier" icon="envelope" severity="secondary" outlined onClick={send} />}
          {id && <UiButton label="Print PDF" icon="print" severity="secondary" outlined onClick={print} />}
        </div>
      ) : (
        id && (
          <div className="po-bar">
            <UiButton label="Print PDF" icon="print" severity="secondary" outlined onClick={print} />
          </div>
        )
      )}

      <UiDialog
        header="Distributions"
        visible={distOpen}
        onVisibleChange={setDistOpen}
        width="min(60rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDistOpen(false)} />
            <UiButton label="Apply" disabled={!!distProblem} onClick={applyDist} />
          </>
        }
      >
        <div className="ui-table-wrap">
          <table className="ui-table">
            <thead>
              <tr>
                <th className="num">Qty</th>
                <th>Destination</th>
                <th>Organisation</th>
                <th>Sub-inventory</th>
                <th className="num">Charge account id</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {distRows.map((d, k) => (
                <tr key={k}>
                  <td className="num">
                    <UiNumber value={d.quantity} onChange={v => patchDist(k, { quantity: v })} min={0} maxFractionDigits={4} ariaLabel="Distribution quantity" />
                  </td>
                  <td>
                    <UiSelect options={DEST_TYPES} value={d.destinationType} onChange={v => patchDist(k, { destinationType: v })} ariaLabel="Destination type" />
                  </td>
                  <td>
                    <UiSelect
                      options={orgsOfOu}
                      optionLabel="name"
                      optionValue="id"
                      value={d.destinationOrgId}
                      onChange={v => patchDist(k, { destinationOrgId: v, subInventoryId: null })}
                      showClear
                      disabled={d.destinationType === 'Expense'}
                      ariaLabel="Organisation"
                    />
                  </td>
                  <td>
                    <UiSelect
                      options={subsFor(d.destinationOrgId)}
                      optionLabel="code"
                      optionValue="id"
                      value={d.subInventoryId}
                      onChange={v => patchDist(k, { subInventoryId: v })}
                      showClear
                      disabled={d.destinationType === 'Expense'}
                      ariaLabel="Sub-inventory"
                    />
                  </td>
                  <td className="num">
                    <UiNumber value={d.chargeAccountId} onChange={v => patchDist(k, { chargeAccountId: v })} useGrouping={false} placeholder="Default" ariaLabel="Charge account id" />
                  </td>
                  <td>
                    <UiButton icon="trash" text severity="danger" ariaLabel="Remove distribution" onClick={() => removeDist(k)} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <UiButton icon="plus" label="Add distribution" size="small" outlined onClick={addDist} />
        {distProblem && <UiMessage severity="warn">{distProblem}</UiMessage>}
      </UiDialog>

      <UiDialog
        header="Create release"
        visible={relOpen}
        onVisibleChange={setRelOpen}
        width="min(56rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setRelOpen(false)} />
            <UiButton label="Create release" loading={busy} disabled={!relReady} onClick={createRelease} />
          </>
        }
      >
        <p className="po-muted">Prices come from the agreement. Enter the quantity to release per line.</p>
        <div className="ui-table-wrap">
          <table className="ui-table">
            <thead>
              <tr>
                <th>Item</th>
                <th>Description</th>
                <th className="num">Agreed price</th>
                <th className="num">Remaining qty</th>
                <th className="num">Release qty</th>
                <th>Need by</th>
              </tr>
            </thead>
            <tbody>
              {relRows.map((r, k) => (
                <tr key={r.line.id}>
                  <td><b>{r.line.itemCode}</b></td>
                  <td>{r.line.description}</td>
                  <td className="num">{fmtNumber(r.line.agreedPrice, '1.2-6')}</td>
                  <td className="num">{r.line.remainingQuantity === null ? 'No cap' : fmtNumber(r.line.remainingQuantity, '1.0-4')}</td>
                  <td className="num">
                    <UiNumber value={r.qty} onChange={v => patchRel(k, { qty: v })} min={0} maxFractionDigits={4} ariaLabel="Release quantity" />
                  </td>
                  <td>
                    <input className="ui-input" type="date" value={r.needBy ?? ''} onChange={e => patchRel(k, { needBy: e.target.value || null })} aria-label="Need-by date" />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {relError && <UiMessage severity="error">{relError}</UiMessage>}
      </UiDialog>

      <UiDialog
        header={reasonHeader}
        visible={askOpen}
        onVisibleChange={setAskOpen}
        width="min(32rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setAskOpen(false)} />
            <UiButton label="Confirm" loading={busy} disabled={!reason.trim()} onClick={confirmAsk} />
          </>
        }
      >
        <div className="field">
          <label htmlFor="po-reason">Reason</label>
          <input id="po-reason" className="ui-input" value={reason} onChange={e => setReason(e.target.value)} maxLength={500} />
        </div>
      </UiDialog>
    </>
  );
}
