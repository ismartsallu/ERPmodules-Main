import { forwardRef, useImperativeHandle, useRef, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTableWrap, useToast } from '@/components/ui';
import { today } from './om-util';

/** Pick confirm and ship confirm dialogs, shared by the shipping workbench and the delivery page. Call pickConfirm(id) / ship(id, number); `onChanged` fires after a success. */
export const FulfilDialogs = forwardRef(function FulfilDialogs({ onChanged }, ref) {
  const toast = useToast();
  const [pickOpen, setPickOpen] = useState(false);
  const [shipOpen, setShipOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [number, setNumber] = useState('');
  const [rows, setRows] = useState([]);
  const [subs, setSubs] = useState([]);
  const idRef = useRef(0);
  const [shipDate, setShipDate] = useState(() => today());
  const [carrier, setCarrier] = useState('');
  const [waybill, setWaybill] = useState('');

  const set = (i, p) => setRows(r => r.map((x, k) => (k === i ? { ...x, ...p } : x)));

  const locators = async sub => {
    if (!sub) return [];
    try {
      return (await http.get(`/api/inv/sub-inventories/${sub}/locators`)).filter(l => l.isActive);
    } catch {
      return [];
    }
  };

  const onSub = async (i, sub) => {
    set(i, { sub, loc: null, locators: [] });
    const locs = await locators(sub);
    setRows(r => r.map((x, k) => (k === i && x.sub === sub ? { ...x, locators: locs } : x)));
  };

  const pickConfirm = async id => {
    idRef.current = id;
    setError('');
    try {
      const d = await http.get(`/api/om/deliveries/${id}`);
      setNumber(d.number);
      try {
        setSubs((await http.get(`/api/inv/orgs/${d.warehouseId}/sub-inventories`)).filter(s => s.isActive));
      } catch {
        setSubs([]);
      }
      setRows(
        await Promise.all(
          d.lines.map(async l => ({
            id: l.id,
            label: `#${l.lineNumber} ${l.itemCode}`,
            requested: l.requestedQuantity,
            qty: l.requestedQuantity,
            sub: l.subInventoryId,
            loc: l.locatorId,
            lot: l.lotNumber ?? '',
            serials: l.serialNumbers ?? '',
            locators: await locators(l.subInventoryId),
          })),
        ),
      );
      setPickOpen(true);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not open the delivery', detail: errorText(e) });
    }
  };

  const confirmPick = async () => {
    setBusy(true);
    setError('');
    try {
      const lines = rows.map(r => ({
        deliveryLineId: r.id,
        quantity: r.qty,
        subInventoryId: r.sub,
        locatorId: r.loc,
        lotNumber: r.lot.trim() || null,
        serials: r.serials
          .split(',')
          .map(s => s.trim())
          .filter(Boolean),
      }));
      await http.post(`/api/om/deliveries/${idRef.current}/pick-confirm`, { lines });
      setPickOpen(false);
      toast.add({ severity: 'success', summary: 'Pick confirmed' });
      onChanged?.();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const ship = (id, num) => {
    idRef.current = id;
    setNumber(num);
    setError('');
    setShipOpen(true);
  };

  const confirmShip = async () => {
    setBusy(true);
    setError('');
    try {
      const r = await http.post(`/api/om/deliveries/${idRef.current}/ship`, {
        shipDate: shipDate || null,
        carrier: carrier || null,
        waybill: waybill || null,
      });
      setShipOpen(false);
      if (r.invoiceError) toast.add({ severity: 'warn', summary: 'Shipped, but not invoiced', detail: r.invoiceError });
      else toast.add({ severity: 'success', summary: 'Shipped', detail: r.invoiceNumber ? `Invoice ${r.invoiceNumber} created` : undefined });
      onChanged?.();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  useImperativeHandle(ref, () => ({ pickConfirm, ship }));

  return (
    <>
      <UiDialog
        header={`Pick confirm ${number}`}
        visible={pickOpen}
        onVisibleChange={setPickOpen}
        width="min(64rem, 96vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setPickOpen(false)} />
            <UiButton label="Confirm pick" loading={busy} onClick={confirmPick} />
          </>
        }
      >
        <p className="text-muted">
          Enter what was actually picked. Anything short goes back to backorder. Lot-controlled items need the lot, serial-controlled items one
          serial per unit (comma separated).
        </p>
        <UiTableWrap>
          <table className="ui-table">
            <thead>
              <tr>
                <th>Line</th>
                <th className="num">Released</th>
                <th className="num">Picked</th>
                <th>Sub-inventory</th>
                <th>Locator</th>
                <th>Lot</th>
                <th>Serials</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((r, i) => (
                <tr key={r.id}>
                  <td>
                    <b>{r.label}</b>
                  </td>
                  <td className="num">{r.requested}</td>
                  <td className="num">
                    <UiNumber
                      value={r.qty}
                      onChange={v => set(i, { qty: v ?? 0 })}
                      min={0}
                      max={r.requested}
                      maxFractionDigits={4}
                      ariaLabel={`Picked quantity ${r.label}`}
                    />
                  </td>
                  <td>
                    <UiSelect
                      options={subs}
                      optionLabel="code"
                      optionValue="id"
                      value={r.sub}
                      onChange={v => onSub(i, v)}
                      showClear
                      ariaLabel={`Sub-inventory ${r.label}`}
                    />
                  </td>
                  <td>
                    <UiSelect
                      options={r.locators}
                      optionLabel="code"
                      optionValue="id"
                      value={r.loc}
                      onChange={v => set(i, { loc: v })}
                      showClear
                      ariaLabel={`Locator ${r.label}`}
                    />
                  </td>
                  <td>
                    <input
                      className="ui-input"
                      value={r.lot}
                      onChange={e => set(i, { lot: e.target.value })}
                      maxLength={80}
                      aria-label={`Lot ${r.label}`}
                    />
                  </td>
                  <td>
                    <input
                      className="ui-input"
                      value={r.serials}
                      onChange={e => set(i, { serials: e.target.value })}
                      aria-label={`Serial numbers ${r.label}`}
                    />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </UiTableWrap>
        {error && <UiMessage severity="error">{error}</UiMessage>}
      </UiDialog>

      <UiDialog
        header={`Ship ${number}`}
        visible={shipOpen}
        onVisibleChange={setShipOpen}
        width="min(32rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setShipOpen(false)} />
            <UiButton label="Ship confirm" loading={busy} onClick={confirmShip} />
          </>
        }
      >
        <div className="form-grid">
          <div className="field">
            <label htmlFor="sh-date">Ship date</label>
            <input id="sh-date" className="ui-input" type="date" value={shipDate} onChange={e => setShipDate(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="sh-car">Carrier</label>
            <input id="sh-car" className="ui-input" value={carrier} onChange={e => setCarrier(e.target.value)} maxLength={100} />
          </div>
          <div className="field">
            <label htmlFor="sh-wb">Waybill</label>
            <input id="sh-wb" className="ui-input" value={waybill} onChange={e => setWaybill(e.target.value)} maxLength={100} />
          </div>
        </div>
        <p className="text-muted">Shipping issues the stock and raises the customer invoice.</p>
        {error && <UiMessage severity="error">{error}</UiMessage>}
      </UiDialog>
    </>
  );
});
