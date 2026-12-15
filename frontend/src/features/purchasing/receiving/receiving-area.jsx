import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { useInvContext } from '@/features/inventory/transactions/inv-context';
import { OrgBar, SubLoc } from '@/features/inventory/transactions/parts';
import { today } from '@/features/inventory/transactions/txn-util';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTableWrap, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';

const TITLES = { accept: 'Accept', reject: 'Reject', deliver: 'Deliver', 'return-to-vendor': 'Return to vendor' };

/** Goods in the receiving area: awaiting inspection, delivery, or return. Shows on-hand next to the receiving quantity (PO-8.18). */
export function ReceivingArea() {
  const toast = useToast();
  const auth = useAuth();
  const ctx = useInvContext();

  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [visible, setVisible] = useState(false);
  const [mode, setMode] = useState('accept');
  const [cur, setCur] = useState(null);
  const [max, setMax] = useState(0);
  const [qty, setQty] = useState(null);
  const [sub, setSub] = useState(null);
  const [loc, setLoc] = useState(null);
  const [reasonId, setReasonId] = useState(null);
  const [comments, setComments] = useState('');
  const [reasons, setReasons] = useState([]);

  const title = `${TITLES[mode]} - ${cur?.receipt ?? ''}`;
  const problem = (() => {
    if (!qty || qty <= 0) return 'Enter a quantity greater than zero.';
    if (qty > max) return `At most ${max} can be processed.`;
    if ((mode === 'reject' || mode === 'return-to-vendor') && !reasonId && !comments.trim()) return 'A reason or comment is required.';
    return null;
  })();

  const load = useCallback(
    async orgId => {
      setLoading(true);
      try {
        setRows(await http.get('/api/po/receiving/pending', { params: { orgId } }));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load receiving area', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [toast],
  );

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
    ctx.reasons().then(r => setReasons(r.filter(x => x.isActive))).catch(() => {});
  }, [ctx, toast]);

  useEffect(() => {
    if (ctx.orgId) load(ctx.orgId);
  }, [ctx.orgId, load]);

  const open = (m, r, mx) => {
    setMode(m);
    setCur(r);
    setMax(mx);
    setQty(mx);
    setSub(null);
    setLoc(null);
    setReasonId(null);
    setComments('');
    setVisible(true);
  };

  const run = async () => {
    if (!cur || problem) return;
    const body = { transactionId: cur.id, quantity: qty, date: today() };
    if (mode === 'deliver') Object.assign(body, { subInventoryId: sub, locatorId: loc });
    if (mode === 'reject' || mode === 'return-to-vendor') Object.assign(body, { reasonId, comments: comments.trim() || null });
    setBusy(true);
    try {
      await http.post(`/api/po/receiving/${mode}`, body);
      toast.add({ severity: 'success', summary: title });
      setVisible(false);
      await load(ctx.orgId);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Action failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Receiving area" subtitle="Inspect, deliver or return received goods" />
      <OrgBar />
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>GRN</th>
              <th>PO</th>
              <th>Item</th>
              <th>Routing</th>
              <th className="num">Received</th>
              <th className="num">To inspect</th>
              <th className="num">To deliver</th>
              <th className="num">Rejected</th>
              <th className="num">On-hand</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.id}>
                <td>{r.receipt}</td>
                <td>
                  {r.poNumber}-{r.lineNumber}
                </td>
                <td>
                  {r.itemCode ?? ''} {r.description} ({r.uom})
                </td>
                <td>{fmtLabel(r.routing)}</td>
                <td className="num">{fmtNumber(r.received, '1.0-4')}</td>
                <td className="num">{fmtNumber(r.awaitingInspection, '1.0-4')}</td>
                <td className="num"><b>{fmtNumber(r.awaitingDelivery, '1.0-4')}</b></td>
                <td className="num">{fmtNumber(r.rejectedToReturn, '1.0-4')}</td>
                <td className="num">{fmtNumber(r.onHand, '1.0-4')}</td>
                <td className="actions">
                  {auth.can('PO.RECEIVE') && (
                    <>
                      {r.awaitingInspection > 0 && (
                        <>
                          <UiButton label="Accept" size="small" onClick={() => open('accept', r, r.awaitingInspection)} />
                          <UiButton label="Reject" size="small" severity="danger" outlined onClick={() => open('reject', r, r.awaitingInspection)} />
                        </>
                      )}
                      {r.awaitingDelivery > 0 && <UiButton label="Deliver" size="small" icon="check" onClick={() => open('deliver', r, r.awaitingDelivery)} />}
                      {(r.rejectedToReturn > 0 || (r.routing !== 'Inspection' && r.awaitingDelivery > 0)) && (
                        <UiButton
                          label="Return"
                          size="small"
                          severity="secondary"
                          onClick={() => open('return-to-vendor', r, r.routing === 'Inspection' ? r.rejectedToReturn : r.awaitingDelivery)}
                        />
                      )}
                    </>
                  )}
                </td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={10}>
                  <EmptyState title="Receiving area is empty" message="Nothing is waiting for inspection or delivery in this organisation." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={title}
        visible={visible}
        onVisibleChange={setVisible}
        width="min(560px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setVisible(false)} />
            <UiButton label="Confirm" icon="check" loading={busy} disabled={!!problem} onClick={run} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="ra-qty">Quantity (max {fmtNumber(max, '1.0-4')})</label>
            <UiNumber inputId="ra-qty" value={qty} onChange={setQty} min={0} max={max} maxFractionDigits={4} ariaLabel="Quantity" />
          </div>
          {mode === 'deliver' && (
            <div className="field">
              <span className="label">Deliver to</span>
              <SubLoc orgId={ctx.orgId} sub={sub} onSubChange={setSub} loc={loc} onLocChange={setLoc} clearable />
            </div>
          )}
          {(mode === 'reject' || mode === 'return-to-vendor') && (
            <div className="field">
              <label htmlFor="ra-reason">Reason</label>
              <UiSelect
                inputId="ra-reason"
                options={reasons}
                optionLabel="name"
                optionValue="id"
                showClear
                value={reasonId}
                onChange={setReasonId}
                placeholder="Reason code"
                ariaLabel="Reason"
              />
            </div>
          )}
          <div className="field">
            <label htmlFor="ra-note">Comments</label>
            <input id="ra-note" className="ui-input" value={comments} onChange={e => setComments(e.target.value)} maxLength={500} aria-label="Comments" />
          </div>
        </div>
        {problem && <UiMessage severity="warn">{problem}</UiMessage>}
      </UiDialog>
    </>
  );
}
