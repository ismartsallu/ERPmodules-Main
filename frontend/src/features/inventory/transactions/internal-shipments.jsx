import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiTableWrap, fmtNumber, useToast } from '@/components/ui';
import { LotSerial, SubLoc } from './parts';
import { lotError, serialError, today } from './txn-util';

/** Approved internal (transfer) requisition lines waiting to be shipped from the organisations the user can transact in. */
export function InternalShipments() {
  const toast = useToast();
  const auth = useAuth();
  const fromRef = useRef(null);
  const toRef = useRef(null);

  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [visible, setVisible] = useState(false);
  const [cur, setCur] = useState(null);
  const [sub, setSub] = useState(null);
  const [loc, setLoc] = useState(null);
  const [toLoc, setToLoc] = useState(null);
  const [qty, setQty] = useState(null);
  const [lots, setLots] = useState([]);
  const [serials, setSerials] = useState([]);
  const [ctl, setCtl] = useState(null);
  const [busy, setBusy] = useState(false);
  const [fromLocReq, setFromLocReq] = useState(false);
  const [toLocReq, setToLocReq] = useState(false);

  const needLots = !!ctl?.lotControlled;
  const needSerials = ctl?.serialControl === 'AtReceipt' || ctl?.serialControl === 'AtIssue';

  const problem = (() => {
    if (!sub) return 'Pick the sub-inventory to ship from.';
    if ((fromLocReq || fromRef.current?.locRequired()) && !loc) return 'Pick the locator to ship from.';
    if ((toLocReq || toRef.current?.locRequired()) && !toLoc) return 'Pick the destination locator.';
    if (!qty || qty <= 0) return 'Enter a quantity greater than zero.';
    if (cur && qty > cur.remaining) return `Only ${cur.remaining} remain on this line.`;
    if (needLots) {
      const e = lotError(lots, qty);
      if (e) return e;
    }
    if (needSerials) return serialError(serials, qty);
    return null;
  })();

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setRows(await http.get('/api/po/internal-requisition-lines/shippable'));
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load internal shipments', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    load();
  }, [load]);

  const open = async l => {
    setCur(l);
    setQty(l.remaining);
    setSub(l.sourceSubInventoryId);
    setLoc(null);
    setToLoc(null);
    setLots([]);
    setSerials([]);
    setCtl(null);
    setVisible(true);
    try {
      const io = (await http.get(`/api/inv/items/${l.itemId}/orgs`)).find(o => o.orgId === l.sourceOrgId);
      setCtl({ lotControlled: !!io?.lotControlled, serialControl: io?.serialControl ?? 'None' });
    } catch {
      setCtl({ lotControlled: false, serialControl: 'None' });
    }
  };

  const ship = async () => {
    if (!cur || problem) return;
    setBusy(true);
    try {
      await http.post(`/api/po/requisition-lines/${cur.lineId}/ship`, {
        quantity: qty,
        subInventoryId: sub,
        locatorId: loc,
        transferLocatorId: toLoc,
        date: today(),
        lots: needLots ? lots.map(x => ({ lotNumber: x.lotNumber.trim(), expiryDate: null, quantity: x.quantity })) : null,
        serials: needSerials ? serials : null,
      });
      toast.add({
        severity: 'success',
        summary: 'Shipped',
        detail: `${cur.requisitionNumber} line ${cur.lineNumber}: ${qty} ${cur.uom ?? ''}`,
      });
      setVisible(false);
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Shipment failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Internal shipments" subtitle="Approved internal requisition lines to ship to another organisation" />
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Requisition</th>
              <th>Item</th>
              <th>From</th>
              <th>To</th>
              <th>Need by</th>
              <th className="num">Requested</th>
              <th className="num">Shipped</th>
              <th className="num">Remaining</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.map(l => (
              <tr key={l.lineId}>
                <td>
                  <Link to={`/po/requisitions/${l.requisitionId}`}>
                    <b>{l.requisitionNumber}</b>
                  </Link>{' '}
                  / {l.lineNumber}
                </td>
                <td>
                  {l.itemCode} <span className="text-muted">{l.description}</span>
                </td>
                <td>
                  {l.sourceOrgCode}
                  {l.sourceSubInventoryCode && ` / ${l.sourceSubInventoryCode}`}
                </td>
                <td>
                  {l.destinationOrgCode}
                  {l.subInventoryCode && ` / ${l.subInventoryCode}`}
                </td>
                <td>{l.needByDate}</td>
                <td className="num">
                  {fmtNumber(l.quantity, '1.0-4')} {l.uom}
                </td>
                <td className="num">{fmtNumber(l.shipped, '1.0-4')}</td>
                <td className="num"><b>{fmtNumber(l.remaining, '1.0-4')}</b></td>
                <td className="actions">{auth.can('INV.TRANSACT') && <UiButton label="Ship" icon="send" size="small" onClick={() => open(l)} />}</td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="Nothing to ship" message="No approved internal requisition lines are waiting at your organisations." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={`Ship ${cur?.requisitionNumber ?? ''} - ${cur?.itemCode ?? ''}`}
        visible={visible}
        onVisibleChange={setVisible}
        width="min(620px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setVisible(false)} />
            <UiButton label="Ship" icon="check" loading={busy} disabled={!!problem} onClick={ship} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <span className="label">Ship from</span>
            <SubLoc
              ref={fromRef}
              orgId={cur?.sourceOrgId ?? null}
              sub={sub}
              onSubChange={setSub}
              loc={loc}
              onLocChange={setLoc}
              onLocRequiredChange={setFromLocReq}
            />
          </div>
          {cur?.direct && cur?.subInventoryId && (
            <div className="field">
              <span className="label">Ship to (direct transfer into {cur?.destinationOrgCode})</span>
              <SubLoc
                ref={toRef}
                orgId={cur?.destinationOrgId ?? null}
                sub={cur?.subInventoryId ?? null}
                loc={toLoc}
                onLocChange={setToLoc}
                onLocRequiredChange={setToLocReq}
                subLocked
                locLabel="Destination locator"
              />
            </div>
          )}
          <div className="field">
            <label htmlFor="is-qty">Quantity (max {fmtNumber(cur?.remaining, '1.0-4')})</label>
            <UiNumber inputId="is-qty" value={qty} onChange={setQty} min={0} max={cur?.remaining ?? 0} maxFractionDigits={4} ariaLabel="Quantity to ship" />
          </div>
        </div>
        {(needLots || needSerials) && (
          <div className="mt-4">
            <LotSerial lots={lots} onLotsChange={setLots} serials={serials} onSerialsChange={setSerials} needLots={needLots} needSerials={needSerials} qty={qty} expiry={false} />
          </div>
        )}
        {problem && <UiMessage severity="warn">{problem}</UiMessage>}
      </UiDialog>
    </>
  );
}
