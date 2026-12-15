import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiPaginator, UiSelect, UiTableWrap, useToast } from '@/components/ui';

/** Receipts (GRN) list with supplier and date filters. */
export function Receipts() {
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();

  const [size, setSize] = useState(25);
  const [rows, setRows] = useState([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(false);
  const [suppliers, setSuppliers] = useState([]);
  const [supplierId, setSupplierId] = useState(null);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');

  const load = async (p = page, ps = size) => {
    const params = { page: String(p + 1), pageSize: String(ps) };
    if (supplierId) params.supplierId = String(supplierId);
    if (from) params.from = from;
    if (to) params.to = to;
    setLoading(true);
    try {
      const r = await http.get('/api/po/receipts', { params });
      setRows(r.rows ?? []);
      setTotal(r.total ?? 0);
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load receipts', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    http.get('/api/po/suppliers', { params: { take: 200 } }).then(r => setSuppliers(r.rows ?? [])).catch(() => {});
  }, []);

  useEffect(() => {
    load(page, size);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, size]);

  const search = () => {
    if (page === 0) load(0, size);
    else setPage(0);
  };

  return (
    <>
      <style>{'tr.clickable { cursor: pointer }'}</style>
      <PageHeader title="Receipts" subtitle="Goods received notes">
        {auth.can('PO.RECEIVE') && <UiButton label="New receipt" icon="plus" onClick={() => navigate('/po/receive')} />}
      </PageHeader>
      <div className="toolbar">
        <div className="field">
          <label htmlFor="f-sup">Supplier</label>
          <UiSelect
            inputId="f-sup"
            options={suppliers}
            optionLabel="name"
            optionValue="id"
            filter
            showClear
            value={supplierId}
            onChange={setSupplierId}
            placeholder="All suppliers"
            ariaLabel="Supplier"
          />
        </div>
        <div className="field">
          <label htmlFor="f-from">From</label>
          <input id="f-from" className="ui-input" type="date" value={from} onChange={e => setFrom(e.target.value)} aria-label="From date" />
        </div>
        <div className="field">
          <label htmlFor="f-to">To</label>
          <input id="f-to" className="ui-input" type="date" value={to} onChange={e => setTo(e.target.value)} aria-label="To date" />
        </div>
        <UiButton label="Search" icon="search" onClick={search} />
      </div>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>GRN</th>
              <th>Date</th>
              <th>Supplier</th>
              <th>Packing slip</th>
              <th className="num">Lines</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.id} className="clickable" tabIndex={0} onClick={() => navigate('/po/receipts/' + r.id)} onKeyDown={e => e.key === 'Enter' && navigate('/po/receipts/' + r.id)}>
                <td><b>{r.number}</b></td>
                <td>{r.receiptDate}</td>
                <td>{r.supplierName}</td>
                <td>{r.packingSlip ?? ''}</td>
                <td className="num">{r.lines}</td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={5}>
                  <EmptyState title="No receipts" message="No goods received notes match the filters." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={total} page={page} pageSize={size} onPageChange={setPage} onPageSizeChange={s => { setSize(s); setPage(0); }} />
    </>
  );
}
