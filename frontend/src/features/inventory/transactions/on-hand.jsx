import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { useInvContext } from './inv-context';
import { ItemPicker, OrgBar, SubLoc } from './parts';

const GROUPS = [
  { label: 'None (detail)', value: null },
  { label: 'Item', value: 'item' },
  { label: 'Sub-inventory', value: 'subinventory' },
];

/** On-hand balances by item / sub-inventory / locator / lot with reservations, cost and value. */
export function OnHand() {
  const toast = useToast();
  const navigate = useNavigate();
  const ctx = useInvContext();

  const [item, setItem] = useState(null);
  const [sub, setSub] = useState(null);
  const [loc, setLoc] = useState(null);
  const [lot, setLot] = useState('');
  const [setId, setSetId] = useState(null);
  const [catId, setCatId] = useState(null);
  const [groupBy, setGroupBy] = useState(null);
  const [sets, setSets] = useState([]);
  const [cats, setCats] = useState([]);
  const [rows, setRows] = useState([]);
  const [totals, setTotals] = useState({ quantity: 0, value: 0 });
  const [loading, setLoading] = useState(false);

  const labelSpan = (groupBy !== 'subinventory' ? 1 : 0) + (groupBy !== 'item' ? 1 : 0) + (!groupBy ? 3 : 0) + 1;

  const load = useCallback(
    async (orgId = ctx.orgId) => {
      if (!orgId) return;
      const params = { orgId: String(orgId) };
      if (item) params.itemId = String(item.id);
      if (sub) params.subInventoryId = String(sub);
      if (loc) params.locatorId = String(loc);
      if (lot.trim()) params.lot = lot.trim();
      if (catId) params.categoryId = String(catId);
      if (groupBy) params.groupBy = groupBy;
      setLoading(true);
      try {
        const r = await http.get('/api/inv/on-hand', { params });
        setRows(r.rows ?? []);
        setTotals(r.totals ?? { quantity: 0, value: 0 });
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load on-hand', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [ctx.orgId, item, sub, loc, lot, catId, groupBy, toast],
  );

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
    http.get('/api/inv/category-sets').then(setSets).catch(() => {});
  }, [ctx, toast]);

  useEffect(() => {
    setSub(null);
    setLoc(null);
    if (ctx.orgId) load(ctx.orgId);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ctx.orgId]);

  const setChanged = async id => {
    setSetId(id);
    setCatId(null);
    setCats([]);
    if (id) setCats(await http.get(`/api/inv/category-sets/${id}/categories`).catch(() => []));
  };

  const drill = r => {
    if (!r.itemId) return;
    const qs = new URLSearchParams({ itemId: String(r.itemId), itemCode: r.itemCode ?? '' });
    navigate(`/inv/material-transactions?${qs.toString()}`);
  };

  return (
    <>
      <style>{`
        tr.oh-total td { font-weight: 700; background: var(--ui-hover); position: sticky; bottom: 0; }
        .oh-code { font-weight: 600; font-family: monospace; color: var(--ui-primary); cursor: pointer; background: none; border: 0; padding: 0; }
        .oh-sub { color: var(--ui-text-muted); font-size: .8rem; }
        .oh-neg { color: var(--ui-danger-text); }
      `}</style>
      <PageHeader title="On-hand inquiry" subtitle={`${rows.length} lines`} />
      <OrgBar />
      <section className="toolbar" aria-label="Filters">
        <div className="field min-w-64">
          <label htmlFor="oh-item">Item</label>
          <ItemPicker inputId="oh-item" value={item} onChange={setItem} orgId={ctx.orgId} />
        </div>
        <div className="field min-w-64">
          <span className="label">Sub-inventory / locator</span>
          <SubLoc orgId={ctx.orgId} sub={sub} onSubChange={setSub} loc={loc} onLocChange={setLoc} clearable />
        </div>
        <div className="field">
          <label htmlFor="oh-lot">Lot</label>
          <input id="oh-lot" className="ui-input" value={lot} onChange={e => setLot(e.target.value)} placeholder="Lot number" onKeyDown={e => e.key === 'Enter' && load()} />
        </div>
        <div className="field">
          <label htmlFor="oh-set">Category set</label>
          <UiSelect inputId="oh-set" options={sets} optionLabel="code" optionValue="id" value={setId} onChange={setChanged} showClear ariaLabel="Category set" />
        </div>
        <div className="field">
          <label htmlFor="oh-cat">Category</label>
          <UiSelect inputId="oh-cat" options={cats} optionLabel="code" optionValue="id" value={catId} onChange={setCatId} showClear disabled={!setId} ariaLabel="Category" />
        </div>
        <div className="field">
          <label htmlFor="oh-grp">Group by</label>
          <UiSelect inputId="oh-grp" options={GROUPS} optionLabel="label" optionValue="value" value={groupBy} onChange={setGroupBy} ariaLabel="Group by" />
        </div>
        <UiButton label="Search" icon="search" onClick={() => load()} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              {groupBy !== 'subinventory' && <th>Item</th>}
              {groupBy !== 'item' && <th>Sub-inventory</th>}
              {!groupBy && (
                <>
                  <th>Locator</th>
                  <th>Lot</th>
                  <th>Expiry</th>
                </>
              )}
              <th>UOM</th>
              <th className="num">Quantity</th>
              <th className="num">Reserved</th>
              <th className="num">Available</th>
              <th className="num">Unit cost</th>
              <th className="num">Value</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((r, idx) => (
              <tr key={idx}>
                {groupBy !== 'subinventory' && (
                  <td>
                    <button type="button" className="oh-code" onClick={() => drill(r)} aria-label={`Material transactions for ${r.itemCode}`}>
                      {r.itemCode}
                    </button>
                    <div className="oh-sub">{r.description}</div>
                  </td>
                )}
                {groupBy !== 'item' && <td>{r.subInventory}</td>}
                {!groupBy && (
                  <>
                    <td>{r.locator}</td>
                    <td>{r.lot}</td>
                    <td>
                      {r.expiryDate} {r.lotStatus && r.lotStatus !== 'Active' && <UiTag value={r.lotStatus} severity="warn" />}
                    </td>
                  </>
                )}
                <td>{r.uom}</td>
                <td className="num">{fmtNumber(r.quantity, '1.0-4')}</td>
                <td className="num">{fmtNumber(r.reserved, '1.0-4')}</td>
                <td className={`num ${r.available < 0 ? 'oh-neg' : ''}`.trim()}>
                  <b>{fmtNumber(r.available, '1.0-4')}</b>
                </td>
                <td className="num">{r.unitCost === null ? '' : fmtNumber(r.unitCost, '1.2-4')}</td>
                <td className="num">{fmtNumber(r.value, '1.2-2')}</td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={12}>
                  <EmptyState title="No stock found" message="Nothing is on hand for these filters." />
                </td>
              </tr>
            )}
            {rows.length > 0 && (
              <tr className="oh-total">
                <td colSpan={labelSpan}>Totals</td>
                <td className="num">{fmtNumber(totals.quantity, '1.0-4')}</td>
                <td></td>
                <td></td>
                <td></td>
                <td className="num">{fmtNumber(totals.value, '1.2-2')}</td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
    </>
  );
}
