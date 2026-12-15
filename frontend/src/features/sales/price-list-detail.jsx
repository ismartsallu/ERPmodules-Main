import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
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
  UiTableWrap,
  UiTag,
  fmtNumber,
  useToast,
} from '@/components/ui';
import { today } from './om-util';

/** One price list: header, price lines with breaks (add / edit / end-date) and copy with uplift. */
export function PriceListDetail() {
  const { id } = useParams();
  const navigate = useNavigate();
  const auth = useAuth();
  const toast = useToast();

  const [d, setD] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [lineError, setLineError] = useState('');
  const canEdit = auth.can('OM.PRICE_LIST');
  const [currencies, setCurrencies] = useState([]);
  const [uoms, setUoms] = useState([]);
  const [items, setItems] = useState([]);

  const [code, setCode] = useState('');
  const [name, setName] = useState('');
  const [currency, setCurrency] = useState('SAR');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');

  const [lineOpen, setLineOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [item, setItem] = useState(null);
  const [uomId, setUomId] = useState(null);
  const [minQty, setMinQty] = useState(0);
  const [price, setPrice] = useState(null);
  const [lineFrom, setLineFrom] = useState(() => today());
  const [lineTo, setLineTo] = useState('');

  const [endOpen, setEndOpen] = useState(false);
  const [ending, setEnding] = useState(null);
  const [endDate, setEndDate] = useState('');

  const [copyOpen, setCopyOpen] = useState(false);
  const [cpCode, setCpCode] = useState('');
  const [cpName, setCpName] = useState('');
  const [cpUplift, setCpUplift] = useState(0);
  const [cpFrom, setCpFrom] = useState(() => today());

  const set = useCallback(r => {
    setD(r);
    breadcrumbService.setDetail(r.code);
    setCode(r.code);
    setName(r.name);
    setCurrency(r.currency);
    setFrom(r.effectiveFrom);
    setTo(r.effectiveTo ?? '');
  }, []);

  const load = useCallback(async () => {
    try {
      set(await http.get(`/api/om/price-lists/${id}`));
    } catch (e) {
      setError(errorText(e));
    }
  }, [id, set]);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    http
      .get('/api/org/currencies')
      .then(v => setCurrencies(v.map(c => c.code)))
      .catch(() => undefined);
    http
      .get('/api/inv/uoms')
      .then(setUoms)
      .catch(() => undefined);
  }, []);

  const run = async (fn, after, errorSink = setError) => {
    setBusy(true);
    errorSink('');
    try {
      set(await fn());
      after?.();
    } catch (e) {
      errorSink(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const saveHeader = () => {
    const p = d;
    return run(
      () =>
        http.put(`/api/om/price-lists/${p.id}`, {
          code,
          name,
          currency,
          customerId: p.customerId,
          effectiveFrom: from,
          effectiveTo: to || null,
          isActive: p.isActive,
        }),
      () => toast.add({ severity: 'success', summary: 'Price list saved' }),
    );
  };

  const toggle = () => {
    const p = d;
    return run(() => http.post(`/api/om/price-lists/${p.id}/${p.isActive ? 'deactivate' : 'activate'}`, {}));
  };

  const searchItems = async q => {
    try {
      const r = await http.get('/api/inv/items', { params: { q, pageSize: '15' } });
      setItems(r.rows.map(x => ({ ...x, label: `${x.code} - ${x.description}` })));
    } catch {
      setItems([]);
    }
  };

  const onItem = v => {
    const nextItem = v && typeof v === 'object' ? v : null;
    setItem(nextItem);
    if (nextItem && !editing) {
      setUomId(prev => nextItem.primaryUomId ?? prev);
    }
  };

  const openLine = l => {
    setEditing(l);
    setLineError('');
    setItem(l ? { id: l.itemId, code: l.itemCode, description: l.itemDescription, label: `${l.itemCode} - ${l.itemDescription}` } : null);
    setUomId(l?.uomId ?? null);
    setMinQty(l?.minQuantity ?? 0);
    setPrice(l?.unitPrice ?? null);
    setLineFrom(l?.effectiveFrom ?? (d.effectiveFrom > today() ? d.effectiveFrom : today()));
    setLineTo(l?.effectiveTo ?? d.effectiveTo ?? '');
    setLineOpen(true);
  };

  const saveLine = () => {
    const body = {
      itemId: item.id,
      uomId,
      minQuantity: minQty ?? 0,
      unitPrice: price,
      effectiveFrom: lineFrom,
      effectiveTo: lineTo || null,
    };
    const listId = d.id;
    const e = editing;
    return run(
      () => (e ? http.put(`/api/om/price-lists/${listId}/lines/${e.id}`, body) : http.post(`/api/om/price-lists/${listId}/lines`, body)),
      () => setLineOpen(false),
      setLineError,
    );
  };

  const openEnd = l => {
    setEnding(l);
    setEndDate(today() < l.effectiveFrom ? l.effectiveFrom : today());
    setLineError('');
    setEndOpen(true);
  };

  const saveEnd = () => {
    const l = ending;
    return run(
      () => http.post(`/api/om/price-lists/${d.id}/lines/${l.id}/end-date`, { effectiveTo: endDate }),
      () => setEndOpen(false),
      setLineError,
    );
  };

  const openCopy = () => {
    const p = d;
    setCpCode(`${p.code}-COPY`);
    setCpName(`${p.name} (copy)`);
    setCpUplift(0);
    setCpFrom(today());
    setLineError('');
    setCopyOpen(true);
  };

  const copy = async () => {
    setBusy(true);
    setLineError('');
    try {
      const r = await http.post(`/api/om/price-lists/${d.id}/copy`, {
        code: cpCode,
        name: cpName,
        upliftPercent: cpUplift ?? 0,
        effectiveFrom: cpFrom,
      });
      setCopyOpen(false);
      navigate(`/om/price-lists/${r.id}`);
    } catch (e) {
      setLineError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title={`Price list ${d?.code ?? ''}`} subtitle={d?.name ?? ''}>
        {d && (
          <>
            <UiTag value={d.isActive ? 'Active' : 'Inactive'} severity={d.isActive ? 'success' : 'secondary'} />
            {canEdit && (
              <>
                <UiButton label="Copy" icon="copy" severity="secondary" outlined onClick={openCopy} />
                <UiButton
                  label={d.isActive ? 'Deactivate' : 'Activate'}
                  severity="secondary"
                  outlined
                  loading={busy}
                  onClick={toggle}
                />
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
                <label htmlFor="pld-code">Code</label>
                <input
                  id="pld-code"
                  className="ui-input"
                  value={code}
                  onChange={e => setCode(e.target.value)}
                  maxLength={30}
                  disabled={!canEdit}
                />
              </div>
              <div className="field span-2">
                <label htmlFor="pld-name">Name</label>
                <input
                  id="pld-name"
                  className="ui-input"
                  value={name}
                  onChange={e => setName(e.target.value)}
                  maxLength={150}
                  disabled={!canEdit}
                />
              </div>
              <div className="field">
                <label htmlFor="pld-cur">Currency</label>
                <UiSelect
                  inputId="pld-cur"
                  options={currencies}
                  value={currency}
                  onChange={setCurrency}
                  disabled={!canEdit}
                  ariaLabel="Currency"
                />
              </div>
              <div className="field">
                <label htmlFor="pld-from">Effective from</label>
                <input
                  id="pld-from"
                  className="ui-input"
                  type="date"
                  value={from}
                  onChange={e => setFrom(e.target.value)}
                  disabled={!canEdit}
                />
              </div>
              <div className="field">
                <label htmlFor="pld-to">Effective to</label>
                <input
                  id="pld-to"
                  className="ui-input"
                  type="date"
                  value={to}
                  onChange={e => setTo(e.target.value)}
                  disabled={!canEdit}
                />
              </div>
              <div className="field span-all">
                <label>Customer</label>
                <span>{d.customer ?? 'All customers (general list)'}</span>
              </div>
            </div>
            {canEdit && (
              <div className="form-actions">
                <UiButton label="Save header" loading={busy} onClick={saveHeader} />
              </div>
            )}
          </div>

          <div className="surface-card">
            <div className="section-head">
              <h3 className="card-title">Price lines</h3>
              {canEdit && <UiButton label="Add price" icon="plus" onClick={() => openLine(null)} />}
            </div>
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Item</th>
                    <th>UOM</th>
                    <th className="num">From quantity</th>
                    <th className="num">Unit price</th>
                    <th>From</th>
                    <th>To</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {d.lines.length === 0 ? (
                    <tr>
                      <td colSpan={7}>
                        <EmptyState title="No prices yet" message="Add the first item price to this list." />
                      </td>
                    </tr>
                  ) : (
                    d.lines.map(l => (
                      <tr key={l.id}>
                        <td>
                          <b className="whitespace-nowrap">{l.itemCode}</b> {l.itemDescription}
                        </td>
                        <td>{l.uom}</td>
                        <td className="num">{fmtNumber(l.minQuantity, '1.0-4')}</td>
                        <td className="num">{fmtNumber(l.unitPrice, '1.2-6')}</td>
                        <td>{l.effectiveFrom}</td>
                        <td>{l.effectiveTo}</td>
                        <td className="actions">
                          {canEdit && (
                            <>
                              <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit price" onClick={() => openLine(l)} />
                              {!l.effectiveTo && (
                                <UiButton label="End" text severity="secondary" ariaLabel="End-date price" onClick={() => openEnd(l)} />
                              )}
                            </>
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </div>
        </>
      )}

      <UiDialog
        header={editing ? 'Edit price' : 'Add price'}
        visible={lineOpen}
        onVisibleChange={setLineOpen}
        width="min(34rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setLineOpen(false)} />
            <UiButton
              label="Save"
              loading={busy}
              disabled={!item || !uomId || price === null || !lineFrom}
              onClick={saveLine}
            />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field span-all">
            <label htmlFor="plr-item">
              Item<span className="req">*</span>
            </label>
            <UiAutocomplete
              inputId="plr-item"
              value={item}
              onChange={onItem}
              suggestions={items}
              optionLabel="label"
              forceSelection
              completeMethod={searchItems}
              disabled={!!editing}
              placeholder="Item code or description"
              ariaLabel="Item"
            />
          </div>
          <div className="field">
            <label htmlFor="plr-uom">
              UOM<span className="req">*</span>
            </label>
            <UiSelect
              inputId="plr-uom"
              options={uoms}
              optionLabel="code"
              optionValue="id"
              value={uomId}
              onChange={setUomId}
              disabled={!!editing}
              ariaLabel="Unit of measure"
            />
          </div>
          <div className="field">
            <label htmlFor="plr-min">From quantity</label>
            <UiNumber inputId="plr-min" value={minQty} onChange={setMinQty} min={0} maxFractionDigits={4} ariaLabel="Minimum quantity" />
          </div>
          <div className="field">
            <label htmlFor="plr-price">
              Unit price<span className="req">*</span>
            </label>
            <UiNumber inputId="plr-price" value={price} onChange={setPrice} min={0} maxFractionDigits={6} ariaLabel="Unit price" />
          </div>
          <div className="field">
            <label htmlFor="plr-from">
              Effective from<span className="req">*</span>
            </label>
            <input id="plr-from" className="ui-input" type="date" value={lineFrom} onChange={e => setLineFrom(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="plr-to">Effective to</label>
            <input id="plr-to" className="ui-input" type="date" value={lineTo} onChange={e => setLineTo(e.target.value)} />
          </div>
        </div>
        {lineError && <UiMessage severity="error">{lineError}</UiMessage>}
      </UiDialog>

      <UiDialog
        header="End-date price"
        visible={endOpen}
        onVisibleChange={setEndOpen}
        width="min(26rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setEndOpen(false)} />
            <UiButton label="End price" loading={busy} disabled={!endDate} onClick={saveEnd} />
          </>
        }
      >
        <p>
          {ending?.itemCode} from quantity {ending?.minQuantity}: last day of this price.
        </p>
        <div className="field">
          <label htmlFor="end-date">Effective to</label>
          <input id="end-date" className="ui-input" type="date" value={endDate} onChange={e => setEndDate(e.target.value)} />
        </div>
        {lineError && <UiMessage severity="error">{lineError}</UiMessage>}
      </UiDialog>

      <UiDialog
        header="Copy price list"
        visible={copyOpen}
        onVisibleChange={setCopyOpen}
        width="min(30rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setCopyOpen(false)} />
            <UiButton label="Copy" loading={busy} disabled={!cpCode || !cpName || !cpFrom} onClick={copy} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field">
            <label htmlFor="cp-code">
              New code<span className="req">*</span>
            </label>
            <input id="cp-code" className="ui-input" value={cpCode} onChange={e => setCpCode(e.target.value)} maxLength={30} />
          </div>
          <div className="field">
            <label htmlFor="cp-up">Uplift %</label>
            <UiNumber
              inputId="cp-up"
              value={cpUplift}
              onChange={setCpUplift}
              min={-99}
              max={1000}
              maxFractionDigits={2}
              ariaLabel="Uplift percent"
            />
            <small className="hint">Negative reduces prices.</small>
          </div>
          <div className="field span-all">
            <label htmlFor="cp-name">
              New name<span className="req">*</span>
            </label>
            <input id="cp-name" className="ui-input" value={cpName} onChange={e => setCpName(e.target.value)} maxLength={150} />
          </div>
          <div className="field">
            <label htmlFor="cp-from">
              Effective from<span className="req">*</span>
            </label>
            <input id="cp-from" className="ui-input" type="date" value={cpFrom} onChange={e => setCpFrom(e.target.value)} />
            <small className="hint">Prices still open on this date are copied.</small>
          </div>
        </div>
        {lineError && <UiMessage severity="error">{lineError}</UiMessage>}
      </UiDialog>
    </>
  );
}
