import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';
import { PO_STATUSES, poSeverity } from './po-util';

/** Purchase orders with filters, status tags and paging. */
export function PoList() {
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();

  const [q, setQ] = useState('');
  const [status, setStatus] = useState(null);
  const [ouId, setOuId] = useState(null);
  const [mine, setMine] = useState(false);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [total, setTotal] = useState(0);
  const [rows, setRows] = useState([]);
  const [ous, setOus] = useState([]);
  const [loading, setLoading] = useState(false);

  const load = async (p = page, ps = pageSize, st = status, ou = ouId, m = mine, query = q) => {
    const params = { page: String(p + 1), pageSize: String(ps) };
    if (query.trim()) params.q = query.trim();
    if (st) params.status = st;
    if (ou) params.ouId = String(ou);
    if (m) params.buyer = 'me';
    setLoading(true);
    try {
      const r = await http.get('/api/po/purchase-orders', { params });
      setRows(r.rows ?? []);
      setTotal(r.total ?? 0);
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load purchase orders', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    http.get('/api/org/operating-units').then(setOus).catch(() => {});
  }, []);

  useEffect(() => {
    load(page, pageSize, status, ouId, mine, q);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, pageSize, status, ouId, mine]);

  const reload = () => {
    if (page === 0) load(0, pageSize, status, ouId, mine, q);
    else setPage(0);
  };

  return (
    <>
      <style>{'tr.clickable { cursor: pointer }'}</style>
      <PageHeader title="Purchase orders" subtitle={`${total} orders`}>
        {auth.can('PO.PO_ENTER') && (
          <>
            <UiButton icon="plus" label="New order" onClick={() => navigate('/po/orders/new')} />
            <UiButton icon="list" label="Autocreate" severity="secondary" outlined onClick={() => navigate('/po/autocreate')} />
          </>
        )}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="po-q">Search</label>
          <input
            id="po-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={e => setQ(e.target.value)}
            onKeyDown={e => e.key === 'Enter' && reload()}
            placeholder="Number, supplier or description"
            aria-label="Search purchase orders"
          />
        </div>
        <div className="field">
          <label>Status</label>
          <UiSelect
            options={PO_STATUSES}
            value={status}
            onChange={v => {
              setStatus(v);
              if (page !== 0) setPage(0);
            }}
            showClear
            placeholder="All statuses"
            ariaLabel="Status"
          />
        </div>
        <div className="field">
          <label>Operating unit</label>
          <UiSelect
            options={ous}
            optionLabel="code"
            optionValue="id"
            value={ouId}
            onChange={v => {
              setOuId(v);
              if (page !== 0) setPage(0);
            }}
            showClear
            placeholder="All operating units"
            ariaLabel="Operating unit"
          />
        </div>
        <div className="field check">
          <UiCheckbox
            inputId="po-mine"
            binary
            checked={mine}
            onChange={v => {
              setMine(v);
              if (page !== 0) setPage(0);
            }}
            label="My orders"
          />
        </div>
        <UiButton label="Search" icon="search" severity="secondary" outlined onClick={reload} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Supplier</th>
              <th>OU</th>
              <th>Type</th>
              <th>Status</th>
              <th className="num">Total</th>
              <th className="num">Total (SAR)</th>
              <th>Buyer</th>
              <th>Created</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.id} className="clickable" tabIndex={0} onClick={() => navigate('/po/orders/' + r.id)} onKeyDown={e => e.key === 'Enter' && navigate('/po/orders/' + r.id)}>
                <td>
                  <b>{r.number}</b>
                  {r.revision > 0 && <span> rev {r.revision}</span>}
                  {r.isEmergency && <UiTag value="Emergency" severity="danger" />}
                </td>
                <td>{r.supplierName}</td>
                <td>{r.ouCode}</td>
                <td>{fmtLabel(r.type)}</td>
                <td><UiTag value={r.status} severity={poSeverity(r.status)} /></td>
                <td className="num">
                  {r.currency} {fmtNumber(r.total, '1.2-2')}
                </td>
                <td className="num">{fmtNumber(r.functionalTotal, '1.2-2')}</td>
                <td>{r.buyerName}</td>
                <td>{(r.createdAt ?? '').slice(0, 10)}</td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="No purchase orders" message="No orders match the filters." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={total} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />
    </>
  );
}
