import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import {
  EmptyState,
  PageHeader,
  UiButton,
  UiIcon,
  UiPaginator,
  UiSelect,
  UiTableWrap,
  UiTag,
  label as fmtLabel,
  useToast,
} from '@/components/ui';
import { SUPPLIER_STATUSES, SUPPLIER_TYPES, statusLabel, statusSeverity } from './supplier-model';

const STATUS_OPTS = SUPPLIER_STATUSES.map(v => ({ label: statusLabel(v), value: v }));
const TYPE_OPTS = SUPPLIER_TYPES.map(v => ({ label: v, value: v }));

/** Supplier workbench list: search, status and type filters, server paging. */
export function SupplierList() {
  const navigate = useNavigate();
  const toast = useToast();
  const canManage = useAuth().can('PO.SUPPLIER_MANAGE');

  const [rows, setRows] = useState([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(50);
  const [loading, setLoading] = useState(false);
  const [q, setQ] = useState('');
  const [status, setStatus] = useState(null);
  const [type, setType] = useState(null);
  const timerRef = useRef(null);

  const load = useCallback(
    async (p = page, s = size, query = q, st = status, tp = type) => {
      setLoading(true);
      const params = { skip: String(p * s), take: String(s) };
      if (query.trim()) params.q = query.trim();
      if (st) params.status = st;
      if (tp) params.type = tp;
      try {
        const r = await http.get('/api/po/suppliers', { params });
        setRows(r.rows ?? []);
        setTotal(r.total ?? 0);
      } catch (e) {
        toast.add({ severity: 'error', summary: 'Could not load suppliers', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [page, size, q, status, type, toast],
  );

  useEffect(() => {
    load(page, size, q, status, type);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, size, status, type]);

  useEffect(() => () => clearTimeout(timerRef.current), []);

  const onSearchChange = val => {
    setQ(val);
    clearTimeout(timerRef.current);
    timerRef.current = setTimeout(() => {
      if (page === 0) load(0, size, val, status, type);
      else setPage(0);
    }, 300);
  };

  const open = r => navigate(`/po/suppliers/${r.id}`);

  return (
    <>
      <style>{`
        .sl-toolbar .grow { flex: 1 1 18rem; }
        .sl-code { font-weight: 600; color: var(--ui-primary); font-family: monospace; }
        .sl-sub { color: var(--ui-text-muted); font-size: .8rem; }
        .sl-tags { display: flex; gap: .35rem; flex-wrap: wrap; }
        tr.clickable { cursor: pointer; }
      `}</style>
      <PageHeader title="Suppliers" subtitle={`${total} suppliers`}>
        {canManage && <UiButton icon="plus" label="New supplier" onClick={() => navigate('/po/suppliers/new')} />}
      </PageHeader>
      <div className="toolbar sl-toolbar">
        <div className="field grow">
          <label htmlFor="sl-q">Search</label>
          <span className="search-field">
            <UiIcon name="search" />
            <input
              id="sl-q"
              className="ui-input w-full"
              type="search"
              value={q}
              onChange={e => onSearchChange(e.target.value)}
              placeholder="Search name, number, VAT or CR"
              aria-label="Search suppliers"
            />
          </span>
        </div>
        <div className="field">
          <label>Status</label>
          <UiSelect
            optionLabel="label"
            optionValue="value"
            options={STATUS_OPTS}
            value={status}
            onChange={v => {
              setStatus(v);
              if (page !== 0) setPage(0);
            }}
            placeholder="Status"
            showClear
            ariaLabel="Filter by status"
          />
        </div>
        <div className="field">
          <label>Type</label>
          <UiSelect
            optionLabel="label"
            optionValue="value"
            options={TYPE_OPTS}
            value={type}
            onChange={v => {
              setType(v);
              if (page !== 0) setPage(0);
            }}
            placeholder="Type"
            showClear
            ariaLabel="Filter by type"
          />
        </div>
      </div>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Supplier</th>
              <th>Type</th>
              <th>VAT / CR</th>
              <th>Currency</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr
                key={r.id}
                className="clickable"
                tabIndex={0}
                onClick={() => open(r)}
                onKeyDown={e => e.key === 'Enter' && open(r)}
              >
                <td>
                  <div className="sl-code">{r.number}</div>
                  <div>{r.name}</div>
                  {r.nameAr && (
                    <div className="sl-sub" dir="rtl" lang="ar">
                      {r.nameAr}
                    </div>
                  )}
                </td>
                <td>{fmtLabel(r.type)}</td>
                <td>
                  {r.vatNumber ?? ''} {r.crNumber && <span className="sl-sub">CR {r.crNumber}</span>}
                </td>
                <td>{r.currency}</td>
                <td className="sl-tags">
                  <UiTag severity={statusSeverity(r.status)} value={statusLabel(r.status)} />
                  {r.onHold && <UiTag severity="warn" value="On hold" />}
                </td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={5}>
                  <EmptyState title="No suppliers match" message="Adjust the search or filters, or create a new supplier." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={total} page={page} pageSize={size} pageSizes={[25, 50, 100]} onPageChange={setPage} onPageSizeChange={setSize} />
    </>
  );
}
