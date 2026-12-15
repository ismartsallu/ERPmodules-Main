import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, StatCard, UiButton, UiNumber, UiTableWrap, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';
import { useInvContext } from './inv-context';
import { ConfirmDialog, ItemPicker, OrgBar } from './parts';
import { today } from './txn-util';

/** Weighted-average cost of an item in the org's cost pool, its history, and a cost update form. */
export function Costs() {
  const toast = useToast();
  const canUpdate = useAuth().can('INV.COST_UPDATE');
  const ctx = useInvContext();

  const [item, setItem] = useState(null);
  const [cost, setCost] = useState(null);
  const [history, setHistory] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [newCost, setNewCost] = useState(null);
  const [date, setDate] = useState(today);
  const [reference, setReference] = useState('');

  const load = useCallback(
    async (it = item, o = ctx.orgId) => {
      setCost(null);
      setHistory([]);
      if (!it || !o) return;
      setLoading(true);
      try {
        const params = { orgId: o };
        const [c, h] = await Promise.all([
          http.get(`/api/inv/items/${it.id}/cost`, { params }),
          http.get(`/api/inv/items/${it.id}/cost-history`, { params }),
        ]);
        setCost(c);
        setHistory([...h].reverse());
        setNewCost(c.unitCost);
      } catch (e) {
        toast.add({ severity: 'error', summary: 'Could not load cost', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [item, ctx.orgId, toast],
  );

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
  }, [ctx, toast]);

  useEffect(() => {
    load(item, ctx.orgId);
  }, [item, ctx.orgId, load]);

  const update = async () => {
    setBusy(true);
    try {
      await http.post('/api/inv/cost-updates', {
        orgId: ctx.orgId,
        itemId: item.id,
        newUnitCost: newCost,
        date,
        reference: reference.trim() || null,
      });
      toast.add({ severity: 'success', summary: 'Cost updated', detail: `${item.code} now ${newCost}` });
      setConfirmOpen(false);
      setReference('');
      await load(item, ctx.orgId);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Cost update failed', detail: errorText(e) });
      setConfirmOpen(false);
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <style>{`
        .cost-grid { display: grid; grid-template-columns: minmax(0, 2fr) minmax(18rem, 1fr); gap: 1rem; align-items: start; }
        @media (max-width: 900px) { .cost-grid { grid-template-columns: 1fr; } }
      `}</style>
      <PageHeader title="Item cost" subtitle="Weighted-average cost per cost pool" />
      <OrgBar />
      <div className="toolbar">
        <div className="field min-w-80">
          <label htmlFor="c-item">Item</label>
          <ItemPicker inputId="c-item" value={item} onChange={setItem} orgId={ctx.orgId} />
        </div>
      </div>
      {cost ? (
        <>
          <div className="kpis">
            <StatCard label="Unit cost" value={fmtNumber(cost.unitCost, '1.2-4')} icon="tag" />
            <StatCard label="On hand (pool)" value={fmtNumber(cost.onHand, '1.0-4')} icon="box" />
            <StatCard label="Value" value={fmtNumber(cost.unitCost * cost.onHand, '1.2-2')} icon="wallet" />
            <StatCard label="Cost pool" value={cost.costPool} icon="database" />
            <StatCard label="Last updated" value={cost.updatedAt ? cost.updatedAt.slice(0, 10) : 'Never'} icon="clock" />
          </div>
          <div className="cost-grid">
            <UiTableWrap loading={loading}>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Date</th>
                    <th>Action</th>
                    <th className="num">Qty</th>
                    <th className="num">Unit cost</th>
                    <th className="num">New average</th>
                    <th>Reference</th>
                  </tr>
                </thead>
                <tbody>
                  {history.map(h => (
                    <tr key={h.transactionId}>
                      <td>{h.transactionDate}</td>
                      <td>{fmtLabel(h.action)}</td>
                      <td className="num">{fmtNumber(h.quantity, '1.0-4')}</td>
                      <td className="num">{fmtNumber(h.unitCost, '1.2-4')}</td>
                      <td className="num"><b>{fmtNumber(h.newAverageCost, '1.2-4')}</b></td>
                      <td>{h.reference}</td>
                    </tr>
                  ))}
                  {!history.length && (
                    <tr>
                      <td colSpan={6}>
                        <EmptyState title="No cost history" message="This item has no movements in the selected org yet." />
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
            {canUpdate && (
              <aside className="surface-card">
                <h3 className="card-title">Update cost</h3>
                <div className="form-grid cols-1">
                  <div className="field">
                    <label htmlFor="u-cost">New unit cost</label>
                    <UiNumber inputId="u-cost" value={newCost} onChange={setNewCost} min={0} maxFractionDigits={6} ariaLabel="New unit cost" />
                  </div>
                  <div className="field">
                    <label htmlFor="u-date">Effective date</label>
                    <input id="u-date" className="ui-input" type="date" value={date} onChange={e => setDate(e.target.value)} />
                  </div>
                  <div className="field">
                    <label htmlFor="u-ref">Reference</label>
                    <input id="u-ref" className="ui-input" value={reference} onChange={e => setReference(e.target.value)} maxLength={240} placeholder="Reason for the change" />
                  </div>
                </div>
                <div className="form-actions">
                  <UiButton label="Update cost" icon="check" disabled={newCost === null} onClick={() => setConfirmOpen(true)} />
                </div>
              </aside>
            )}
          </div>
        </>
      ) : item ? (
        <EmptyState title="Loading cost" message="Fetching the cost of this item." />
      ) : (
        <EmptyState title="Pick an item" message="Choose an item to view its current cost and history." />
      )}
      <ConfirmDialog
        header="Update item cost"
        message={`Set the unit cost of ${item?.code ?? ''} to ${newCost ?? 0}? This posts a cost-update transaction and revalues on-hand stock.`}
        confirmLabel="Update"
        visible={confirmOpen}
        onVisibleChange={setConfirmOpen}
        busy={busy}
        onConfirmed={update}
      />
    </>
  );
}
