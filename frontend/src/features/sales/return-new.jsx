import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiAutocomplete, UiButton, UiMessage, UiNumber, UiSelect, UiTableWrap, fmtNumber, useToast } from '@/components/ui';

const MODES = [
  { label: 'Against a shipped order', value: 'ref' },
  { label: 'No-reference return', value: 'free' },
];

/** New return: pick customer, a shipped order and the lines to send back; or a no-reference return with an explicit price. */
export function ReturnNew() {
  const navigate = useNavigate();
  const toast = useToast();

  const [mode, setMode] = useState('ref');
  const [customer, setCustomerState] = useState(null);
  const [found, setFound] = useState([]);
  const [orders, setOrders] = useState([]);
  const [orderId, setOrderId] = useState(null);
  const [lines, setLines] = useState([]);
  const [free, setFree] = useState([{ item: null, qty: 1, price: 0, reason: '' }]);
  const [items, setItems] = useState([]);
  const [description, setDescription] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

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

  const setCustomer = async c => {
    const cust = c && typeof c === 'object' ? c : null;
    setCustomerState(cust);
    setOrderId(null);
    setLines([]);
    setOrders([]);
    if (!cust) return;
    try {
      const r = await http.get(`/api/om/customers/${cust.id}/orders`, { params: { pageSize: '50' } });
      setOrders(r.rows.filter(o => o.category === 'Order' && (o.status === 'Booked' || o.status === 'Closed')));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load orders', detail: errorText(e) });
    }
  };

  const loadLines = async nextOrderId => {
    if (!nextOrderId) {
      setLines([]);
      return;
    }
    try {
      const r = await http.get(`/api/om/orders/${nextOrderId}/returnable-lines`);
      setLines(r.map(l => ({ ...l, qty: 0, reason: '' })));
    } catch (e) {
      setLines([]);
      toast.add({ severity: 'error', summary: 'Could not load lines', detail: errorText(e) });
    }
  };

  const patchLine = (lineId, p) => setLines(ls => ls.map(l => (l.id === lineId ? { ...l, ...p } : l)));
  const patchFree = (i, p) => setFree(ls => ls.map((l, k) => (k === i ? { ...l, ...p } : l)));
  const addFree = () => setFree(ls => [...ls, { item: null, qty: 1, price: 0, reason: '' }]);
  const removeFree = i => setFree(ls => ls.filter((_, k) => k !== i));

  const save = async () => {
    setError('');
    const cust = customer;
    if (!cust) {
      setError('Choose a customer.');
      return;
    }
    let body;
    if (mode === 'ref') {
      const picked = lines.filter(l => l.qty > 0);
      if (!orderId || picked.length === 0) {
        setError('Choose an order and enter a quantity on at least one line.');
        return;
      }
      if (picked.some(l => !l.reason.trim())) {
        setError('A reason is required on every line you return.');
        return;
      }
      body = {
        orderId,
        description: description || null,
        lines: picked.map(l => ({ orderLineId: l.id, quantity: l.qty, reason: l.reason.trim() })),
      };
    } else {
      const rows = free.filter(l => l.item);
      if (rows.length === 0 || rows.some(l => l.qty <= 0 || !l.reason.trim())) {
        setError('Every line needs an item, a quantity and a reason.');
        return;
      }
      body = {
        customerId: cust.id,
        description: description || null,
        lines: rows.map(l => ({ itemId: l.item.id, quantity: l.qty, unitPrice: l.price, reason: l.reason.trim() })),
      };
    }
    setBusy(true);
    try {
      const r = await http.post('/api/om/returns', body);
      navigate(`/om/returns/${r.id}`);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="New return" subtitle="Return material authorisation (RMA)" />
      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="rn-mode">Return type</label>
            <UiSelect
              inputId="rn-mode"
              options={MODES}
              optionLabel="label"
              optionValue="value"
              value={mode}
              onChange={setMode}
              ariaLabel="Return type"
            />
          </div>
          <div className="field">
            <label htmlFor="rn-cust">
              Customer<span className="req">*</span>
            </label>
            <UiAutocomplete
              inputId="rn-cust"
              value={customer}
              onChange={setCustomer}
              suggestions={found}
              optionLabel="label"
              forceSelection
              completeMethod={searchCustomers}
              placeholder="Search customer"
              ariaLabel="Customer"
            />
          </div>
          {mode === 'ref' && (
            <div className="field">
              <label htmlFor="rn-order">
                Shipped order<span className="req">*</span>
              </label>
              <UiSelect
                inputId="rn-order"
                options={orders}
                optionLabel="number"
                optionValue="id"
                value={orderId}
                onChange={v => {
                  setOrderId(v);
                  loadLines(v);
                }}
                disabled={!customer}
                placeholder="Choose an order"
                ariaLabel="Shipped order"
              />
            </div>
          )}
          <div className="field span-all">
            <label htmlFor="rn-desc">Description</label>
            <input
              id="rn-desc"
              className="ui-input"
              value={description}
              onChange={e => setDescription(e.target.value)}
              maxLength={500}
            />
          </div>
        </div>
      </div>

      {mode === 'ref' ? (
        <div className="surface-card">
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>#</th>
                  <th>Item</th>
                  <th>UOM</th>
                  <th className="num">Shipped</th>
                  <th className="num">Returnable</th>
                  <th>Invoice</th>
                  <th className="num">Return quantity</th>
                  <th className="min-w-56">Reason</th>
                </tr>
              </thead>
              <tbody>
                {lines.length === 0 ? (
                  <tr>
                    <td colSpan={8}>
                      <EmptyState title="No lines" message="Choose a customer and a shipped order to see the lines that can be returned." />
                    </td>
                  </tr>
                ) : (
                  lines.map(l => (
                    <tr key={l.id}>
                      <td>{l.lineNumber}</td>
                      <td>
                        <b>{l.itemCode}</b>
                        <br />
                        <span className="text-muted">{l.description}</span>
                      </td>
                      <td>{l.uom}</td>
                      <td className="num">{fmtNumber(l.shipped, '1.0-4')}</td>
                      <td className="num">{fmtNumber(l.returnable, '1.0-4')}</td>
                      <td>{l.invoiceNumber}</td>
                      <td className="num">
                        <UiNumber
                          value={l.qty}
                          onChange={v => patchLine(l.id, { qty: v ?? 0 })}
                          min={0}
                          max={l.returnable}
                          maxFractionDigits={4}
                          disabled={l.returnable <= 0}
                          ariaLabel="Return quantity"
                        />
                      </td>
                      <td>
                        <input
                          className="ui-input"
                          value={l.reason}
                          onChange={e => patchLine(l.id, { reason: e.target.value })}
                          maxLength={500}
                          disabled={l.returnable <= 0}
                          aria-label="Return reason"
                        />
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </div>
      ) : (
        <div className="surface-card">
          <UiMessage severity="warn">
            No-reference returns are not tied to an invoice: enter the credit price yourself. The credit memo is raised without an invoice
            reference.
          </UiMessage>
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th className="min-w-56">Item</th>
                  <th className="num">Quantity</th>
                  <th className="num">Unit price</th>
                  <th className="min-w-56">Reason</th>
                  <th className="actions"></th>
                </tr>
              </thead>
              <tbody>
                {free.map((l, i) => (
                  <tr key={i}>
                    <td>
                      <UiAutocomplete
                        value={l.item}
                        onChange={v => patchFree(i, { item: v && typeof v === 'object' ? v : null })}
                        suggestions={items}
                        optionLabel="label"
                        forceSelection
                        completeMethod={searchItems}
                        placeholder="Search item"
                        ariaLabel="Item"
                      />
                    </td>
                    <td className="num">
                      <UiNumber
                        value={l.qty}
                        onChange={v => patchFree(i, { qty: v ?? 0 })}
                        min={0}
                        maxFractionDigits={4}
                        ariaLabel="Quantity"
                      />
                    </td>
                    <td className="num">
                      <UiNumber
                        value={l.price}
                        onChange={v => patchFree(i, { price: v ?? 0 })}
                        min={0}
                        maxFractionDigits={6}
                        ariaLabel="Unit price"
                      />
                    </td>
                    <td>
                      <input
                        className="ui-input"
                        value={l.reason}
                        onChange={e => patchFree(i, { reason: e.target.value })}
                        maxLength={500}
                        aria-label="Return reason"
                      />
                    </td>
                    <td className="actions">
                      <UiButton icon="trash" severity="danger" text ariaLabel="Remove line" onClick={() => removeFree(i)} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </UiTableWrap>
          <UiButton label="Add line" icon="plus" severity="secondary" outlined onClick={addFree} />
        </div>
      )}

      {error && <UiMessage severity="error">{error}</UiMessage>}
      <div className="form-actions">
        <UiButton label="Cancel" severity="secondary" text onClick={() => navigate('/om/returns')} />
        <UiButton label="Create return" loading={busy} onClick={save} />
      </div>
    </>
  );
}
