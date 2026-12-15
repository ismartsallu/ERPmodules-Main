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
  UiPaginator,
  UiSelect,
  UiTableWrap,
  UiTag,
  fmtNumber,
  humanize,
  useToast,
} from '@/components/ui';
import { orderSeverity } from './om-util';

const STATUSES = ['Quote', 'Draft', 'Booked', 'Closed', 'Cancelled'];
const CATEGORIES = ['Order', 'Return'];
const HOLD_OPTIONS = [
  { label: 'On hold', value: true },
  { label: 'Not on hold', value: false },
];

/** Quotes and sales orders with filters; status and hold chips per row. */
export function OrderList() {
  const navigate = useNavigate();
  const auth = useAuth();
  const toast = useToast();

  const [q, setQ] = useState('');
  const [status, setStatus] = useState(null);
  const [category, setCategory] = useState(null);
  const [onHold, setOnHold] = useState(null);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [customer, setCustomer] = useState(null);
  const [found, setFound] = useState([]);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [total, setTotal] = useState(0);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [trigger, setTrigger] = useState(0);

  const open = r => navigate(`/om/orders/${r.id}`);
  const reload = () => {
    setPage(0);
    setTrigger(t => t + 1);
  };

  const search = async query => {
    try {
      const list = await http.get('/api/om/lookups/customers', { params: { q: query } });
      setFound(list.map(c => ({ ...c, label: `${c.number} - ${c.name}` })));
    } catch {
      setFound([]);
    }
  };

  useEffect(() => {
    let active = true;
    const params = { page: String(page + 1), pageSize: String(pageSize) };
    if (q.trim()) params.q = q.trim();
    if (status) params.status = status;
    if (category) params.category = category;
    if (onHold !== null && onHold !== undefined) params.onHold = String(onHold);
    if (from) params.from = from;
    if (to) params.to = to;
    if (customer && typeof customer === 'object') params.customerId = String(customer.id);

    setLoading(true);
    http
      .get('/api/om/orders', { params })
      .then(r => {
        if (!active) return;
        setRows(r.rows);
        setTotal(r.total);
      })
      .catch(e => {
        if (!active) return;
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load orders', detail: errorText(e) });
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, pageSize, trigger]);

  return (
    <div className="p-om-order-list">
      <style>{`.p-om-order-list tr.clickable { cursor: pointer; }`}</style>
      <PageHeader title="Sales Orders" subtitle={`${total} quotes and orders`}>
        {auth.can('OM.ORDER_ENTER') && (
          <>
            <UiButton
              label="New quote"
              icon="plus"
              severity="secondary"
              outlined
              onClick={() => navigate('/om/orders/new?quote=1')}
            />
            <UiButton label="New order" icon="plus" onClick={() => navigate('/om/orders/new')} />
          </>
        )}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="so-q">Search</label>
          <input
            id="so-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={e => setQ(e.target.value)}
            onKeyDown={e => {
              if (e.key === 'Enter') reload();
            }}
            placeholder="Number or customer PO"
            aria-label="Search orders"
          />
        </div>
        <div className="field">
          <label htmlFor="so-cust">Customer</label>
          <UiAutocomplete
            inputId="so-cust"
            value={customer}
            onChange={setCustomer}
            suggestions={found}
            optionLabel="label"
            forceSelection
            completeMethod={search}
            onSelect={reload}
            placeholder="Any customer"
            ariaLabel="Customer"
          />
        </div>
        <div className="field">
          <label htmlFor="so-st">Status</label>
          <UiSelect
            inputId="so-st"
            options={STATUSES}
            value={status}
            onChange={v => {
              setStatus(v);
              reload();
            }}
            showClear
            placeholder="All statuses"
            ariaLabel="Status"
          />
        </div>
        <div className="field">
          <label htmlFor="so-cat">Category</label>
          <UiSelect
            inputId="so-cat"
            options={CATEGORIES}
            value={category}
            onChange={v => {
              setCategory(v);
              reload();
            }}
            showClear
            placeholder="All"
            ariaLabel="Category"
          />
        </div>
        <div className="field">
          <label htmlFor="so-hold">Holds</label>
          <UiSelect
            inputId="so-hold"
            options={HOLD_OPTIONS}
            optionLabel="label"
            optionValue="value"
            value={onHold}
            onChange={v => {
              setOnHold(v);
              reload();
            }}
            showClear
            placeholder="All"
            ariaLabel="On hold"
          />
        </div>
        <div className="field">
          <label htmlFor="so-from">From</label>
          <input
            id="so-from"
            className="ui-input"
            type="date"
            value={from}
            onChange={e => {
              setFrom(e.target.value);
              reload();
            }}
          />
        </div>
        <div className="field">
          <label htmlFor="so-to">To</label>
          <input
            id="so-to"
            className="ui-input"
            type="date"
            value={to}
            onChange={e => {
              setTo(e.target.value);
              reload();
            }}
          />
        </div>
        <UiButton label="Search" icon="search" severity="secondary" outlined onClick={reload} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Type</th>
              <th>Customer</th>
              <th>Date</th>
              <th>Customer PO</th>
              <th className="num">Total</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No orders" message="No quotes or orders match the filters." />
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
                  <td>{humanize(r.orderType)}</td>
                  <td>{r.customer}</td>
                  <td>{r.orderDate}</td>
                  <td>{r.customerPo}</td>
                  <td className="num">
                    {fmtNumber(r.total, '1.2-2')} {r.currency}
                  </td>
                  <td>
                    <UiTag value={r.status} severity={orderSeverity(r.status)} />
                    {r.onHold && (
                      <>
                        {' '}
                        <UiTag value="On hold" severity="danger" />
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
