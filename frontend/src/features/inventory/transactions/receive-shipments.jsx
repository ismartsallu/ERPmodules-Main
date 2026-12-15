import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiTableWrap, fmtNumber, useToast } from '@/components/ui';
import { useInvContext } from './inv-context';
import { LotSerial, OrgBar, SubLoc } from './parts';
import { lotError, serialError, today } from './txn-util';

/** Open in-transit shipments due at the selected org, with a receive dialog. */
export function ReceiveShipments() {
  const toast = useToast();
  const auth = useAuth();
  const ctx = useInvContext();

  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [visible, setVisible] = useState(false);
  const [cur, setCur] = useState(null);
  const [sub, setSub] = useState(null);
  const [loc, setLoc] = useState(null);
  const [qty, setQty] = useState(null);
  const [lots, setLots] = useState([]);
  const [serials, setSerials] = useState([]);
  const [ctl, setCtl] = useState(null);
  const [busy, setBusy] = useState(false);

  const incoming = rows.filter(r => r.toOrgId === ctx.orgId);
  const needLots = !!ctl?.lotControlled;
  const needSerials = ctl?.serialControl === 'AtReceipt';
  const problem = (() => {
    if (!sub) return 'Pick the receiving sub-inventory.';
    if (!qty || qty <= 0) return 'Enter a quantity greater than zero.';
    if (cur && qty > cur.remaining) return `Only ${cur.remaining} remain on this shipment.`;
    if (needLots) {
      const e = lotError(lots, qty);
      if (e) return e;
    }
    if (needSerials) return serialError(serials, qty);
    return null;
  })();

  const load = useCallback(
    async orgId => {
      setLoading(true);
      try {
        setRows(await http.get('/api/inv/shipments/open', { params: { orgId } }));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load shipments', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [toast],
  );

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
  }, [ctx, toast]);

  useEffect(() => {
    if (ctx.orgId) load(ctx.orgId);
  }, [ctx.orgId, load]);

  const orgName = id => ctx.orgs.find(o => o.id === id)?.code ?? String(id);

  const open = async s => {
    setCur(s);
    setQty(s.remaining);
    setSub(null);
    setLoc(null);
    setLots((s.lots ?? []).map(l => ({ lotNumber: l.lotNumber, expiryDate: null, quantity: l.remaining })));
    setSerials([]);
    setCtl(null);
    setVisible(true);
    try {
      const io = (await http.get(`/api/inv/items/${s.itemId}/orgs`)).find(o => o.orgId === ctx.orgId);
      setCtl({ lotControlled: !!io?.lotControlled, serialControl: io?.serialControl ?? 'None' });
    } catch {
      setCtl({ lotControlled: false, serialControl: 'None' });
    }
  };

  const receive = async () => {
    if (!cur || problem) return;
    setBusy(true);
    try {
      const createdRows = await http.post('/api/inv/transactions', {
        orgId: ctx.orgId,
        transactionTypeCode: 'INTERORG_RECEIPT',
        transactionDate: today(),
        itemId: cur.itemId,
        quantity: qty,
        subInventoryId: sub,
        locatorId: loc,
        shipmentNumber: cur.shipmentNumber,
        lots: needLots ? lots.map(l => ({ lotNumber: l.lotNumber.trim(), expiryDate: null, quantity: l.quantity })) : null,
        serials: needSerials ? serials : null,
      });
      toast.add({
        severity: 'success',
        summary: 'Shipment received',
        detail: `${cur.shipmentNumber}: transaction ${createdRows.map(r => '#' + r.id).join(', ')}`,
      });
      setVisible(false);
      await load(ctx.orgId);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Receipt failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Receive shipments" subtitle="Open in-transit shipments to this organisation" />
      <OrgBar />
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Shipment</th>
              <th>Item</th>
              <th>From</th>
              <th>Shipped on</th>
              <th className="num">Shipped</th>
              <th className="num">Received</th>
              <th className="num">Remaining</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {incoming.map(s => (
              <tr key={`${s.shipmentNumber}/${s.itemId}`}>
                <td><b>{s.shipmentNumber}</b></td>
                <td>{s.itemCode ?? s.itemId}</td>
                <td>{orgName(s.fromOrgId)}</td>
                <td>{s.shipDate}</td>
                <td className="num">{fmtNumber(s.shipped, '1.0-4')}</td>
                <td className="num">{fmtNumber(s.received, '1.0-4')}</td>
                <td className="num"><b>{fmtNumber(s.remaining, '1.0-4')}</b></td>
                <td className="actions">{auth.can('INV.TRANSACT') && <UiButton label="Receive" icon="inbox" size="small" onClick={() => open(s)} />}</td>
              </tr>
            ))}
            {!incoming.length && !loading && (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="Nothing in transit" message="No open shipments are waiting to be received at this organisation." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={`Receive ${cur?.shipmentNumber ?? ''} - ${cur?.itemCode ?? ''}`}
        visible={visible}
        onVisibleChange={setVisible}
        width="min(620px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setVisible(false)} />
            <UiButton label="Receive" icon="check" loading={busy} disabled={!!problem} onClick={receive} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <span className="label">Receive into</span>
            <SubLoc orgId={ctx.orgId} sub={sub} onSubChange={setSub} loc={loc} onLocChange={setLoc} />
          </div>
          <div className="field">
            <label htmlFor="r-qty">Quantity (max {fmtNumber(cur?.remaining, '1.0-4')})</label>
            <UiNumber inputId="r-qty" value={qty} onChange={setQty} min={0} max={cur?.remaining ?? 0} maxFractionDigits={4} ariaLabel="Quantity to receive" />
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
