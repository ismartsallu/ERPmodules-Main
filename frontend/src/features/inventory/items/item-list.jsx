import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiIcon, UiPaginator, UiSelect, UiTableWrap, UiTag, label as fmtLabel, useToast } from '@/components/ui';

const TYPES = ['Inventory', 'NonInventory', 'FixedAsset', 'Service'].map(v => ({ label: v, value: v }));

export const statusSeverity = code =>
  code === 'ACTIVE' ? 'success' : code === 'OBSOLETE' || code === 'INACTIVE' ? 'danger' : 'secondary';

/** Item workbench: searchable, filterable, server-paged list of the item master. */
export function ItemList() {
  const navigate = useNavigate();
  const toast = useToast();
  const canManage = useAuth().can('INV.ITEM_MANAGE');

  const [statuses, setStatuses] = useState([]);
  const [orgs, setOrgs] = useState([]);
  const [rows, setRows] = useState([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(50);
  const [loading, setLoading] = useState(false);
  const [q, setQ] = useState('');
  const [type, setType] = useState(null);
  const [status, setStatus] = useState(null);
  const [orgId, setOrgId] = useState(null);
  const timerRef = useRef(null);

  const load = useCallback(
    async (p = page, s = size, query = q, tp = type, st = status, oid = orgId) => {
      setLoading(true);
      const params = { page: String(p + 1), pageSize: String(s) };
      if (query.trim()) params.q = query.trim();
      if (tp) params.type = tp;
      if (st) params.status = st;
      if (oid) params.orgId = String(oid);
      try {
        const r = await http.get('/api/inv/items', { params });
        setRows(r.rows ?? []);
        setTotal(r.total ?? 0);
      } catch (e) {
        toast.add({ severity: 'error', summary: 'Could not load items', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [page, size, q, type, status, orgId, toast],
  );

  useEffect(() => {
    http.get('/api/inv/item-statuses').then(s => setStatuses(s.map(x => ({ label: x.code, value: x.code })))).catch(() => {});
    http.get('/api/inv/orgs').then(o => setOrgs(o.map(x => ({ label: `${x.code} - ${x.name}`, value: x.id })))).catch(() => {});
  }, []);

  useEffect(() => {
    load(page, size, q, type, status, orgId);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, size, type, status, orgId]);

  useEffect(() => () => clearTimeout(timerRef.current), []);

  const onSearchChange = val => {
    setQ(val);
    clearTimeout(timerRef.current);
    timerRef.current = setTimeout(() => {
      if (page === 0) load(0, size, val, type, status, orgId);
      else setPage(0);
    }, 300);
  };

  return (
    <>
      <style>{`
        .il-toolbar .grow { flex: 1 1 18rem; }
        .il-toolbar .ui-select { width: 12rem; min-width: 0; }
        .il-code { font-weight: 600; color: var(--ui-primary); font-family: monospace; }
        .il-sub { color: var(--ui-text-muted); font-size: .8rem; }
        tr.clickable { cursor: pointer; }
      `}</style>
      <PageHeader title="Items" subtitle={`${total} items`}>
        {canManage && <UiButton icon="plus" label="New item" onClick={() => navigate('/inv/items/new')} />}
      </PageHeader>
      <div className="toolbar il-toolbar">
        <span className="search-field grow">
          <UiIcon name="search" />
          <input
            className="ui-input w-full"
            type="search"
            value={q}
            onChange={e => onSearchChange(e.target.value)}
            placeholder="Search code, description or barcode"
            aria-label="Search items"
          />
        </span>
        <UiSelect
          optionLabel="label"
          optionValue="value"
          options={TYPES}
          value={type}
          onChange={v => {
            setType(v);
            if (page !== 0) setPage(0);
          }}
          placeholder="Type"
          showClear
          ariaLabel="Filter by type"
        />
        <UiSelect
          optionLabel="label"
          optionValue="value"
          options={statuses}
          value={status}
          onChange={v => {
            setStatus(v);
            if (page !== 0) setPage(0);
          }}
          placeholder="Status"
          showClear
          ariaLabel="Filter by status"
        />
        <UiSelect
          optionLabel="label"
          optionValue="value"
          options={orgs}
          value={orgId}
          onChange={v => {
            setOrgId(v);
            if (page !== 0) setPage(0);
          }}
          placeholder="Organisation"
          showClear
          ariaLabel="Filter by organisation"
        />
      </div>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Item</th>
              <th>Type</th>
              <th>UOM</th>
              <th>Barcode</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.id} className="clickable" tabIndex={0} onClick={() => navigate(`/inv/items/${r.id}`)} onKeyDown={e => e.key === 'Enter' && navigate(`/inv/items/${r.id}`)}>
                <td>
                  <div className="il-code">{r.code}</div>
                  <div className="il-sub">
                    {r.description}
                    {r.isTemplate && (
                      <>
                        {' '}
                        · <em>template</em>
                      </>
                    )}
                    {r.variantAttributes && ` · ${r.variantAttributes}`}
                  </div>
                </td>
                <td>{fmtLabel(r.itemType)}</td>
                <td>{r.uom}</td>
                <td>{r.barcode}</td>
                <td><UiTag severity={statusSeverity(r.statusCode)} value={r.statusCode} /></td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={5}>
                  <EmptyState title="No items match" message="Adjust the search or filters." />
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
