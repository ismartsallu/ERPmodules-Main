import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, label, useToast } from '@/components/ui';

const TYPES = ['Organization', 'Individual'];
const ACTIVES = [
  { label: 'Active', value: true },
  { label: 'Inactive', value: false },
];

/** Customers with search (number, name, VAT) and filters (class, type, active). */
export function CustomerList() {
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();

  const [q, setQ] = useState('');
  const [customerClass, setCustomerClass] = useState(null);
  const [type, setType] = useState(null);
  const [active, setActive] = useState(true);
  const [classes, setClasses] = useState([]);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [total, setTotal] = useState(0);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [fetchReq, setFetchReq] = useState({ q: '', customerClass: null, type: null, active: true, seq: 0 });

  useEffect(() => {
    http
      .get('/api/common/lookups/CUSTOMER_CLASS')
      .then(v => setClasses(v.map(x => ({ label: x.meaning, value: x.code }))))
      .catch(() => {});
  }, []);

  useEffect(() => {
    let cancelled = false;
    const params = { page: String(page + 1), pageSize: String(pageSize) };
    if (fetchReq.q.trim()) params.q = fetchReq.q.trim();
    if (fetchReq.customerClass) params.customerClass = fetchReq.customerClass;
    if (fetchReq.type) params.type = fetchReq.type;
    if (fetchReq.active !== null) params.active = String(fetchReq.active);
    setLoading(true);
    http
      .get('/api/ar/customers', { params })
      .then(r => {
        if (cancelled) return;
        setRows(r.rows);
        setTotal(r.total);
      })
      .catch(e => {
        if (cancelled) return;
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load customers', detail: errorText(e) });
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [fetchReq, page, pageSize, toast]);

  const open = r => navigate('/ar/customers/' + r.id);

  const reload = (overrides = {}) => {
    setPage(0);
    setFetchReq(prev => ({
      q: overrides.q !== undefined ? overrides.q : q,
      customerClass: overrides.customerClass !== undefined ? overrides.customerClass : customerClass,
      type: overrides.type !== undefined ? overrides.type : type,
      active: overrides.active !== undefined ? overrides.active : active,
      seq: prev.seq + 1,
    }));
  };

  return (
    <div className="p-ar-customers-list">
      <style>{`.p-ar-customers-list tr.clickable { cursor: pointer; }`}</style>
      <PageHeader title="Customers" subtitle={`${total} customers`}>
        {auth.can('AR.CUSTOMER') && (
          <UiButton icon="plus" label="New customer" onClick={() => navigate('/ar/customers/new')} />
        )}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="cu-q">Search</label>
          <input
            id="cu-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={e => setQ(e.target.value)}
            onKeyDown={e => {
              if (e.key === 'Enter') reload();
            }}
            placeholder="Number, name or VAT number"
            aria-label="Search customers"
          />
        </div>
        <div className="field">
          <label htmlFor="cu-class">Class</label>
          <UiSelect
            inputId="cu-class"
            options={classes}
            optionLabel="label"
            optionValue="value"
            value={customerClass}
            onChange={v => {
              setCustomerClass(v);
              reload({ customerClass: v });
            }}
            showClear
            placeholder="All classes"
            ariaLabel="Customer class"
          />
        </div>
        <div className="field">
          <label htmlFor="cu-type">Type</label>
          <UiSelect
            inputId="cu-type"
            options={TYPES}
            value={type}
            onChange={v => {
              setType(v);
              reload({ type: v });
            }}
            showClear
            placeholder="All types"
            ariaLabel="Customer type"
          />
        </div>
        <div className="field">
          <label htmlFor="cu-active">Status</label>
          <UiSelect
            inputId="cu-active"
            options={ACTIVES}
            optionLabel="label"
            optionValue="value"
            value={active}
            onChange={v => {
              setActive(v);
              reload({ active: v });
            }}
            showClear
            placeholder="All"
            ariaLabel="Active status"
          />
        </div>
        <UiButton label="Search" icon="search" severity="secondary" outlined onClick={() => reload()} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Name</th>
              <th>Type</th>
              <th>Class</th>
              <th>VAT number</th>
              <th>Currency</th>
              <th className="num">Credit limit</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="No customers" message="No customers match the filters." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr
                  key={r.id}
                  className="clickable"
                  tabIndex={0}
                  onClick={() => open(r)}
                  onKeyDown={e => {
                    if (e.key === 'Enter') open(r);
                  }}
                >
                  <td>
                    <b className="whitespace-nowrap">{r.number}</b>
                  </td>
                  <td>{r.name}</td>
                  <td>{label(r.type)}</td>
                  <td>{r.customerClass}</td>
                  <td className="whitespace-nowrap">{r.vatNumber}</td>
                  <td>{r.currency}</td>
                  <td className="num">{r.creditLimit == null ? '' : fmtNumber(r.creditLimit, '1.2-2')}</td>
                  <td>
                    <UiTag value={r.isActive ? 'Active' : 'Inactive'} severity={r.isActive ? 'success' : 'secondary'} />
                    {r.creditHold && (
                      <>
                        {' '}
                        <UiTag value="Credit hold" severity="danger" />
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
