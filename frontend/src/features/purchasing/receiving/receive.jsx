import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { HttpError } from '@/lib/api-client';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { useInvContext } from '@/features/inventory/transactions/inv-context';
import { LotSerial, OrgBar, SubLoc } from '@/features/inventory/transactions/parts';
import { lotError, serialError, today } from '@/features/inventory/transactions/txn-util';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTableWrap, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';
import { totalQty } from './types';

/** Receive against open PO lines: pick org + supplier, type quantities, optional sub-inventory / locator / lots / serials, create the GRN. */
export function PoReceive() {
  const toast = useToast();
  const navigate = useNavigate();
  const ctx = useInvContext();

  const [suppliers, setSuppliers] = useState([]);
  const [supplierId, setSupplierId] = useState(null);
  const [rows, setRows] = useState([]);
  const [qty, setQtyState] = useState({});
  const [extras, setExtras] = useState({});
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [warnings, setWarnings] = useState([]);
  const [date, setDate] = useState(today);
  const [packingSlip, setPackingSlip] = useState('');
  const [sub, setSub] = useState(null);
  const [loc, setLoc] = useState(null);

  const [cur, setCur] = useState(null);
  const [extraVisible, setExtraVisible] = useState(false);
  const [curLots, setCurLots] = useState([]);
  const [curSerials, setCurSerials] = useState([]);

  const curQty = cur ? qty[cur.lineId] ?? null : null;
  const extraProblem = (() => {
    if (!curQty) return 'Enter the quantity first.';
    return (curLots.length ? lotError(curLots, curQty) : null) ?? (curSerials.length ? serialError(curSerials, curQty) : null);
  })();
  const count = Object.values(qty).filter(v => v && v > 0).length;
  const ready = !!supplierId && !!ctx.orgId && totalQty(qty) > 0;

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
    http.get('/api/po/suppliers', { params: { take: 200 } }).then(r => setSuppliers(r.rows ?? [])).catch(() => {});
  }, [ctx, toast]);

  useEffect(() => {
    setRows([]);
    setQtyState({});
    setExtras({});
    setWarnings([]);
    if (!ctx.orgId || !supplierId) return;
    let active = true;
    setLoading(true);
    http
      .get('/api/po/purchase-orders/open-for-receiving', { params: { orgId: ctx.orgId, supplierId } })
      .then(r => active && setRows(r))
      .catch(() => active && setRows([]))
      .finally(() => active && setLoading(false));
    return () => {
      active = false;
    };
  }, [ctx.orgId, supplierId]);

  const setQty = (lineId, v) => {
    setQtyState(q => ({ ...q, [lineId]: v }));
    setWarnings([]);
  };

  const openExtra = r => {
    const e = extras[r.lineId];
    setCur(r);
    setCurLots(e?.lots ?? []);
    setCurSerials(e?.serials ?? []);
    setExtraVisible(true);
  };

  const clearExtra = () => {
    if (cur) {
      setExtras(x => {
        const { [cur.lineId]: _removed, ...rest } = x;
        return rest;
      });
    }
    setExtraVisible(false);
  };

  const saveExtra = () => {
    if (!cur || extraProblem) return;
    setExtras(x => ({ ...x, [cur.lineId]: { lots: curLots, serials: curSerials } }));
    setExtraVisible(false);
  };

  const submit = async override => {
    const lines = rows
      .filter(r => (qty[r.lineId] ?? 0) > 0)
      .map(r => {
        const e = extras[r.lineId];
        return {
          poLineId: r.lineId,
          poDistributionId: r.distributions?.[0]?.id ?? null,
          quantity: qty[r.lineId],
          subInventoryId: sub,
          locatorId: loc,
          lots: e?.lots.length ? e.lots.map(l => ({ lotNumber: l.lotNumber.trim(), expiryDate: l.expiryDate, quantity: l.quantity })) : null,
          serials: e?.serials.length ? e.serials : null,
          comments: null,
        };
      });
    setBusy(true);
    try {
      const res = await http.post('/api/po/receipts', {
        supplierId,
        orgId: ctx.orgId,
        receiptDate: date,
        packingSlip: packingSlip || null,
        lines,
        overrideTolerance: override,
      });
      toast.add({ severity: 'success', summary: 'GRN created', detail: res.detail.receipt.number });
      navigate(`/po/receipts/${res.detail.receipt.id}`);
    } catch (e) {
      if (e instanceof HttpError && e.status === 409 && Array.isArray(e.body?.warnings)) setWarnings(e.body.warnings);
      else toast.add({ severity: 'error', summary: 'Receipt failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Receive" subtitle="Create a goods received note against open purchase order lines" />
      <OrgBar />
      <div className="surface-card">
        <div className="form-grid cols-4">
          <div className="field">
            <label htmlFor="rc-sup">Supplier</label>
            <UiSelect
              inputId="rc-sup"
              options={suppliers}
              optionLabel="name"
              optionValue="id"
              filter
              value={supplierId}
              onChange={setSupplierId}
              placeholder="Select supplier"
              ariaLabel="Supplier"
            />
          </div>
          <div className="field">
            <label htmlFor="rc-date">Receipt date</label>
            <input id="rc-date" className="ui-input" type="date" value={date} onChange={e => setDate(e.target.value)} aria-label="Receipt date" />
          </div>
          <div className="field">
            <label htmlFor="rc-ps">Packing slip</label>
            <input id="rc-ps" className="ui-input" value={packingSlip} onChange={e => setPackingSlip(e.target.value)} maxLength={60} aria-label="Packing slip" />
          </div>
          <div className="field">
            <span className="label">Receive into (optional)</span>
            <SubLoc orgId={ctx.orgId} sub={sub} onSubChange={setSub} loc={loc} onLocChange={setLoc} clearable />
          </div>
        </div>
      </div>

      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>PO</th>
              <th>Line</th>
              <th>Item</th>
              <th>Routing</th>
              <th>Need by</th>
              <th className="num">Ordered</th>
              <th className="num">Received</th>
              <th className="num">Remaining</th>
              <th className="num">Receive now</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.lineId}>
                <td>{r.poNumber}</td>
                <td>{r.lineNumber}</td>
                <td>
                  {r.itemCode ?? ''} {r.description} ({r.uom})
                </td>
                <td>{fmtLabel(r.routing)}</td>
                <td>{r.needByDate ?? ''}</td>
                <td className="num">{fmtNumber(r.ordered, '1.0-4')}</td>
                <td className="num">{fmtNumber(r.received, '1.0-4')}</td>
                <td className="num"><b>{fmtNumber(r.remaining, '1.0-4')}</b></td>
                <td className="num">
                  <UiNumber
                    value={qty[r.lineId]}
                    onChange={v => setQty(r.lineId, v)}
                    min={0}
                    maxFractionDigits={4}
                    ariaLabel={`Quantity for line ${r.lineNumber}`}
                  />
                </td>
                <td className="actions">
                  {r.itemId && <UiButton icon="tag" size="small" text ariaLabel="Lots and serials" onClick={() => openExtra(r)} />}
                </td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={10}>
                  <EmptyState title="No open lines" message="Choose a supplier with approved purchase orders awaiting receipt." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      {warnings.length > 0 && (
        <UiMessage severity="warn">
          <div>
            {warnings.map(w => (
              <div key={w}>{w}</div>
            ))}
          </div>
        </UiMessage>
      )}
      <div className="flex items-center gap-2 mt-4">
        <UiButton label="Create GRN" icon="check" loading={busy} disabled={!ready} onClick={() => submit(false)} />
        {warnings.length > 0 && <UiButton label="Override tolerance and receive" severity="danger" loading={busy} onClick={() => submit(true)} />}
        <span className="text-muted">{count} line(s)</span>
      </div>

      <UiDialog
        header={`Lots / serials - line ${cur?.lineNumber ?? ''}`}
        visible={extraVisible}
        onVisibleChange={setExtraVisible}
        width="min(640px, 95vw)"
        footer={
          <>
            <UiButton label="Clear" severity="secondary" text onClick={clearExtra} />
            <UiButton label="Done" icon="check" onClick={saveExtra} />
          </>
        }
      >
        <LotSerial lots={curLots} onLotsChange={setCurLots} serials={curSerials} onSerialsChange={setCurSerials} needLots needSerials qty={curQty} expiry />
        {extraProblem && <UiMessage severity="warn">{extraProblem}</UiMessage>}
      </UiDialog>
    </>
  );
}
