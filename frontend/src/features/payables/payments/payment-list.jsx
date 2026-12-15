import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiAutocomplete, UiButton, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, label, useToast } from '@/components/ui';
import { loadOus, paymentSeverity, searchSuppliers } from './pay-util';

const STATUSES = ['Created', 'Cleared', 'Voided'];

/** Payment inquiry with filters and paging. */
export function PaymentList() {
  const toast = useToast();
  const navigate = useNavigate();
  const auth = useAuth();

  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [status, setStatus] = useState(null);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [supplier, setSupplierState] = useState(null);
  const [found, setFound] = useState([]);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [total, setTotal] = useState(0);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    loadOus()
      .then(v => setOus(v))
      .catch(() => undefined);
  }, []);

  const load = async () => {
    const params = { page: String(page + 1), pageSize: String(pageSize) };
    if (ouId) params.ouId = String(ouId);
    if (supplier?.id) params.supplierId = String(supplier.id);
    if (status) params.status = status;
    if (from) params.from = from;
    if (to) params.to = to;
    setLoading(true);
    try {
      const r = await http.get('/api/ap/payments', { params });
      setRows(r.rows);
      setTotal(r.total);
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load payments', detail: errorText(e) });
    }
    setLoading(false);
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, pageSize, ouId, supplier, status, from, to]);

  const open = r => navigate('/ap/payments/' + r.id);
  const search = async q => {
    try {
      setFound(await searchSuppliers(q));
    } catch {
      setFound([]);
    }
  };
  const setSupplier = v => {
    setSupplierState(v && typeof v === 'object' ? v : null);
    setPage(0);
  };

  return (
    <div className="p-ap-payments-list">
      <style>{`.p-ap-payments-list tr.clickable { cursor: pointer; }`}</style>
      <PageHeader title="Payments" subtitle={`${total} payments`}>
        {auth.can('AP.PAY') && <UiButton icon="plus" label="New payment" onClick={() => navigate('/ap/payments/new')} />}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <UiSelect
          options={ous}
          optionLabel="code"
          optionValue="id"
          value={ouId}
          onChange={v => {
            setOuId(v);
            setPage(0);
          }}
          showClear
          placeholder="All operating units"
          ariaLabel="Operating unit"
        />
        <UiAutocomplete
          value={supplier}
          onChange={setSupplier}
          suggestions={found}
          optionLabel="label"
          forceSelection
          completeMethod={search}
          placeholder="Supplier"
          ariaLabel="Supplier"
        />
        <UiSelect
          options={STATUSES}
          value={status}
          onChange={v => {
            setStatus(v);
            setPage(0);
          }}
          showClear
          placeholder="All statuses"
          ariaLabel="Status"
        />
        <input
          className="ui-input"
          type="date"
          value={from}
          onChange={e => {
            setFrom(e.target.value);
            setPage(0);
          }}
          aria-label="From date"
        />
        <input
          className="ui-input"
          type="date"
          value={to}
          onChange={e => {
            setTo(e.target.value);
            setPage(0);
          }}
          aria-label="To date"
        />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Date</th>
              <th>Supplier</th>
              <th>Bank account</th>
              <th>Method</th>
              <th>Status</th>
              <th className="num">Amount</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No payments" message="No payments match the filters." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr key={r.id} className="clickable" tabIndex={0} onClick={() => open(r)} onKeyDown={e => e.key === 'Enter' && open(r)}>
                  <td>
                    <b>{r.number}</b>
                    {r.chequeNumber && <span> chq {r.chequeNumber}</span>}
                  </td>
                  <td>{r.paymentDate}</td>
                  <td>{r.supplierName}</td>
                  <td>{r.bankAccountName}</td>
                  <td>{label(r.method)}</td>
                  <td>
                    <UiTag value={r.status} severity={paymentSeverity(r.status)} />
                  </td>
                  <td className="num">
                    {r.currency} {fmtNumber(r.amount, '1.2-2')}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={total} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />
    </div>
  );
}
