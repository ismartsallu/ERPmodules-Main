import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { EmptyState, PageHeader, UiButton, UiMessage, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { FulfilDialogs } from './fulfil-dialogs';
import { deliverySeverity, downloadDeliveryDoc } from './fulfil-util';

/** One delivery: lines with lot / serials / location, pick confirm, ship, cancel, documents and the invoice. */
export function DeliveryDetail() {
  const { id } = useParams();
  const auth = useAuth();
  const toast = useToast();
  const dlgRef = useRef(null);

  const [d, setD] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    try {
      const data = await http.get(`/api/om/deliveries/${id}`);
      setD(data);
      breadcrumbService.setDetail(data.number);
    } catch (e) {
      setError(errorText(e));
    }
  }, [id]);

  useEffect(() => {
    load();
  }, [load]);

  const act = async (url, done) => {
    setBusy(true);
    setError('');
    try {
      await http.post(url, {});
      toast.add({ severity: 'success', summary: done });
      await load();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const cancel = () => act(`/api/om/deliveries/${id}/cancel`, 'Delivery cancelled');
  const retry = () => act(`/api/om/deliveries/${id}/invoice`, 'Invoice created');

  const doc = async kind => {
    if (!d) return;
    const err = await downloadDeliveryDoc(+id, kind, d.number);
    if (err) toast.add({ severity: 'error', summary: 'Could not download the document', detail: err });
  };

  return (
    <>
      <PageHeader title={`Delivery ${d?.number ?? ''}`} subtitle={d?.customer ?? ''}>
        {d && (
          <>
            <UiTag value={d.status} severity={deliverySeverity(d.status)} />
            <UiButton label="Pick slip" icon="print" severity="secondary" outlined onClick={() => doc('pick-slip')} />
            <UiButton label="Delivery note" icon="download" severity="secondary" outlined onClick={() => doc('delivery-note')} />
            {auth.can('OM.SHIP') && (
              <>
                {d.status === 'PickReleased' && <UiButton label="Pick confirm" onClick={() => dlgRef.current?.pickConfirm(d.id)} />}
                {d.status === 'Picked' && <UiButton label="Ship" onClick={() => dlgRef.current?.ship(d.id, d.number)} />}
                {(d.status === 'PickReleased' || d.status === 'Picked') && (
                  <UiButton label="Cancel delivery" severity="danger" outlined loading={busy} onClick={cancel} />
                )}
                {d.status === 'Shipped' && !d.arTransactionId && <UiButton label="Retry invoice" loading={busy} onClick={retry} />}
              </>
            )}
          </>
        )}
      </PageHeader>
      {error && <UiMessage severity="error">{error}</UiMessage>}
      {d && (
        <>
          {d.status === 'Shipped' && !d.arTransactionId && (
            <UiMessage severity="warn">
              This shipment has not been invoiced yet.{d.onHold ? ' The order is on hold: release the hold first.' : ''}
            </UiMessage>
          )}
          <div className="surface-card">
            <div className="form-grid cols-3">
              <div className="field">
                <span className="text-muted">Order</span>
                <Link to={`/om/orders/${d.orderId}`}>
                  <b>{d.orderNumber}</b>
                </Link>
              </div>
              <div className="field">
                <span className="text-muted">Customer PO</span>
                <span>{d.customerPo ?? '-'}</span>
              </div>
              <div className="field">
                <span className="text-muted">Warehouse</span>
                <span>{d.warehouse}</span>
              </div>
              <div className="field">
                <span className="text-muted">Ship to</span>
                <span>{d.shipToSite}</span>
              </div>
              <div className="field">
                <span className="text-muted">Ship date</span>
                <span>{d.shipDate ?? '-'}</span>
              </div>
              <div className="field">
                <span className="text-muted">Carrier / waybill</span>
                <span>
                  {d.carrier ?? '-'} {d.waybill ?? ''}
                </span>
              </div>
              <div className="field">
                <span className="text-muted">Invoice</span>
                {d.invoice ? (
                  <>
                    <Link to={`/ar/transactions/${d.invoice.id}`}>
                      <b>{d.invoice.number}</b>
                    </Link>{' '}
                    {fmtNumber(d.invoice.amount, '1.2-2')}
                  </>
                ) : (
                  <span>-</span>
                )}
              </div>
            </div>
          </div>
          <div className="surface-card">
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>#</th>
                    <th>Item</th>
                    <th>UOM</th>
                    <th className="num">Released</th>
                    <th className="num">Picked</th>
                    <th className="num">Shipped</th>
                    <th>Location</th>
                    <th>Lot</th>
                    <th>Serials</th>
                  </tr>
                </thead>
                <tbody>
                  {d.lines.length === 0 ? (
                    <tr>
                      <td colSpan={9}>
                        <EmptyState title="No lines" message="This delivery has no lines." />
                      </td>
                    </tr>
                  ) : (
                    d.lines.map(l => (
                      <tr key={l.id}>
                        <td>{l.lineNumber}</td>
                        <td>
                          <b className="whitespace-nowrap">{l.itemCode}</b> {l.description}
                        </td>
                        <td>{l.uom}</td>
                        <td className="num">{fmtNumber(l.requestedQuantity, '1.0-4')}</td>
                        <td className="num">{fmtNumber(l.pickedQuantity, '1.0-4')}</td>
                        <td className="num">{fmtNumber(l.shippedQuantity, '1.0-4')}</td>
                        <td>
                          {l.subInventory ?? '-'}
                          {l.locator ? `.${l.locator}` : ''}
                        </td>
                        <td>{l.lotNumber ?? '-'}</td>
                        <td>{l.serialNumbers ?? '-'}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </div>
        </>
      )}
      <FulfilDialogs ref={dlgRef} onChanged={load} />
    </>
  );
}
