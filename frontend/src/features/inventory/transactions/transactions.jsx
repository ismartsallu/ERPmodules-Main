import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { JournalRef } from '@/features/gl/journals/journal-ref';
import { PageHeader, UiButton, UiMessage, UiNumber, UiSelect, UiTag, fmtNumber, useToast } from '@/components/ui';
import { useInvContext } from './inv-context';
import { AccountPicker, ItemPicker, LotSerial, OrgBar, SubLoc } from './parts';
import { lotError, serialError, today } from './txn-util';

const TYPES = [
  { code: 'MISC_RECEIPT', label: 'Misc receipt', dest: 'none' },
  { code: 'MISC_ISSUE', label: 'Misc issue', dest: 'none' },
  { code: 'SUBINV_TRANSFER', label: 'Sub-inventory transfer', dest: 'sub' },
  { code: 'DIRECT_ORG_TRANSFER', label: 'Direct org transfer', dest: 'org-sub' },
  { code: 'INTERORG_SHIP', label: 'In-transit shipment', dest: 'org' },
];

/** Miscellaneous receipt / issue, sub-inventory transfer, direct org transfer and in-transit shipment in one page. */
export function InvTransactions() {
  const toast = useToast();
  const auth = useAuth();
  const ctx = useInvContext();

  const [type, setTypeState] = useState('MISC_RECEIPT');
  const [item, setItemState] = useState(null);
  const [qty, setQty] = useState(null);
  const [uomId, setUomId] = useState(null);
  const [fromSub, setFromSub] = useState(null);
  const [fromLoc, setFromLoc] = useState(null);
  const [toOrg, setToOrgState] = useState(null);
  const [toSub, setToSub] = useState(null);
  const [toLoc, setToLoc] = useState(null);
  const [reason, setReason] = useState(null);
  const [account, setAccount] = useState(null);
  const [itemOrgs, setItemOrgs] = useState(null);
  const [unitCost, setUnitCost] = useState(null);
  const [reference, setReference] = useState('');
  const [date, setDate] = useState(today);
  const [lots, setLots] = useState([]);
  const [serials, setSerials] = useState([]);

  const [uoms, setUoms] = useState([]);
  const [reasons, setReasons] = useState([]);
  const [ctl, setCtl] = useState(null);
  const [avail, setAvail] = useState(null);
  const [busy, setBusy] = useState(false);
  const [created, setCreated] = useState([]);

  const dest = TYPES.find(t => t.code === type).dest;
  const otherOrgs = ctx.orgs.filter(o => o.id !== ctx.orgId);
  const uomOptions = (() => {
    const prim = uoms.find(u => u.id === item?.primaryUomId);
    return prim ? uoms.filter(u => u.classId === prim.classId) : [];
  })();
  const needLots = !!ctl?.lotControlled;
  const needSerials = ctl?.serialControl === 'AtReceipt' || (ctl?.serialControl === 'AtIssue' && type === 'MISC_ISSUE');
  const sourceAvail =
    !avail || !fromSub
      ? 0
      : avail.rows.filter(r => r.subInventoryId === fromSub && (!fromLoc || r.locatorId === fromLoc)).reduce((t, r) => t + r.available, 0);
  const ids = created.map(c => c.id).join(', ');
  const journals = [...new Set(created.map(c => c.glJournalId).filter(Boolean))];
  const shipment = created.find(c => c.shipmentNumber)?.shipmentNumber ?? null;

  const problem = (() => {
    if (!ctx.orgId) return 'Select an inventory org.';
    if (!item) return 'Pick an item.';
    if (itemOrgs && !itemOrgs.includes(ctx.orgId)) return 'The item is not assigned to this organisation.';
    if (itemOrgs && dest !== 'none' && dest !== 'sub' && toOrg && !itemOrgs.includes(toOrg))
      return 'The item is not assigned to the destination organisation. Assign it there first.';
    if (!qty || qty <= 0) return 'Enter a quantity greater than zero.';
    if (!fromSub) return type === 'MISC_RECEIPT' ? 'Pick the receiving sub-inventory.' : 'Pick the source sub-inventory.';
    if (type === 'MISC_RECEIPT' && unitCost === null) return 'Unit cost is required for a receipt.';
    if ((type === 'MISC_RECEIPT' || type === 'MISC_ISSUE') && !account) return 'A distribution account is required.';
    if ((dest === 'org' || dest === 'org-sub') && !toOrg) return 'Pick the destination org.';
    if ((dest === 'sub' || dest === 'org-sub') && !toSub) return 'Pick the destination sub-inventory.';
    if (needLots) {
      const e = lotError(lots, qty);
      if (e) return e;
    }
    if (needSerials) {
      const e = serialError(serials, qty);
      if (e) return e;
    }
    return null;
  })();

  const loadItem = useCallback(
    async (itemId, orgId) => {
      const [orgs, a] = await Promise.all([
        http.get(`/api/inv/items/${itemId}/orgs`).catch(() => []),
        http.get(`/api/inv/items/${itemId}/availability`, { params: { orgId } }).catch(() => null),
      ]);
      const io = orgs.find(o => o.orgId === orgId);
      setItemOrgs(orgs.filter(o => o.isActive !== false).map(o => o.orgId));
      setCtl(io ? { lotControlled: io.lotControlled, serialControl: io.serialControl } : { lotControlled: false, serialControl: 'None' });
      setAvail(a);
      if (io === undefined) toast.add({ severity: 'warn', summary: 'Item not in this org', detail: 'The item is not assigned to the selected inventory org.' });
    },
    [toast],
  );

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
    ctx.uoms().then(setUoms).catch(() => {});
    ctx.reasons().then(r => setReasons(r.filter(x => x.isActive))).catch(() => {});
  }, [ctx, toast]);

  useEffect(() => {
    setItemState(null);
    setFromSub(null);
    setToOrgState(null);
    setToSub(null);
    setAccount(null);
  }, [ctx.orgId]);

  useEffect(() => {
    setCtl(null);
    setAvail(null);
    setLots([]);
    setSerials([]);
    setItemOrgs(null);
    setUomId(item?.primaryUomId ?? null);
    if (item && ctx.orgId) loadItem(item.id, ctx.orgId);
  }, [item, ctx.orgId, loadItem]);

  const setType = c => {
    const nextDest = TYPES.find(t => t.code === c).dest;
    setTypeState(c);
    setLots([]);
    setSerials([]);
    if (nextDest !== dest) {
      setToOrgState(null);
      setToSub(null);
      setToLoc(null);
    }
  };

  const setToOrg = oid => {
    setToOrgState(oid);
    setToSub(null);
    setToLoc(null);
  };

  const reset = () => {
    setItemState(null);
    setQty(null);
    setFromSub(null);
    setReference('');
    setUnitCost(null);
    setAccount(null);
    setReason(null);
    setCreated([]);
  };

  const submit = async e => {
    e?.preventDefault?.();
    if (problem || busy) return;
    const body = {
      orgId: ctx.orgId,
      transactionTypeCode: type,
      transactionDate: date,
      itemId: item.id,
      quantity: qty,
      uomId,
      subInventoryId: fromSub,
      locatorId: fromLoc,
      lots: needLots ? lots.map(l => ({ lotNumber: l.lotNumber.trim(), expiryDate: l.expiryDate || null, quantity: l.quantity })) : null,
      serials: needSerials ? serials : null,
      transferOrgId: dest === 'org' || dest === 'org-sub' ? toOrg : null,
      transferSubInventoryId: dest === 'sub' || dest === 'org-sub' ? toSub : null,
      transferLocatorId: dest === 'sub' || dest === 'org-sub' ? toLoc : null,
      unitCost: type === 'MISC_RECEIPT' ? unitCost : null,
      distributionAccountId: account,
      reasonId: reason,
      reference: reference.trim() || null,
    };
    setBusy(true);
    try {
      const createdRows = await http.post('/api/inv/transactions', body);
      setCreated(createdRows);
      toast.add({
        severity: 'success',
        summary: 'Transaction posted',
        detail: `Transaction ${createdRows.map(r => '#' + r.id).join(', ')}${createdRows.find(r => r.glJournalId) ? ' - journal posted' : ''}`,
      });
      setQty(null);
      setLots([]);
      setSerials([]);
      loadItem(item.id, ctx.orgId);
    } catch (err) {
      toast.add({ severity: 'error', summary: 'Transaction failed', detail: errorText(err) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <style>{`
        .it-types { display: flex; flex-wrap: wrap; gap: .4rem; margin-bottom: 1rem; }
        .it-avail { display: flex; flex-wrap: wrap; gap: .5rem; align-items: center; font-size: .85rem; color: var(--ui-text-muted); margin-top: .25rem; }
        .it-result a { font-weight: 600; }
      `}</style>
      <PageHeader title="Inventory transactions" subtitle="Receipts, issues and transfers" />
      <OrgBar />
      <div className="surface-card">
        <div className="it-types" role="tablist" aria-label="Transaction type">
          {TYPES.map(t => (
            <UiButton key={t.code} label={t.label} size="small" outlined={type !== t.code} role="tab" onClick={() => setType(t.code)} />
          ))}
        </div>

        <form className="form-grid cols-3" onSubmit={submit}>
          <div className="field span-2">
            <label htmlFor="t-item">Item</label>
            <ItemPicker inputId="t-item" value={item} onChange={setItemState} orgId={ctx.orgId} />
            {avail && (
              <div className="it-avail">
                <span>
                  On hand <b>{fmtNumber(avail.onHand, '1.0-4')}</b>
                </span>
                <span>
                  Reserved <b>{fmtNumber(avail.reserved, '1.0-4')}</b>
                </span>
                <span>
                  Available <b>{fmtNumber(avail.available, '1.0-4')}</b>
                </span>
                {fromSub && <UiTag value={`At source: ${fmtNumber(sourceAvail, '1.0-4')}`} severity="info" />}
              </div>
            )}
          </div>
          <div className="field">
            <label htmlFor="t-date">Transaction date</label>
            <input id="t-date" className="ui-input" type="date" value={date} onChange={e => setDate(e.target.value)} required />
          </div>

          <div className="field">
            <label htmlFor="t-qty">Quantity</label>
            <UiNumber inputId="t-qty" value={qty} onChange={setQty} min={0} maxFractionDigits={4} ariaLabel="Quantity" />
          </div>
          <div className="field">
            <label htmlFor="t-uom">UOM</label>
            <UiSelect inputId="t-uom" options={uomOptions} optionLabel="code" optionValue="id" value={uomId} onChange={setUomId} disabled={!item} ariaLabel="Unit of measure" />
          </div>
          {type === 'MISC_RECEIPT' ? (
            <div className="field">
              <label htmlFor="t-cost">Unit cost</label>
              <UiNumber inputId="t-cost" value={unitCost} onChange={setUnitCost} min={0} maxFractionDigits={6} ariaLabel="Unit cost" />
            </div>
          ) : (
            <div></div>
          )}

          <div className="field span-2">
            <span className="label">{type === 'MISC_RECEIPT' ? 'Receive into' : 'From'} sub-inventory / locator</span>
            <SubLoc
              orgId={ctx.orgId}
              sub={fromSub}
              onSubChange={setFromSub}
              loc={fromLoc}
              onLocChange={setFromLoc}
              subLabel={type === 'MISC_RECEIPT' ? 'Receive into sub-inventory' : 'From sub-inventory'}
              locLabel="From locator"
            />
          </div>
          <div></div>

          {(dest === 'org-sub' || dest === 'org') && (
            <div className="field">
              <label htmlFor="t-toorg">To org</label>
              <UiSelect inputId="t-toorg" options={otherOrgs} optionLabel="name" optionValue="id" value={toOrg} onChange={setToOrg} ariaLabel="Destination organisation" />
            </div>
          )}
          {(dest === 'sub' || dest === 'org-sub') && (
            <div className="field span-2">
              <span className="label">To sub-inventory / locator</span>
              <SubLoc
                orgId={dest === 'sub' ? ctx.orgId : toOrg}
                sub={toSub}
                onSubChange={setToSub}
                loc={toLoc}
                onLocChange={setToLoc}
                subLabel="To sub-inventory"
                locLabel="To locator"
              />
            </div>
          )}

          {(type === 'MISC_RECEIPT' || type === 'MISC_ISSUE') && (
            <>
              <div className="field span-2">
                <label htmlFor="t-acct">Distribution account</label>
                <AccountPicker inputId="t-acct" value={account} onChange={setAccount} orgId={ctx.orgId} ariaLabel="Distribution account" />
              </div>
              <div></div>
            </>
          )}
          <div className="field">
            <label htmlFor="t-reason">Reason</label>
            <UiSelect inputId="t-reason" options={reasons} optionLabel="name" optionValue="id" value={reason} onChange={setReason} showClear ariaLabel="Reason" />
          </div>
          <div className="field span-2">
            <label htmlFor="t-ref">Reference</label>
            <input id="t-ref" className="ui-input" value={reference} onChange={e => setReference(e.target.value)} maxLength={240} placeholder="Document or note" />
          </div>
        </form>

        {(needLots || needSerials) && (
          <div className="mt-4">
            <LotSerial
              lots={lots}
              onLotsChange={setLots}
              serials={serials}
              onSerialsChange={setSerials}
              needLots={needLots}
              needSerials={needSerials}
              qty={qty}
              expiry={type === 'MISC_RECEIPT'}
            />
          </div>
        )}
        {problem && !(created.length > 0 && !qty) && <UiMessage severity="warn">{problem}</UiMessage>}
        <div className="form-actions">
          <UiButton label="Reset" severity="secondary" text onClick={reset} />
          <UiButton label="Post transaction" icon="check" loading={busy} disabled={!!problem || !auth.can('INV.TRANSACT')} onClick={submit} />
        </div>
      </div>

      {created.length > 0 && (
        <div className="surface-card it-result" role="status">
          <h3 className="card-title">Posted</h3>
          <p>
            Transaction ids: {ids}.{' '}
            {journals.map(j => (
              <span key={j}>
                Journal <JournalRef id={j} />{' '}
              </span>
            ))}
            {shipment && (
              <>
                Shipment <b>{shipment}</b>.
              </>
            )}
          </p>
        </div>
      )}
    </>
  );
}
