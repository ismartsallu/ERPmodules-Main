import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiMessage, UiSelect, UiTab, UiTableWrap, UiTabs, UiTag, fmtNumber, useToast } from '@/components/ui';
import { FulfilDialogs } from './fulfil-dialogs';
import { deliverySeverity, downloadDeliveryDoc } from './fulfil-util';

const STATUSES = ['PickReleased', 'Picked', 'Shipped', 'Cancelled'];

/** Shipping workbench: ready-to-release lines, deliveries (pick confirm, ship, documents), backorders and shipments still to be invoiced. */
export function Shipping() {
  const auth = useAuth();
  const toast = useToast();
  const dlgRef = useRef(null);

  const canShip = auth.can('OM.SHIP');
  const [tab, setTab] = useState('ready');
  const [orgs, setOrgs] = useState([]);
  const [warehouseId, setWarehouseId] = useState(null);
  const [status, setStatus] = useState(null);
  const [ready, setReady] = useState([]);
  const [deliveries, setDeliveries] = useState([]);
  const [backorders, setBackorders] = useState([]);
  const [uninvoiced, setUninvoiced] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const wh = whId => (whId ? { warehouseId: String(whId) } : {});

  const loadDeliveries = useCallback(
    async (spin = true, whId = warehouseId, st = status) => {
      if (spin) setLoading(true);
      const params = { pageSize: '100', ...wh(whId) };
      if (st) params.status = st;
      try {
        const res = await http.get('/api/om/deliveries', { params });
        setDeliveries(res.rows);
      } catch (e) {
        setDeliveries([]);
        toast.add({ severity: 'error', summary: 'Could not load deliveries', detail: errorText(e) });
      } finally {
        if (spin) setLoading(false);
      }
    },
    [warehouseId, status, toast],
  );

  const reload = useCallback(
    async (whId = warehouseId, st = status) => {
      setLoading(true);
      try {
        const params = wh(whId);
        const [r, b, u] = await Promise.all([
          http.get('/api/om/ready-to-release', { params }),
          http.get('/api/om/backorders', { params }),
          http.get('/api/om/uninvoiced-shipments'),
        ]);
        setReady(r);
        setBackorders(b);
        setUninvoiced(u);
        await loadDeliveries(false, whId, st);
      } catch (e) {
        toast.add({ severity: 'error', summary: 'Could not load shipping data', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [warehouseId, status, loadDeliveries, toast],
  );

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const allOrgs = await http.get('/api/inv/orgs');
        if (active) setOrgs(allOrgs.filter(o => !o.isItemMaster));
      } catch {
        if (active) setOrgs([]);
      }
      if (active) await reload(null, null);
    })();
    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const post = async (url, body, done) => {
    setBusy(true);
    setError('');
    try {
      const r = await http.post(url, body);
      toast.add({ severity: 'success', summary: done(r) });
      await reload(warehouseId, status);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const release = orderId =>
    post(
      '/api/om/pick-release',
      { orderId },
      r => `${r.deliveries.length} delivery created${r.backorderedLines ? `, ${r.backorderedLines} line(s) backordered` : ''}`,
    );

  const releaseWarehouse = () =>
    post(
      '/api/om/pick-release',
      { warehouseId },
      r => `${r.deliveries.length} deliveries created${r.backorderedLines ? `, ${r.backorderedLines} line(s) backordered` : ''}`,
    );

  const allocate = () => post('/api/om/backorders/allocate', { warehouseId }, r => `${r.allocatedLines} line(s) allocated`);

  const retry = u => post(`/api/om/deliveries/${u.id}/invoice`, {}, r => `Invoice ${r.invoiceNumber} created`);

  const doc = async (d, kind) => {
    const err = await downloadDeliveryDoc(d.id, kind, d.number);
    if (err) toast.add({ severity: 'error', summary: 'Could not download the document', detail: err });
  };

  return (
    <>
      <PageHeader title="Shipping" subtitle="Pick, ship and invoice customer orders" />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="sw-wh">Warehouse</label>
          <UiSelect
            inputId="sw-wh"
            options={orgs}
            optionLabel="name"
            optionValue="id"
            value={warehouseId}
            onChange={v => {
              setWarehouseId(v);
              reload(v, status);
            }}
            showClear
            placeholder="All warehouses"
            ariaLabel="Warehouse"
          />
        </div>
      </section>
      <div className="surface-card">
        <UiTabs value={tab} onValueChange={setTab}>
          <UiTab value="ready" label="Ready to release" icon="inbox">
            {canShip && (
              <div className="toolbar">
                <UiButton
                  label="Release all shown"
                  icon="play"
                  loading={busy}
                  disabled={!warehouseId || !ready.length}
                  onClick={releaseWarehouse}
                />
                <span className="text-muted">Choose a warehouse to release everything that is booked and not on hold.</span>
              </div>
            )}
            <UiTableWrap loading={loading}>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Order</th>
                    <th>Customer</th>
                    <th>#</th>
                    <th>Item</th>
                    <th className="num">Open quantity</th>
                    <th className="num">Reserved</th>
                    <th>Due</th>
                    <th>Status</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {ready.length === 0 ? (
                    <tr>
                      <td colSpan={9}>
                        <EmptyState title="Nothing to release" message="No booked order lines are waiting to be picked." />
                      </td>
                    </tr>
                  ) : (
                    ready.map(l => (
                      <tr key={l.id}>
                        <td>
                          <Link to={`/om/orders/${l.orderId}`}>
                            <b className="whitespace-nowrap">{l.orderNumber}</b>
                          </Link>
                          {l.onHold && (
                            <>
                              {' '}
                              <UiTag value="On hold" severity="danger" />
                            </>
                          )}
                        </td>
                        <td>{l.customer}</td>
                        <td>{l.lineNumber}</td>
                        <td>
                          <b className="whitespace-nowrap">{l.itemCode}</b> {l.description}
                        </td>
                        <td className="num">
                          {fmtNumber(l.openQuantity, '1.0-4')} {l.uom}
                        </td>
                        <td className="num">{fmtNumber(l.quantityReserved, '1.0-4')}</td>
                        <td>{l.requestDate}</td>
                        <td>
                          <UiTag value={l.status} severity={l.status === 'Backordered' ? 'warn' : 'info'} />
                        </td>
                        <td className="actions">
                          {canShip && !l.onHold && (
                            <UiButton label="Pick release" severity="secondary" outlined onClick={() => release(l.orderId)} />
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>

          <UiTab value="deliveries" label="Deliveries" icon="box">
            <section className="toolbar" aria-label="Delivery filters">
              <div className="field">
                <label htmlFor="sw-st">Status</label>
                <UiSelect
                  inputId="sw-st"
                  options={STATUSES}
                  value={status}
                  onChange={v => {
                    setStatus(v);
                    loadDeliveries(true, warehouseId, v);
                  }}
                  showClear
                  placeholder="All statuses"
                  ariaLabel="Delivery status"
                />
              </div>
            </section>
            <UiTableWrap loading={loading}>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Delivery</th>
                    <th>Order</th>
                    <th>Customer</th>
                    <th>Status</th>
                    <th>Ship date</th>
                    <th>Carrier / waybill</th>
                    <th>Invoice</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {deliveries.length === 0 ? (
                    <tr>
                      <td colSpan={8}>
                        <EmptyState title="No deliveries" message="Pick release booked orders to create deliveries." />
                      </td>
                    </tr>
                  ) : (
                    deliveries.map(d => (
                      <tr key={d.id}>
                        <td>
                          <Link to={`/om/deliveries/${d.id}`}>
                            <b className="whitespace-nowrap">{d.number}</b>
                          </Link>
                        </td>
                        <td>{d.orderNumber}</td>
                        <td>{d.customer}</td>
                        <td>
                          <UiTag value={d.status} severity={deliverySeverity(d.status)} />
                        </td>
                        <td>{d.shipDate ?? '-'}</td>
                        <td>
                          {d.carrier ?? '-'} {d.waybill ?? ''}
                        </td>
                        <td>
                          {d.arTransactionId ? <Link to={`/ar/transactions/${d.arTransactionId}`}>{d.invoiceNumber}</Link> : '-'}
                        </td>
                        <td className="actions">
                          <UiButton icon="print" text ariaLabel="Pick slip" onClick={() => doc(d, 'pick-slip')} />
                          <UiButton icon="download" text ariaLabel="Delivery note" onClick={() => doc(d, 'delivery-note')} />
                          {canShip && d.status === 'PickReleased' && (
                            <UiButton label="Pick confirm" severity="secondary" outlined onClick={() => dlgRef.current?.pickConfirm(d.id)} />
                          )}
                          {canShip && d.status === 'Picked' && (
                            <UiButton label="Ship" onClick={() => dlgRef.current?.ship(d.id, d.number)} />
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>

          <UiTab value="backorders" label="Backorders" icon="hourglass">
            {canShip && (
              <div className="toolbar">
                <UiButton label="Allocate available stock" icon="refresh" loading={busy} onClick={allocate} />
                <span className="text-muted">Reserves stock to backordered lines, oldest request date first. Also runs every 15 minutes.</span>
              </div>
            )}
            <UiTableWrap loading={loading}>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Order</th>
                    <th>Customer</th>
                    <th>#</th>
                    <th>Item</th>
                    <th className="num">Open quantity</th>
                    <th className="num">Reserved</th>
                    <th className="num">Available now</th>
                    <th>Due</th>
                  </tr>
                </thead>
                <tbody>
                  {backorders.length === 0 ? (
                    <tr>
                      <td colSpan={8}>
                        <EmptyState title="No backorders" message="Every released line was covered by stock." />
                      </td>
                    </tr>
                  ) : (
                    backorders.map(b => (
                      <tr key={b.id}>
                        <td>
                          <Link to={`/om/orders/${b.orderId}`}>
                            <b className="whitespace-nowrap">{b.orderNumber}</b>
                          </Link>
                          {b.onHold && (
                            <>
                              {' '}
                              <UiTag value="On hold" severity="danger" />
                            </>
                          )}
                        </td>
                        <td>{b.customer}</td>
                        <td>{b.lineNumber}</td>
                        <td>
                          <b className="whitespace-nowrap">{b.itemCode}</b> {b.description}
                        </td>
                        <td className="num">
                          {fmtNumber(b.openQuantity, '1.0-4')} {b.uom}
                        </td>
                        <td className="num">{fmtNumber(b.quantityReserved, '1.0-4')}</td>
                        <td className="num">{fmtNumber(b.availableNow, '1.0-4')}</td>
                        <td>{b.requestDate}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>

          <UiTab value="uninvoiced" label="Uninvoiced shipments" icon="clock">
            <UiTableWrap loading={loading}>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Delivery</th>
                    <th>Order</th>
                    <th>Customer</th>
                    <th>Ship date</th>
                    <th className="num">Amount (excl. VAT)</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {uninvoiced.length === 0 ? (
                    <tr>
                      <td colSpan={6}>
                        <EmptyState title="All shipments are invoiced" message="Shipments whose invoice failed appear here." />
                      </td>
                    </tr>
                  ) : (
                    uninvoiced.map(u => (
                      <tr key={u.id}>
                        <td>
                          <Link to={`/om/deliveries/${u.id}`}>
                            <b className="whitespace-nowrap">{u.number}</b>
                          </Link>
                        </td>
                        <td>
                          {u.orderNumber}
                          {u.onHold && (
                            <>
                              {' '}
                              <UiTag value="On hold" severity="danger" />
                            </>
                          )}
                        </td>
                        <td>{u.customer}</td>
                        <td>{u.shipDate}</td>
                        <td className="num">
                          {fmtNumber(u.amount, '1.2-2')} {u.currency}
                        </td>
                        <td className="actions">
                          {canShip && <UiButton label="Retry invoice" severity="secondary" outlined loading={busy} onClick={() => retry(u)} />}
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
      {error && <UiMessage severity="error">{error}</UiMessage>}
      <FulfilDialogs ref={dlgRef} onChanged={() => reload(warehouseId, status)} />
    </>
  );
}
