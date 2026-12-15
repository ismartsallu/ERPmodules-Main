import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { GlAccount } from '@/components/erp/gl-account';
import { PageHeader, UiButton, UiMessage, UiNumber, UiSelect, UiTag, fmtNumber, useToast } from '@/components/ui';
import { useInvContext } from './inv-context';
import { ConfirmDialog, ItemPicker, SubLoc } from './parts';
import { moveOrderSeverity } from './txn-util';

const TYPES = ['Requisition', 'Replenishment'];
const MODES = [
  { label: 'To sub-inventory', value: 'sub' },
  { label: 'Issue to GL account', value: 'account' },
];

const blank = () => ({
  item: null,
  qty: null,
  fromSub: null,
  mode: 'sub',
  toSub: null,
  toLoc: null,
  toAccount: null,
  reason: null,
  allocated: 0,
  transacted: 0,
  status: 'Open',
  allocations: [],
});

/** Move order create / edit (draft) and workflow actions: submit, allocate, transact, cancel. */
export function MoveOrderDetail() {
  const { id: routeId } = useParams();
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();
  const ctx = useInvContext();

  const [id, setId] = useState(null);
  const [header, setHeader] = useState(null);
  const [type, setType] = useState('Requisition');
  const [description, setDescription] = useState('');
  const [dateRequired, setDateRequired] = useState(null);
  const [lines, setLines] = useState([blank()]);
  const [reasons, setReasons] = useState([]);
  const [shortages, setShortages] = useState([]);
  const [busy, setBusy] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [confirm, setConfirm] = useState({ act: 'cancel', header: '', message: '', label: '' });

  const editable = !header || header.status === 'Draft';
  const canTransact = ['Approved', 'PartiallyTransacted'].includes(header?.status ?? '');
  const canCancel = ['Draft', 'Approved', 'Rejected'].includes(header?.status ?? '');

  const problem = (() => {
    if (!ctx.orgId) return 'Select an inventory org.';
    if (!lines.length) return 'Add at least one line.';
    for (const [i, l] of lines.entries()) {
      if (!l.item || !l.qty || l.qty <= 0) return `Line ${i + 1}: pick an item and a quantity.`;
      if (l.mode === 'sub' && !l.toSub) return `Line ${i + 1}: choose a destination.`;
    }
    return null;
  })();

  const loadOrder = useCallback(
    async moId => {
      try {
        const d = await http.get(`/api/inv/move-orders/${moId}`);
        setId(d.id);
        setHeader(d);
        breadcrumbService.setDetail(d.number);
        setType(d.type);
        setDescription(d.description ?? '');
        setDateRequired(d.dateRequired);
        setLines(
          d.lines.map(l => ({
            id: l.id,
            lineNumber: l.lineNumber,
            item: { id: l.itemId, code: '#' + l.itemId, description: '', primaryUomId: 0, uom: null, label: '#' + l.itemId },
            qty: l.quantity,
            fromSub: l.fromSubInventoryId,
            mode: l.toSubInventoryId === null && l.toAccountId !== null ? 'account' : 'sub',
            toSub: l.toSubInventoryId,
            toLoc: l.toLocatorId,
            toAccount: l.toAccountId,
            reason: l.reasonId,
            allocated: l.quantityAllocated,
            transacted: l.quantityTransacted,
            status: l.status,
            allocations: l.allocations ?? [],
          })),
        );
        ctx.select(d.orgId);
        const items = new Map();
        await Promise.all(
          [...new Set(d.lines.map(l => l.itemId))].map(iid =>
            http
              .get(`/api/inv/items/${iid}`)
              .then(r => items.set(iid, { ...r.item, uom: null, label: `${r.item.code} - ${r.item.description}` }))
              .catch(() => {}),
          ),
        );
        setLines(ls => ls.map((l, n) => ({ ...l, item: items.get(d.lines[n].itemId) ?? l.item })));
      } catch (e) {
        toast.add({ severity: 'error', summary: 'Could not load move order', detail: errorText(e) });
      }
    },
    [ctx, toast],
  );

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
    ctx.reasons().then(r => setReasons(r.filter(x => x.isActive))).catch(() => {});
  }, [ctx, toast]);

  useEffect(() => {
    if (routeId && routeId !== 'new') loadOrder(+routeId);
    else {
      setId(null);
      setHeader(null);
      setLines([blank()]);
    }
  }, [routeId, loadOrder]);

  const patch = (i, p) => setLines(ls => ls.map((x, n) => (n === i ? { ...x, ...p } : x)));
  const add = () => setLines(ls => [...ls, blank()]);
  const remove = i => setLines(ls => ls.filter((_, n) => n !== i));

  const body = () => ({
    orgId: ctx.orgId,
    type,
    description: description.trim() || null,
    dateRequired: dateRequired || null,
    lines: lines.map(l => ({
      itemId: l.item.id,
      quantity: l.qty,
      uomId: null,
      fromSubInventoryId: l.fromSub,
      toSubInventoryId: l.mode === 'sub' ? l.toSub : null,
      toLocatorId: l.mode === 'sub' ? l.toLoc : null,
      toAccountId: l.mode === 'account' ? l.toAccount : null,
      reasonId: l.reason,
    })),
  });

  const save = async () => {
    if (problem) return;
    setBusy(true);
    try {
      const d = id ? await http.put(`/api/inv/move-orders/${id}`, body()) : await http.post('/api/inv/move-orders', body());
      toast.add({ severity: 'success', summary: 'Move order saved', detail: d.number });
      if (!id) navigate('/inv/move-orders/' + d.id, { replace: true });
      loadOrder(d.id);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not save', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const ask = act => {
    const text = {
      submit: ['Submit move order', 'Submit this move order for approval? It can no longer be edited.', 'Submit'],
      transact: ['Transact move order', 'Move all allocated stock now? This posts inventory transactions.', 'Transact'],
      cancel: ['Cancel move order', 'Cancel this move order and release its reservations?', 'Cancel move order'],
      allocate: ['Allocate', 'Allocate stock?', 'Allocate'],
    }[act];
    setConfirm({ act, header: text[0], message: text[1], label: text[2] });
    setConfirmOpen(true);
  };

  const runAction = async (act, reqBody = {}) => {
    if (!id) return;
    setBusy(true);
    try {
      const r = await http.post(`/api/inv/move-orders/${id}/${act}`, reqBody);
      setShortages(act === 'allocate' ? r.shortages ?? [] : []);
      toast.add({
        severity: act === 'allocate' && r.shortages?.length ? 'warn' : 'success',
        summary: { submit: 'Submitted', allocate: 'Allocation done', transact: 'Transacted', cancel: 'Cancelled' }[act],
        detail: (r.moveOrder ?? r).number,
      });
      setConfirmOpen(false);
      await loadOrder(id);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Action failed', detail: errorText(e) });
      setConfirmOpen(false);
    } finally {
      setBusy(false);
    }
  };

  const transactLine = l => runAction('transact', { lines: [{ lineId: l.id, quantity: null }] });

  return (
    <>
      <style>{`
        .mo-lines { overflow-x: auto; }
        .mo-lines table.ui-table td { vertical-align: top; }
        .mo-min-item { min-width: 15rem; }
        .mo-min-sub { min-width: 11rem; }
        .mo-min-dest { min-width: 17rem; }
        .mo-alloc { font-size: .78rem; color: var(--ui-text-muted); }
        .mo-bar { display: flex; flex-wrap: wrap; gap: .5rem; margin-top: 1rem; }
        ul.mo-short { margin: .25rem 0 0; padding-inline-start: 1.1rem; }
      `}</style>
      <PageHeader title={id ? `Move order ${header?.number ?? ''}` : 'New move order'} subtitle={header?.description ?? ''}>
        {header && <UiTag value={header.status} severity={moveOrderSeverity(header.status)} />}
      </PageHeader>

      {shortages.length > 0 && (
        <UiMessage severity="warn">
          Allocation is short on {shortages.length} line(s):
          <ul className="mo-short">
            {shortages.map(s => (
              <li key={s.lineNumber}>
                Line {s.lineNumber}: requested {fmtNumber(s.requested, '1.0-4')}, allocated {fmtNumber(s.allocated, '1.0-4')}, short{' '}
                {fmtNumber(s.shortage, '1.0-4')}
              </li>
            ))}
          </ul>
        </UiMessage>
      )}

      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="mo-type">Type</label>
            <UiSelect inputId="mo-type" options={TYPES} value={type} onChange={setType} disabled={!editable} ariaLabel="Move order type" />
          </div>
          <div className="field">
            <label htmlFor="mo-req">Date required</label>
            <input id="mo-req" className="ui-input" type="date" value={dateRequired ?? ''} onChange={e => setDateRequired(e.target.value || null)} disabled={!editable} />
          </div>
          <div className="field">
            <label htmlFor="mo-desc">Description</label>
            <input id="mo-desc" className="ui-input" value={description} onChange={e => setDescription(e.target.value)} maxLength={500} disabled={!editable} />
          </div>
        </div>
      </div>

      <div className="surface-card">
        <h3 className="card-title">Lines</h3>
        <div className="mo-lines">
          <div className="ui-table-wrap">
            <table className="ui-table">
              <thead>
                <tr>
                  <th>#</th>
                  <th>Item</th>
                  <th className="num">Qty</th>
                  <th>From sub-inv</th>
                  <th>Destination</th>
                  <th>Reason</th>
                  {id && (
                    <>
                      <th className="num">Allocated</th>
                      <th className="num">Transacted</th>
                      <th>Status</th>
                    </>
                  )}
                  <th className="actions"></th>
                </tr>
              </thead>
              <tbody>
                {lines.map((l, i) => (
                  <tr key={l.id ?? i}>
                    <td>{i + 1}</td>
                    <td className="mo-min-item">
                      {editable ? (
                        <ItemPicker value={l.item} onChange={v => patch(i, { item: v })} orgId={ctx.orgId} ariaLabel="Item" />
                      ) : (
                        <>
                          <b>{l.item?.code}</b> <span className="mo-alloc">{l.item?.description}</span>
                        </>
                      )}
                    </td>
                    <td className="num">
                      <UiNumber value={l.qty} onChange={v => patch(i, { qty: v })} min={0} maxFractionDigits={4} disabled={!editable} ariaLabel="Quantity" />
                    </td>
                    <td className="mo-min-sub">
                      <SubLoc
                        orgId={ctx.orgId}
                        sub={l.fromSub}
                        onSubChange={v => patch(i, { fromSub: v })}
                        showLoc={false}
                        clearable
                        disabled={!editable}
                        subLabel="From sub-inventory"
                      />
                    </td>
                    <td className="mo-min-dest">
                      <UiSelect
                        options={MODES}
                        optionLabel="label"
                        optionValue="value"
                        value={l.mode}
                        onChange={v => patch(i, { mode: v, toSub: null, toLoc: null, toAccount: null })}
                        disabled={!editable}
                        ariaLabel="Destination type"
                      />
                      {l.mode === 'sub' ? (
                        <SubLoc
                          orgId={ctx.orgId}
                          sub={l.toSub}
                          onSubChange={v => patch(i, { toSub: v })}
                          loc={l.toLoc}
                          onLocChange={v => patch(i, { toLoc: v })}
                          disabled={!editable}
                          subLabel="To sub-inventory"
                          locLabel="To locator"
                        />
                      ) : l.toAccount ? (
                        <GlAccount value={l.toAccount} disabled ariaLabel="Issue GL account" />
                      ) : (
                        <span className="mo-alloc">GL account from the Move order issue transaction type</span>
                      )}
                    </td>
                    <td>
                      <UiSelect
                        options={reasons}
                        optionLabel="name"
                        optionValue="id"
                        value={l.reason}
                        onChange={v => patch(i, { reason: v })}
                        showClear
                        disabled={!editable}
                        ariaLabel="Reason"
                      />
                    </td>
                    {id && (
                      <>
                        <td className="num">
                          {fmtNumber(l.allocated, '1.0-4')}
                          {l.allocations.map((a, idx) => (
                            <div key={idx} className="mo-alloc">
                              {fmtNumber(a.quantity, '1.0-4')}
                              {a.lotNumber ? ' lot ' + a.lotNumber : ''}
                            </div>
                          ))}
                        </td>
                        <td className="num">{fmtNumber(l.transacted, '1.0-4')}</td>
                        <td>
                          <UiTag
                            value={l.status}
                            severity={l.status === 'Closed' ? 'success' : l.status === 'Cancelled' ? 'danger' : l.status === 'Allocated' ? 'info' : 'secondary'}
                          />
                        </td>
                      </>
                    )}
                    <td className="actions">
                      {editable ? (
                        <UiButton icon="trash" text severity="danger" ariaLabel="Remove line" onClick={() => remove(i)} />
                      ) : (
                        canTransact &&
                        l.id &&
                        l.allocated > l.transacted && <UiButton label="Transact" size="small" outlined onClick={() => transactLine(l)} />
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
        {editable && <UiButton icon="plus" label="Add line" size="small" outlined onClick={add} />}
        {problem && editable && <UiMessage severity="warn">{problem}</UiMessage>}

        {auth.can('INV.MOVE_ORDER') && (
          <div className="mo-bar">
            {editable && (
              <>
                <UiButton label="Save" icon="save" loading={busy} disabled={!!problem} onClick={save} />
                {id && <UiButton label="Submit" icon="send" severity="success" loading={busy} disabled={!!problem} onClick={() => ask('submit')} />}
              </>
            )}
            {canTransact && (
              <>
                <UiButton label="Allocate" icon="box" loading={busy} onClick={() => runAction('allocate')} />
                <UiButton label="Transact all allocated" icon="check" severity="success" loading={busy} onClick={() => ask('transact')} />
              </>
            )}
            {canCancel && <UiButton label="Cancel move order" icon="ban" severity="danger" outlined onClick={() => ask('cancel')} />}
          </div>
        )}
      </div>

      <ConfirmDialog
        header={confirm.header}
        message={confirm.message}
        confirmLabel={confirm.label}
        severity={confirm.act === 'cancel' ? 'danger' : 'primary'}
        visible={confirmOpen}
        onVisibleChange={setConfirmOpen}
        busy={busy}
        onConfirmed={() => runAction(confirm.act)}
      />
    </>
  );
}
