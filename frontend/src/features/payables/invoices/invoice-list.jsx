import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import {
  EmptyState,
  PageHeader,
  UiAutocomplete,
  UiButton,
  UiCheckbox,
  UiPaginator,
  UiSelect,
  UiTableWrap,
  UiTag,
  fmtNumber,
  label,
  useToast,
} from '@/components/ui';
import { AP_STATUSES, apSeverity } from './ap-util';

/** Supplier invoices with filters (status, supplier, on hold, payable) and paging. */
export function InvoiceList() {
  const toast = useToast();
  const navigate = useNavigate();
  const auth = useAuth();

  const [q, setQ] = useState('');
  const [status, setStatus] = useState(null);
  const [ouId, setOuId] = useState(null);
  const [onHold, setOnHold] = useState(false);
  const [payable, setPayable] = useState(false);
  const [supplier, setSupplierState] = useState(null);
  const [found, setFound] = useState([]);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [total, setTotal] = useState(0);
  const [rows, setRows] = useState([]);
  const [ous, setOus] = useState([]);
  const [loading, setLoading] = useState(false);
  const [searchTick, setSearchTick] = useState(0);

  useEffect(() => {
    http
      .get('/api/org/operating-units')
      .then(v => setOus(v))
      .catch(() => undefined);
  }, []);

  const load = async () => {
    const params = { page: String(page + 1), pageSize: String(pageSize) };
    if (q.trim()) params.q = q.trim();
    if (status) params.status = status;
    if (ouId) params.ouId = String(ouId);
    if (supplier) params.supplierId = String(supplier.id);
    if (onHold) params.onHold = 'true';
    if (payable) params.payable = 'true';
    setLoading(true);
    try {
      const r = await http.get('/api/ap/invoices', { params });
      setRows(r.rows);
      setTotal(r.total);
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load invoices', detail: errorText(e) });
    }
    setLoading(false);
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, pageSize, status, ouId, supplier, onHold, payable, searchTick]);

  const open = r => navigate('/ap/invoices/' + r.id);
  const reload = () => {
    setPage(0);
    setSearchTick(t => t + 1);
  };

  const setSupplier = v => {
    setSupplierState(v && typeof v === 'object' ? v : null);
    setPage(0);
  };

  const search = async query => {
    try {
      const r = await http.get('/api/po/suppliers', { params: { q: query, take: '15' } });
      setFound(r.rows.map(s => ({ ...s, label: `${s.number} - ${s.name}` })));
    } catch {
      setFound([]);
    }
  };

  return (
    <div className="p-ap-invoices-list">
      <style>{`.p-ap-invoices-list tr.clickable { cursor: pointer; }`}</style>
      <PageHeader title="Supplier invoices" subtitle={`${total} invoices`}>
        {auth.can('AP.INVOICE_ENTER') && <UiButton icon="plus" label="New invoice" onClick={() => navigate('/ap/invoices/new')} />}
        <UiButton label="Holds" icon="ban" severity="secondary" outlined onClick={() => navigate('/ap/holds')} />
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <input
          className="ui-input w-60"
          type="search"
          value={q}
          onChange={e => setQ(e.target.value)}
          onKeyDown={e => e.key === 'Enter' && reload()}
          placeholder="Voucher, invoice number or supplier"
          aria-label="Search invoices"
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
          options={AP_STATUSES}
          value={status}
          onChange={v => {
            setStatus(v);
            setPage(0);
          }}
          showClear
          placeholder="All statuses"
          ariaLabel="Status"
        />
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
        <UiCheckbox
          inputId="ap-hold"
          binary
          checked={onHold}
          onChange={v => {
            setOnHold(v);
            setPage(0);
          }}
          label="On hold"
        />
        <UiCheckbox
          inputId="ap-pay"
          binary
          checked={payable}
          onChange={v => {
            setPayable(v);
            setPage(0);
          }}
          label="Payable"
        />
        <UiButton label="Search" icon="search" severity="secondary" outlined onClick={reload} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Voucher</th>
              <th>Supplier invoice</th>
              <th>Supplier</th>
              <th>OU</th>
              <th>Type</th>
              <th>Date</th>
              <th>Due</th>
              <th className="num">Amount</th>
              <th className="num">Open</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={10}>
                  <EmptyState title="No invoices" message="No invoices match the filters." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr key={r.id} className="clickable" tabIndex={0} onClick={() => open(r)} onKeyDown={e => e.key === 'Enter' && open(r)}>
                  <td>
                    <b>{r.number}</b>
                  </td>
                  <td>{r.supplierInvoiceNumber}</td>
                  <td>{r.supplierName}</td>
                  <td>{r.ouCode}</td>
                  <td>{label(r.type)}</td>
                  <td>{r.invoiceDate}</td>
                  <td>{r.dueDate}</td>
                  <td className="num">
                    {r.currency} {fmtNumber(r.amount, '1.2-2')}
                  </td>
                  <td className="num">{fmtNumber(r.openBalance, '1.2-2')}</td>
                  <td>
                    <UiTag value={r.status} severity={apSeverity(r.status)} />
                    {r.hasOpenHolds && (
                      <>
                        {' '}
                        <UiTag value="On hold" severity="danger" />
                      </>
                    )}
                    {(r.approvalStatus === 'Required' || r.approvalStatus === 'Pending' || r.approvalStatus === 'Rejected') && (
                      <>
                        {' '}
                        <UiTag value={`Approval ${r.approvalStatus}`} severity={apSeverity(r.approvalStatus)} />
                      </>
                    )}
                    {r.payable && (
                      <>
                        {' '}
                        <UiTag value="Payable" severity="info" />
                      </>
                    )}
                    {r.paymentStatus !== 'Unpaid' && (
                      <>
                        {' '}
                        <UiTag value={r.paymentStatus} severity={apSeverity(r.paymentStatus)} />
                      </>
                    )}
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
