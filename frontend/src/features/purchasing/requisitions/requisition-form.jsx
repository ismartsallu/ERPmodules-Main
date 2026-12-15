import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { ApAccountPicker } from '@/features/payables/invoices/ap-account-picker';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { Attachments } from '@/features/admin/files/attachments';
import { useInvContext } from '@/features/inventory/transactions/inv-context';
import { ConfirmDialog, ItemPicker, SubLoc } from '@/features/inventory/transactions/parts';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTag, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';
import { lineAmount, reqSeverity } from './req-util';

const TYPES = ['Item', 'Service', 'Repair', 'Internal'];
const DESTS = ['Inventory', 'Expense'];

const blankLine = () => ({
  item: null,
  description: '',
  uomId: null,
  qty: null,
  price: null,
  needBy: null,
  dest: 'Inventory',
  orgId: null,
  subId: null,
  account: null,
  supplierId: null,
  ordered: 0,
  pos: '',
  srcOrgId: null,
  srcSubId: null,
  received: 0,
});

/** Requisition create / edit (draft), submit, emergency submit, cancel, approval history and attachments. */
export function RequisitionForm() {
  const { id: routeId } = useParams();
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();
  const ctx = useInvContext();

  const [id, setId] = useState(null);
  const [header, setHeader] = useState(null);
  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [allOrgs, setAllOrgs] = useState([]);
  const [uoms, setUoms] = useState([]);
  const [suppliers, setSuppliers] = useState([]);
  const [type, setTypeState] = useState('Item');
  const [description, setDescription] = useState('');
  const [lines, setLines] = useState([blankLine()]);
  const [busy, setBusy] = useState(false);
  const [reason, setReason] = useState('');
  const [emergencyOpen, setEmergencyOpen] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [confirm, setConfirm] = useState({ act: 'cancel', header: '', message: '', label: '' });

  const isInternal = type === 'Internal';
  const orgs = allOrgs.filter(o => o.operatingUnitId === undefined || o.operatingUnitId === ouId);
  const editable = !header || header.status === 'Draft';
  const canEnter = auth.can('PO.REQ_ENTER');
  const canCancel = ['Draft', 'PendingApproval', 'Approved'].includes(header?.status ?? '') && !!id;
  const total = lines.reduce((s, l) => s + lineAmount(l.qty, l.price), 0);

  const problem = (() => {
    if (!ouId) return 'Select an operating unit.';
    for (const [i, l] of lines.entries()) {
      if (!l.qty || l.qty <= 0) return `Line ${i + 1}: enter a quantity.`;
      if (isInternal) {
        if (!l.item || !l.orgId) return `Line ${i + 1}: internal lines need an item and a destination organisation.`;
        if (!l.srcOrgId) return `Line ${i + 1}: pick the source organisation.`;
        if (l.srcOrgId === l.orgId) return `Line ${i + 1}: the source must differ from the destination.`;
        continue;
      }
      if (!l.item && (!l.description.trim() || !l.uomId)) return `Line ${i + 1}: pick an item, or give a description and UOM.`;
      if (l.dest === 'Inventory' ? !l.item || !l.orgId : !l.account)
        return `Line ${i + 1}: ${l.dest === 'Inventory' ? 'inventory lines need an item and an organisation' : 'expense lines need a GL account'}.`;
    }
    return lines.length ? null : 'Add at least one line.';
  })();

  const loadReq = useCallback(async reqId => {
    const d = await http.get(`/api/po/requisitions/${reqId}`);
    setId(d.id);
    setHeader(d);
    breadcrumbService.setDetail(d.number);
    setTypeState(d.type);
    setDescription(d.description);
    setOuId(d.operatingUnitId);
    setLines(
      d.lines.map(l => ({
        id: l.id,
        status: l.status,
        description: l.description,
        uomId: l.uomId,
        qty: l.quantity,
        price: l.unitPrice,
        needBy: l.needByDate,
        dest: l.destinationType,
        orgId: l.destinationOrgId,
        subId: l.subInventoryId,
        account: { id: l.chargeAccountId, code: l.chargeAccountCode },
        supplierId: l.suggestedSupplierId,
        ordered: l.quantityOrdered,
        pos: (l.purchaseOrders ?? []).map(p => p.number).join(', '),
        srcOrgId: l.sourceOrgId,
        srcSubId: l.sourceSubInventoryId,
        received: l.quantityReceived,
        item: l.itemId
          ? { id: l.itemId, code: l.itemCode ?? '#' + l.itemId, description: l.description, primaryUomId: l.uomId, uom: null, label: `${l.itemCode} - ${l.description}` }
          : null,
      })),
    );
  }, []);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const [ouList, uomList, sup] = await Promise.all([
          http.get('/api/org/operating-units'),
          ctx.uoms(),
          http.get('/api/po/suppliers', { params: { status: 'Active', take: '200' } }).catch(() => []),
        ]);
        if (!active) return;
        setOus(ouList);
        setUoms(uomList);
        setSuppliers(Array.isArray(sup) ? sup : sup.rows ?? []);
        http.get('/api/inv/orgs').then(o => active && setAllOrgs(o)).catch(() => {});
        if (routeId && routeId !== 'new') await loadReq(+routeId);
        else {
          setId(null);
          setHeader(null);
          setLines([blankLine()]);
          if (ouList.length === 1) setOuId(ouList[0].id);
        }
      } catch (e) {
        if (active) toast.add({ severity: 'error', summary: 'Could not load the form', detail: errorText(e) });
      }
    })();
    return () => {
      active = false;
    };
  }, [routeId, ctx, loadReq, toast]);

  const prevAccount = i => lines.slice(0, i).reverse().find(l => l.account)?.account?.id ?? null;

  const setType = t => {
    setTypeState(t);
    if (t === 'Internal') setLines(ls => ls.map(x => ({ ...x, dest: 'Inventory', account: null, supplierId: null })));
  };

  const patch = (i, p) => setLines(ls => ls.map((x, n) => (n === i ? { ...x, ...p } : x)));
  const add = () => setLines(ls => [...ls, blankLine()]);
  const remove = i => setLines(ls => ls.filter((_, n) => n !== i));
  const pickItem = (i, item) => patch(i, item ? { item, description: item.description, uomId: item.primaryUomId } : { item: null });

  const body = () => ({
    operatingUnitId: ouId,
    type,
    description: description.trim() || null,
    lines: lines.map(l => ({
      itemId: l.item?.id ?? null,
      description: l.description.trim() || null,
      uomId: l.uomId,
      quantity: l.qty,
      unitPrice: isInternal ? null : l.price,
      needByDate: l.needBy,
      destinationType: l.dest,
      destinationOrgId: l.dest === 'Inventory' ? l.orgId : null,
      subInventoryId: l.dest === 'Inventory' ? l.subId : null,
      chargeAccountId: l.dest === 'Expense' ? l.account?.id ?? null : null,
      suggestedSupplierId: isInternal ? null : l.supplierId,
      sourceOrgId: isInternal ? l.srcOrgId : null,
      sourceSubInventoryId: isInternal ? l.srcSubId : null,
    })),
  });

  const save = async () => {
    if (problem) return;
    setBusy(true);
    try {
      const d = id ? await http.put(`/api/po/requisitions/${id}`, body()) : await http.post('/api/po/requisitions', body());
      toast.add({ severity: 'success', summary: 'Requisition saved', detail: d.number });
      if (!id) navigate('/po/requisitions/' + d.id, { replace: true });
      await loadReq(d.id);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not save', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const ask = act => {
    const text = {
      submit: ['Submit requisition', 'Submit for approval? The budget is checked and reserved, and the requisition can no longer be edited.', 'Submit'],
      cancel: ['Cancel requisition', 'Cancel this requisition and release its budget reservation?', 'Cancel requisition'],
    }[act];
    setConfirm({ act, header: text[0], message: text[1], label: text[2] });
    setConfirmOpen(true);
  };

  const postAction = async (url, reqBody, done) => {
    setBusy(true);
    try {
      const d = await http.post(url, reqBody);
      toast.add({ severity: 'success', summary: done, detail: d.number });
      await loadReq(d.id);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Action failed', detail: errorText(e) });
    } finally {
      setConfirmOpen(false);
      setEmergencyOpen(false);
      setBusy(false);
    }
  };

  const runAct = act => postAction(`/api/po/requisitions/${id}/${act}`, {}, act === 'submit' ? 'Submitted' : 'Cancelled');
  const submitEmergency = () =>
    postAction(`/api/po/requisitions/${id}/submit`, { emergency: true, reason: reason.trim() }, 'Emergency requisition approved');
  const cancelLine = l => postAction(`/api/po/requisition-lines/${l.id}/cancel`, {}, 'Line cancelled');

  return (
    <>
      <style>{`
        .rf-lines { overflow-x: auto; }
        .rf-lines table.ui-table td { vertical-align: top; }
        .rf-min-item { min-width: 15rem; }
        .rf-min-dest { min-width: 16rem; }
        .rf-min-sm { min-width: 8rem; }
        .rf-muted { font-size: .78rem; color: var(--ui-text-muted); }
        .rf-bar { display: flex; flex-wrap: wrap; gap: .5rem; margin-top: 1rem; }
        .rf-total { text-align: end; font-weight: 600; margin-top: .5rem; }
        ol.rf-hist { margin: 0; padding-inline-start: 1.1rem; }
      `}</style>
      <PageHeader title={id ? `Requisition ${header?.number ?? ''}` : 'New requisition'} subtitle={header?.stage ?? ''}>
        {header && (
          <>
            <UiTag value={header.status} severity={reqSeverity(header.status)} />
            {header.isEmergency && <UiTag value="Emergency" severity="danger" />}
          </>
        )}
      </PageHeader>

      {header?.isEmergency && <UiMessage severity="warn">Emergency requisition: {fmtLabel(header?.emergencyReason)}</UiMessage>}

      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="rq-ou">Operating unit</label>
            <UiSelect
              inputId="rq-ou"
              options={ous}
              optionLabel="name"
              optionValue="id"
              value={ouId}
              onChange={setOuId}
              disabled={!editable || !!id}
              ariaLabel="Operating unit"
            />
          </div>
          <div className="field">
            <label htmlFor="rq-type">Type</label>
            <UiSelect inputId="rq-type" options={TYPES} value={type} onChange={setType} disabled={!editable} ariaLabel="Requisition type" />
          </div>
          <div className="field">
            <label htmlFor="rq-desc">Description</label>
            <input id="rq-desc" className="ui-input" value={description} onChange={e => setDescription(e.target.value)} maxLength={500} disabled={!editable} />
          </div>
        </div>
      </div>

      <div className="surface-card">
        <h3 className="card-title">Lines</h3>
        <div className="rf-lines">
          <div className="ui-table-wrap">
            <table className="ui-table">
              <thead>
                <tr>
                  <th>#</th>
                  <th>Item / description</th>
                  <th>UOM</th>
                  <th className="num">Qty</th>
                  <th className="num">{isInternal ? 'Avg cost' : 'Unit price'}</th>
                  <th className="num">Amount</th>
                  <th>Need by</th>
                  <th>Destination</th>
                  {isInternal ? <th>Source</th> : <th>Supplier</th>}
                  {id && <th>Status</th>}
                  <th className="actions"></th>
                </tr>
              </thead>
              <tbody>
                {lines.map((l, i) => (
                  <tr key={l.id ?? i}>
                    <td>{i + 1}</td>
                    <td className="rf-min-item">
                      {editable ? (
                        <>
                          <ItemPicker value={l.item} onChange={item => pickItem(i, item)} ariaLabel="Item" />
                          <input
                            className="ui-input"
                            value={l.description}
                            onChange={e => patch(i, { description: e.target.value })}
                            maxLength={500}
                            placeholder="Description"
                            aria-label={`Description ${i + 1}`}
                          />
                        </>
                      ) : (
                        <>
                          <b>{l.item?.code}</b> {l.description}
                        </>
                      )}
                    </td>
                    <td className="rf-min-sm">
                      <UiSelect
                        options={uoms}
                        optionLabel="code"
                        optionValue="id"
                        value={l.uomId}
                        onChange={v => patch(i, { uomId: v })}
                        filter
                        disabled={!editable}
                        ariaLabel="UOM"
                      />
                    </td>
                    <td className="num">
                      <UiNumber value={l.qty} onChange={v => patch(i, { qty: v })} min={0} maxFractionDigits={4} disabled={!editable} ariaLabel="Quantity" />
                    </td>
                    <td className="num">
                      {isInternal ? (
                        fmtNumber(l.price, '1.2-4')
                      ) : (
                        <UiNumber value={l.price} onChange={v => patch(i, { price: v })} min={0} maxFractionDigits={6} disabled={!editable} ariaLabel="Unit price" />
                      )}
                    </td>
                    <td className="num">{fmtNumber(lineAmount(l.qty, l.price), '1.2-2')}</td>
                    <td>
                      <input
                        className="ui-input"
                        type="date"
                        value={l.needBy ?? ''}
                        onChange={e => patch(i, { needBy: e.target.value || null })}
                        disabled={!editable}
                        aria-label={`Need by ${i + 1}`}
                      />
                    </td>
                    <td className="rf-min-dest">
                      {!isInternal && (
                        <UiSelect
                          options={DESTS}
                          value={l.dest}
                          onChange={v => patch(i, { dest: v, orgId: null, subId: null, account: null })}
                          disabled={!editable}
                          ariaLabel="Destination type"
                        />
                      )}
                      {l.dest === 'Inventory' ? (
                        <>
                          <UiSelect
                            options={orgs}
                            optionLabel="name"
                            optionValue="id"
                            value={l.orgId}
                            onChange={v => patch(i, { orgId: v, subId: null })}
                            disabled={!editable}
                            placeholder="Organisation"
                            ariaLabel="Destination organisation"
                          />
                          <SubLoc
                            orgId={l.orgId}
                            sub={l.subId}
                            onSubChange={v => patch(i, { subId: v })}
                            showLoc={false}
                            clearable
                            disabled={!editable}
                            subLabel="Sub-inventory"
                          />
                        </>
                      ) : editable ? (
                        <ApAccountPicker
                          ouId={ouId}
                          value={l.account?.id ?? null}
                          onChange={v => patch(i, { account: v ? { id: v, code: l.account?.id === v ? l.account?.code ?? '' : '' } : null })}
                          defaultId={prevAccount(i)}
                          ariaLabel={`GL account ${i + 1}`}
                        />
                      ) : (
                        l.account?.code
                      )}
                    </td>
                    {isInternal ? (
                      <td className="rf-min-dest">
                        <UiSelect
                          options={allOrgs}
                          optionLabel="name"
                          optionValue="id"
                          value={l.srcOrgId}
                          onChange={v => patch(i, { srcOrgId: v, srcSubId: null })}
                          disabled={!editable}
                          placeholder="Source organisation"
                          ariaLabel="Source organisation"
                        />
                        <SubLoc
                          orgId={l.srcOrgId}
                          sub={l.srcSubId}
                          onSubChange={v => patch(i, { srcSubId: v })}
                          showLoc={false}
                          clearable
                          disabled={!editable}
                          subLabel="Source sub-inventory"
                        />
                      </td>
                    ) : (
                      <td className="rf-min-sm">
                        <UiSelect
                          options={suppliers}
                          optionLabel="name"
                          optionValue="id"
                          value={l.supplierId}
                          onChange={v => patch(i, { supplierId: v })}
                          showClear
                          filter
                          disabled={!editable}
                          placeholder="Suggested"
                          ariaLabel="Suggested supplier"
                        />
                      </td>
                    )}
                    {id && (
                      <td>
                        <UiTag value={l.status ?? ''} severity={l.status === 'Cancelled' ? 'danger' : l.status === 'Ordered' ? 'success' : 'secondary'} />
                        {isInternal && (
                          <div className="rf-muted">
                            Shipped {fmtNumber(l.ordered, '1.0-4')}, received {fmtNumber(l.received, '1.0-4')}
                          </div>
                        )}
                        {l.pos && <div className="rf-muted">{l.pos}</div>}
                      </td>
                    )}
                    <td className="actions">
                      {editable ? (
                        <UiButton icon="trash" text severity="danger" ariaLabel="Remove line" onClick={() => remove(i)} />
                      ) : (
                        canEnter &&
                        l.id &&
                        l.status === 'Open' &&
                        ['PendingApproval', 'Approved'].includes(header?.status ?? '') && (
                          <UiButton label="Cancel line" size="small" outlined severity="danger" onClick={() => cancelLine(l)} />
                        )
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
        {editable && <UiButton icon="plus" label="Add line" size="small" outlined onClick={add} />}
        <div className="rf-total">Total: {fmtNumber(total, '1.2-2')} SAR</div>
        {editable && problem && <UiMessage severity="warn">{problem}</UiMessage>}

        {canEnter && (
          <div className="rf-bar">
            {editable && (
              <>
                <UiButton label="Save" icon="save" loading={busy} disabled={!!problem} onClick={save} />
                {id && (
                  <>
                    <UiButton label="Submit for approval" icon="send" severity="success" loading={busy} onClick={() => ask('submit')} />
                    {auth.can('PO.EMERGENCY') && (
                      <UiButton label="Emergency submit" icon="exclamation-triangle" severity="danger" outlined onClick={() => setEmergencyOpen(true)} />
                    )}
                  </>
                )}
              </>
            )}
            {canCancel && <UiButton label="Cancel requisition" icon="ban" severity="danger" outlined onClick={() => ask('cancel')} />}
          </div>
        )}
      </div>

      {header && (
        <>
          {header.approvals.length > 0 && (
            <div className="surface-card">
              <h3 className="card-title">Approval history</h3>
              {header.approvals.map((a, idx) => (
                <div key={idx}>
                  <p>
                    <UiTag value={a.status} severity={a.status === 'Approved' ? 'success' : a.status === 'Pending' ? 'warn' : 'danger'} />
                    {a.emergency && ` Emergency: ${fmtLabel(a.reason)}`}
                  </p>
                  <ol className="rf-hist">
                    {a.steps.map(s => (
                      <li key={s.seq}>
                        {s.approverName}: {fmtLabel(s.status)}
                        {s.comment ? `, "${s.comment}"` : ''}
                      </li>
                    ))}
                  </ol>
                </div>
              ))}
            </div>
          )}
          {header.purchaseOrders.length > 0 && (
            <div className="surface-card">
              <h3 className="card-title">Purchase orders</h3>
              {header.purchaseOrders.map(p => (
                <UiTag key={p.poId} value={p.number} severity="info" />
              ))}
            </div>
          )}
          <div className="surface-card">
            <h3 className="card-title">Attachments</h3>
            <Attachments entityType="PR" entityId={header.id} />
          </div>
        </>
      )}

      <ConfirmDialog
        header={confirm.header}
        message={confirm.message}
        confirmLabel={confirm.label}
        severity={confirm.act === 'cancel' ? 'danger' : 'primary'}
        visible={confirmOpen}
        onVisibleChange={setConfirmOpen}
        busy={busy}
        onConfirmed={() => runAct(confirm.act)}
      />

      <UiDialog
        header="Emergency submit"
        visible={emergencyOpen}
        onVisibleChange={setEmergencyOpen}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setEmergencyOpen(false)} />
            <UiButton label="Submit as emergency" severity="danger" loading={busy} disabled={!reason.trim()} onClick={submitEmergency} />
          </>
        }
      >
        <p>An emergency requisition is approved immediately. The budget is still checked and reserved. A reason is recorded in the audit trail.</p>
        <div className="field">
          <label htmlFor="em-reason">Reason</label>
          <textarea id="em-reason" className="ui-input" rows={3} maxLength={500} value={reason} onChange={e => setReason(e.target.value)} />
        </div>
      </UiDialog>
    </>
  );
}
