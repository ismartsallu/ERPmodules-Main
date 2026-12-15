import { useCallback, useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';
import { useInvContext } from './inv-context';
import { ItemPicker, OrgBar } from './parts';

const iso = d => d.toISOString().slice(0, 10);
const SOURCES = ['INVENTORY', 'PO', 'SO', 'MOVE_ORDER', 'PHYSICAL'];

/** Material transaction history with date range, type, sub-inventory, source and item filters; server paged. */
export function MaterialTransactions() {
  const [searchParams] = useSearchParams();
  const toast = useToast();
  const ctx = useInvContext();

  const [from, setFrom] = useState(() => iso(new Date(Date.now() - 30 * 864e5)));
  const [to, setTo] = useState(() => iso(new Date()));
  const [item, setItem] = useState(() => {
    const id = searchParams.get('itemId');
    if (!id) return null;
    const code = searchParams.get('itemCode') ?? '';
    return { id: +id, code, description: '', primaryUomId: 0, uom: null, label: code || '#' + id };
  });
  const [typeId, setTypeId] = useState(null);
  const [subId, setSubId] = useState(null);
  const [source, setSource] = useState(null);
  const [types, setTypes] = useState([]);
  const [subs, setSubs] = useState([]);
  const [rows, setRows] = useState([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(50);
  const [loading, setLoading] = useState(false);

  const load = useCallback(
    async (orgId = ctx.orgId, p = page, ps = size) => {
      if (!orgId) return;
      const params = { orgId: String(orgId), from, to, page: String(p + 1), pageSize: String(ps) };
      if (item) params.itemId = String(item.id);
      if (typeId) params.transactionTypeId = String(typeId);
      if (subId) params.subInventoryId = String(subId);
      if (source) params.sourceType = source;
      setLoading(true);
      try {
        const r = await http.get('/api/inv/material-transactions', { params });
        setRows(r.rows ?? []);
        setTotal(r.total ?? 0);
      } catch (e) {
        setRows([]);
        setTotal(0);
        toast.add({ severity: 'error', summary: 'Could not load transactions', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [ctx.orgId, page, size, from, to, item, typeId, subId, source, toast],
  );

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
    http.get('/api/inv/transaction-types').then(setTypes).catch(() => {});
  }, [ctx, toast]);

  useEffect(() => {
    setSubId(null);
    setSubs([]);
    if (ctx.orgId) ctx.subInventories(ctx.orgId).then(setSubs).catch(() => {});
  }, [ctx.orgId, ctx]);

  useEffect(() => {
    if (ctx.orgId) load(ctx.orgId, page, size);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ctx.orgId, page, size]);

  const reload = () => {
    if (page === 0) load(ctx.orgId, 0, size);
    else setPage(0);
  };

  return (
    <>
      <style>{'.mt-neg { color: var(--ui-danger-text); }'}</style>
      <PageHeader title="Material transactions" subtitle={`${total} transactions`} />
      <OrgBar />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="m-from">From</label>
          <input id="m-from" className="ui-input" type="date" value={from} onChange={e => setFrom(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="m-to">To</label>
          <input id="m-to" className="ui-input" type="date" value={to} onChange={e => setTo(e.target.value)} />
        </div>
        <div className="field min-w-64">
          <label htmlFor="m-item">Item</label>
          <ItemPicker inputId="m-item" value={item} onChange={setItem} orgId={ctx.orgId} />
        </div>
        <div className="field">
          <label htmlFor="m-type">Type</label>
          <UiSelect inputId="m-type" options={types} optionLabel="name" optionValue="id" value={typeId} onChange={setTypeId} showClear filter placeholder="All types" ariaLabel="Transaction type" />
        </div>
        <div className="field">
          <label htmlFor="m-sub">Sub-inventory</label>
          <UiSelect inputId="m-sub" options={subs} optionLabel="code" optionValue="id" value={subId} onChange={setSubId} showClear placeholder="All" ariaLabel="Sub-inventory" />
        </div>
        <div className="field">
          <label htmlFor="m-src">Source</label>
          <UiSelect inputId="m-src" options={SOURCES} value={source} onChange={setSource} showClear placeholder="All" ariaLabel="Source" />
        </div>
        <UiButton label="Search" icon="search" onClick={reload} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Date</th>
              <th>Type</th>
              <th>Item</th>
              <th>Sub-inventory</th>
              <th>Locator</th>
              <th>Lot</th>
              <th className="num">Quantity</th>
              <th>UOM</th>
              <th className="num">Unit cost</th>
              <th className="num">Value</th>
              <th>Reference</th>
              <th>Source</th>
              <th>Journal</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.id}>
                <td>{r.transactionDate}</td>
                <td>{fmtLabel(r.transactionType)}</td>
                <td><b>{r.itemCode}</b></td>
                <td>{r.subInventory}</td>
                <td>{r.locator}</td>
                <td>{r.lot}</td>
                <td className={`num ${r.quantity < 0 ? 'mt-neg' : ''}`.trim()}>{fmtNumber(r.transactionQuantity, '1.0-4')}</td>
                <td>{r.uom}</td>
                <td className="num">{fmtNumber(r.unitCost, '1.2-4')}</td>
                <td className={`num ${r.value < 0 ? 'mt-neg' : ''}`.trim()}>{fmtNumber(r.value, '1.2-2')}</td>
                <td>
                  {r.reference}
                  {r.shipmentNumber && <UiTag value={r.shipmentNumber} severity="info" />}
                </td>
                <td>{fmtLabel(r.sourceType)}</td>
                <td>{r.glJournalId && <Link to={`/gl/journals/${r.glJournalId}`}>#{r.glJournalId}</Link>}</td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={13}>
                  <EmptyState title="No transactions" message="Nothing matches these filters. Widen the date range or clear a filter." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={total} page={page} pageSize={size} pageSizes={[25, 50, 100, 200]} onPageChange={setPage} onPageSizeChange={setSize} />
    </>
  );
}
