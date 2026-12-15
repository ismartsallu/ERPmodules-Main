import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiNumber, UiSelect, UiTableWrap, UiTag, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';
import { useInvContext } from './inv-context';
import { ConfirmDialog, ItemPicker, OrgBar, SubLoc } from './parts';

const STATUSES = ['Open', 'Consumed', 'Cancelled'];

/** Manual reservations: list, create, cancel; availability panel for the item in focus. */
export function Reservations() {
  const toast = useToast();
  const auth = useAuth();
  const ctx = useInvContext();

  const [item, setItem] = useState(null);
  const [status, setStatus] = useState('Open');
  const [rows, setRows] = useState([]);
  const [codes, setCodes] = useState(() => new Map());
  const [subs, setSubs] = useState(() => new Map());
  const [avail, setAvail] = useState(null);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [dlg, setDlg] = useState(false);
  const [nItem, setNItem] = useState(null);
  const [nSub, setNSub] = useState(null);
  const [nLoc, setNLoc] = useState(null);
  const [nLot, setNLot] = useState('');
  const [nQty, setNQty] = useState(null);
  const [nNeed, setNNeed] = useState(null);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [target, setTarget] = useState(null);

  const itemCode = id => codes.get(id) ?? '#' + id;
  const subName = id => (id ? subs.get(id) ?? '#' + id : 'Any');
  const scope = r => [r.subInventoryId ? subName(r.subInventoryId) : 'Any sub-inv', r.locatorId ? 'loc ' + r.locatorId : '', r.lotNumber ? 'lot ' + r.lotNumber : ''].filter(Boolean).join(' / ');

  const load = useCallback(
    async (orgId = ctx.orgId, it = item, st = status) => {
      if (!orgId) return;
      const params = { orgId: String(orgId) };
      if (it) params.itemId = String(it.id);
      if (st) params.status = st;
      setLoading(true);
      try {
        const resRows = await http.get('/api/inv/reservations', { params });
        setRows(resRows);
        const missing = [...new Set(resRows.map(r => r.itemId))];
        const found = await Promise.all(missing.map(i => http.get(`/api/inv/items/${i}`).then(r => [i, r.item.code]).catch(() => null)));
        setCodes(m => {
          const next = new Map(m);
          for (const pair of found) if (pair) next.set(pair[0], pair[1]);
          return next;
        });
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load reservations', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [ctx.orgId, item, status, toast],
  );

  const loadAvail = useCallback(
    async (itemId, orgId = ctx.orgId) => {
      try {
        const a = await http.get(`/api/inv/items/${itemId}/availability`, { params: { orgId } });
        setAvail(a);
      } catch {
        /* panel stays empty */
      }
      load(orgId, { id: itemId }, status);
    },
    [ctx.orgId, load, status],
  );

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
  }, [ctx, toast]);

  useEffect(() => {
    setItem(null);
    if (!ctx.orgId) return;
    ctx
      .subInventories(ctx.orgId)
      .then(l => setSubs(new Map(l.map(s => [s.id, s.code]))))
      .catch(() => {});
    load(ctx.orgId, null, status);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ctx.orgId]);

  useEffect(() => {
    setAvail(null);
    if (item && ctx.orgId) loadAvail(item.id, ctx.orgId);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [item]);

  const openNew = () => {
    setNItem(item);
    setNSub(null);
    setNLoc(null);
    setNLot('');
    setNQty(null);
    setNNeed(null);
    setDlg(true);
  };

  const create = async () => {
    setBusy(true);
    try {
      await http.post('/api/inv/reservations', {
        orgId: ctx.orgId,
        itemId: nItem.id,
        subInventoryId: nSub,
        locatorId: nLoc,
        lotNumber: nLot.trim() || null,
        quantity: nQty,
        needByDate: nNeed || null,
      });
      toast.add({ severity: 'success', summary: 'Reserved', detail: `${nQty} x ${nItem.code}` });
      setDlg(false);
      await load();
      if (item) loadAvail(item.id);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not reserve', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const cancel = async () => {
    if (!target) return;
    setBusy(true);
    try {
      await http.post(`/api/inv/reservations/${target.id}/cancel`, {});
      toast.add({ severity: 'success', summary: 'Reservation cancelled', detail: `#${target.id}` });
      setConfirmOpen(false);
      await load();
      if (item) loadAvail(item.id);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not cancel', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <style>{`
        .res-grid { display: grid; grid-template-columns: minmax(0, 2fr) minmax(16rem, 1fr); gap: 1rem; align-items: start; }
        @media (max-width: 900px) { .res-grid { grid-template-columns: 1fr; } }
        .res-code { font-weight: 600; font-family: monospace; }
      `}</style>
      <PageHeader title="Reservations" subtitle={`${rows.length} reservations`}>
        {auth.can('INV.RESERVE') && <UiButton icon="plus" label="New reservation" onClick={openNew} />}
      </PageHeader>
      <OrgBar />
      <section className="toolbar" aria-label="Filters">
        <div className="field min-w-64">
          <label htmlFor="rs-item">Item</label>
          <ItemPicker inputId="rs-item" value={item} onChange={setItem} orgId={ctx.orgId} />
        </div>
        <div className="field">
          <label htmlFor="rs-st">Status</label>
          <UiSelect
            inputId="rs-st"
            options={STATUSES}
            value={status}
            onChange={v => {
              setStatus(v);
              load(ctx.orgId, item, v);
            }}
            showClear
            placeholder="All"
            ariaLabel="Status"
          />
        </div>
        <UiButton label="Search" icon="search" onClick={() => load()} />
      </section>
      <div className="res-grid">
        <UiTableWrap loading={loading}>
          <table className="ui-table">
            <thead>
              <tr>
                <th>#</th>
                <th>Item</th>
                <th>Scope</th>
                <th className="num">Quantity</th>
                <th>Demand</th>
                <th>Need by</th>
                <th>Status</th>
                <th className="actions"></th>
              </tr>
            </thead>
            <tbody>
              {rows.map(r => (
                <tr key={r.id}>
                  <td>{r.id}</td>
                  <td className="res-code">{itemCode(r.itemId)}</td>
                  <td>{scope(r)}</td>
                  <td className="num">{fmtNumber(r.quantity, '1.0-4')}</td>
                  <td>
                    {fmtLabel(r.demandSourceType)}
                    {r.demandSourceId ? ' #' + r.demandSourceId : ''}
                  </td>
                  <td>{r.needByDate}</td>
                  <td>
                    <UiTag value={r.status} severity={r.status === 'Open' ? 'info' : r.status === 'Consumed' ? 'success' : 'secondary'} />
                  </td>
                  <td className="actions">
                    {r.status === 'Open' && auth.can('INV.RESERVE') && (
                      <UiButton
                        icon="times"
                        text
                        severity="danger"
                        ariaLabel="Cancel reservation"
                        onClick={() => {
                          setTarget(r);
                          setConfirmOpen(true);
                        }}
                      />
                    )}
                  </td>
                </tr>
              ))}
              {!rows.length && !loading && (
                <tr>
                  <td colSpan={8}>
                    <EmptyState title="No reservations" message="Nothing is reserved for these filters." />
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </UiTableWrap>
        <aside className="surface-card" aria-label="Availability">
          <h3 className="card-title">Availability {item ? '- ' + item.code : ''}</h3>
          {avail ? (
            <>
              <div className="grid grid-cols-3 gap-3 mb-3">
                <div>
                  <div className="text-muted text-xs">On hand</div>
                  <div className="text-lg font-semibold">{fmtNumber(avail.onHand, '1.0-4')}</div>
                </div>
                <div>
                  <div className="text-muted text-xs">Reserved</div>
                  <div className="text-lg font-semibold">{fmtNumber(avail.reserved, '1.0-4')}</div>
                </div>
                <div>
                  <div className="text-muted text-xs">Available</div>
                  <div className="text-lg font-semibold">{fmtNumber(avail.available, '1.0-4')}</div>
                </div>
              </div>
              <UiTableWrap>
                <table className="ui-table">
                  <thead>
                    <tr>
                      <th>Sub-inv</th>
                      <th>Lot</th>
                      <th className="num">On hand</th>
                      <th className="num">Avail.</th>
                    </tr>
                  </thead>
                  <tbody>
                    {avail.rows.map((x, idx) => (
                      <tr key={idx}>
                        <td>{subName(x.subInventoryId)}</td>
                        <td>{x.lotNumber}</td>
                        <td className="num">{fmtNumber(x.onHand, '1.0-4')}</td>
                        <td className="num">{fmtNumber(x.available, '1.0-4')}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </UiTableWrap>
            </>
          ) : (
            <EmptyState title="Pick an item" message="Choose an item to see on-hand, reserved and available stock." />
          )}
        </aside>
      </div>

      <UiDialog
        header="New reservation"
        visible={dlg}
        onVisibleChange={setDlg}
        width="min(560px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDlg(false)} />
            <UiButton label="Reserve" icon="check" loading={busy} disabled={!nItem || !nQty} onClick={create} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="n-item">Item</label>
            <ItemPicker inputId="n-item" value={nItem} onChange={setNItem} orgId={ctx.orgId} />
          </div>
          <div className="field">
            <span className="label">Sub-inventory / locator</span>
            <SubLoc orgId={ctx.orgId} sub={nSub} onSubChange={setNSub} loc={nLoc} onLocChange={setNLoc} clearable />
          </div>
          <div className="field">
            <label htmlFor="n-lot">Lot</label>
            <input id="n-lot" className="ui-input" value={nLot} onChange={e => setNLot(e.target.value)} placeholder="Any lot" />
          </div>
          <div className="field">
            <label htmlFor="n-qty">Quantity</label>
            <UiNumber inputId="n-qty" value={nQty} onChange={setNQty} min={0} maxFractionDigits={4} ariaLabel="Quantity" />
          </div>
          <div className="field">
            <label htmlFor="n-need">Need by</label>
            <input id="n-need" className="ui-input" type="date" value={nNeed ?? ''} onChange={e => setNNeed(e.target.value || null)} />
          </div>
        </div>
      </UiDialog>

      <ConfirmDialog
        header="Cancel reservation"
        message={`Release reservation #${target?.id ?? ''}? The stock becomes available again.`}
        confirmLabel="Cancel reservation"
        severity="danger"
        visible={confirmOpen}
        onVisibleChange={setConfirmOpen}
        busy={busy}
        onConfirmed={cancel}
      />
    </>
  );
}
