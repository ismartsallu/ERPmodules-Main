import { useCallback, useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiSelect, UiTab, UiTableWrap, UiTabs, UiTag, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';
import { useInvContext } from './inv-context';
import { ItemPicker, OrgBar } from './parts';
import { expirySeverity } from './txn-util';

const WINDOWS = [
  { label: '7 days', value: 7 },
  { label: '30 days', value: 30 },
  { label: '60 days', value: 60 },
  { label: '90 days', value: 90 },
];
const STATUSES = ['InStock', 'Issued', 'InTransit'];

/** Lots with expiry tags, and serial lookup by item. */
export function Lots() {
  const toast = useToast();
  const ctx = useInvContext();

  const [tab, setTab] = useState('lots');
  const [item, setItem] = useState(null);
  const [serialItem, setSerialItem] = useState(null);
  const [days, setDays] = useState(null);
  const [status, setStatus] = useState(null);
  const [q, setQ] = useState('');
  const [lotRows, setLotRows] = useState([]);
  const [serialRows, setSerialRows] = useState([]);
  const [subs, setSubs] = useState(() => new Map());
  const [loadingLots, setLoadingLots] = useState(false);
  const [loadingSerials, setLoadingSerials] = useState(false);

  const queryLower = q.trim().toLowerCase();
  const shownSerials = queryLower ? serialRows.filter(s => s.serial.toLowerCase().includes(queryLower)) : serialRows;
  const subName = id => (id ? subs.get(id) ?? id : '');

  const loadLots = useCallback(
    async (orgId = ctx.orgId) => {
      if (!orgId) return;
      const params = { orgId: String(orgId) };
      if (item) params.itemId = String(item.id);
      if (days !== null) params.expiringWithinDays = String(days);
      setLoadingLots(true);
      try {
        setLotRows(await http.get('/api/inv/lots', { params }));
      } catch (e) {
        setLotRows([]);
        toast.add({ severity: 'error', summary: 'Could not load lots', detail: errorText(e) });
      } finally {
        setLoadingLots(false);
      }
    },
    [ctx.orgId, item, days, toast],
  );

  const loadSerials = async () => {
    if (!serialItem) return;
    const params = { itemId: String(serialItem.id) };
    if (ctx.orgId) params.orgId = String(ctx.orgId);
    if (status) params.status = status;
    setLoadingSerials(true);
    try {
      setSerialRows(await http.get('/api/inv/serials', { params }));
    } catch (e) {
      setSerialRows([]);
      toast.add({ severity: 'error', summary: 'Could not load serials', detail: errorText(e) });
    } finally {
      setLoadingSerials(false);
    }
  };

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
  }, [ctx, toast]);

  useEffect(() => {
    setSerialRows([]);
    if (!ctx.orgId) return;
    loadLots(ctx.orgId);
    ctx
      .subInventories(ctx.orgId)
      .then(l => setSubs(new Map(l.map(s => [s.id, s.code]))))
      .catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ctx.orgId]);

  return (
    <>
      <style>{`
        .lt-sub { color: var(--ui-text-muted); font-size: .8rem; }
        .lt-code { font-weight: 600; font-family: monospace; }
      `}</style>
      <PageHeader title="Lots & serials" />
      <OrgBar />
      <UiTabs value={tab} onValueChange={setTab}>
        <UiTab value="lots" label="Lots" icon="box">
          <section className="toolbar" aria-label="Lot filters">
            <div className="field min-w-64">
              <label htmlFor="l-item">Item</label>
              <ItemPicker inputId="l-item" value={item} onChange={setItem} orgId={ctx.orgId} />
            </div>
            <div className="field">
              <label htmlFor="l-exp">Expiring within</label>
              <UiSelect inputId="l-exp" options={WINDOWS} optionLabel="label" optionValue="value" value={days} onChange={setDays} showClear placeholder="Any" ariaLabel="Expiring within" />
            </div>
            <UiButton label="Search" icon="search" onClick={() => loadLots()} />
          </section>
          <UiTableWrap loading={loadingLots}>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Item</th>
                  <th>Lot</th>
                  <th>Expiry</th>
                  <th>Status</th>
                  <th>Sub-inventory</th>
                  <th>Locator</th>
                  <th>UOM</th>
                  <th className="num">Quantity</th>
                  <th className="num">Value</th>
                </tr>
              </thead>
              <tbody>
                {lotRows.map((l, idx) => (
                  <tr key={idx}>
                    <td>
                      <span className="lt-code">{l.itemCode}</span>
                      <div className="lt-sub">{l.description}</div>
                    </td>
                    <td>{l.lotNumber}</td>
                    <td>
                      {l.expiryDate ? (
                        <>
                          {l.expiryDate}{' '}
                          <UiTag
                            severity={expirySeverity(l.daysToExpiry)}
                            value={l.daysToExpiry < 0 ? `Expired ${-l.daysToExpiry}d ago` : `${l.daysToExpiry}d left`}
                          />
                        </>
                      ) : (
                        <span className="lt-sub">No expiry</span>
                      )}
                    </td>
                    <td>{fmtLabel(l.lotStatus)}</td>
                    <td>{l.subInventory}</td>
                    <td>{l.locator}</td>
                    <td>{l.uom}</td>
                    <td className="num">{fmtNumber(l.quantity, '1.0-4')}</td>
                    <td className="num">{fmtNumber(l.value, '1.2-2')}</td>
                  </tr>
                ))}
                {!lotRows.length && !loadingLots && (
                  <tr>
                    <td colSpan={9}>
                      <EmptyState title="No lots" message="No lot-controlled stock matches these filters." />
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </UiTab>

        <UiTab value="serials" label="Serials" icon="list">
          <section className="toolbar" aria-label="Serial filters">
            <div className="field min-w-64">
              <label htmlFor="s-item">Item</label>
              <ItemPicker inputId="s-item" value={serialItem} onChange={setSerialItem} orgId={ctx.orgId} />
            </div>
            <div className="field">
              <label htmlFor="s-status">Status</label>
              <UiSelect inputId="s-status" options={STATUSES} value={status} onChange={setStatus} showClear placeholder="Any" ariaLabel="Serial status" />
            </div>
            <div className="field">
              <label htmlFor="s-q">Find serial</label>
              <input id="s-q" className="ui-input" value={q} onChange={e => setQ(e.target.value)} placeholder="Contains..." />
            </div>
            <UiButton label="Search" icon="search" disabled={!serialItem} onClick={loadSerials} />
          </section>
          <UiTableWrap loading={loadingSerials}>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Serial</th>
                  <th>Status</th>
                  <th>Sub-inventory</th>
                  <th>Lot</th>
                  <th className="num">Last transaction</th>
                </tr>
              </thead>
              <tbody>
                {shownSerials.map(s => (
                  <tr key={s.serial}>
                    <td className="lt-code">{s.serial}</td>
                    <td><UiTag value={s.status} severity={s.status === 'InStock' ? 'success' : s.status === 'InTransit' ? 'warn' : 'secondary'} /></td>
                    <td>{subName(s.subInventoryId)}</td>
                    <td>{s.lotNumber}</td>
                    <td className="num">{s.lastTransactionId}</td>
                  </tr>
                ))}
                {!shownSerials.length && !loadingSerials && (
                  <tr>
                    <td colSpan={5}>
                      <EmptyState title="No serials" message={serialItem ? 'No serial numbers match.' : 'Pick an item to look up its serial numbers.'} />
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </UiTab>
      </UiTabs>
    </>
  );
}
