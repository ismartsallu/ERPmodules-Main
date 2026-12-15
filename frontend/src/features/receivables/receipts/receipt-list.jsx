import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiAutocomplete, UiButton, UiCheckbox, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, label, useToast } from '@/components/ui';
import { loadOus, receiptSeverity, searchCustomers } from './ar-util';

const STATUSES = ['Confirmed', 'Reversed'];

/** Receipts inquiry: customer, status, dates, unapplied only, number / reference search. */
export function ReceiptList() {
  const toast = useToast();
  const navigate = useNavigate();
  const auth = useAuth();

  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [status, setStatus] = useState(null);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [q, setQ] = useState('');
  const [unappliedOnly, setUnappliedOnly] = useState(false);
  const [customer, setCustomer] = useState(null);
  const [found, setFound] = useState([]);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [total, setTotal] = useState(0);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [fetchReq, setFetchReq] = useState({
    ouId: null,
    customer: null,
    status: null,
    from: '',
    to: '',
    q: '',
    unappliedOnly: false,
    seq: 0,
  });

  useEffect(() => {
    loadOus().then(setOus).catch(() => {});
  }, []);

  useEffect(() => {
    let cancelled = false;
    const params = { page: String(page + 1), pageSize: String(pageSize) };
    if (fetchReq.ouId) params.ouId = String(fetchReq.ouId);
    if (fetchReq.customer?.id) params.customerId = String(fetchReq.customer.id);
    if (fetchReq.status) params.status = fetchReq.status;
    if (fetchReq.from) params.from = fetchReq.from;
    if (fetchReq.to) params.to = fetchReq.to;
    if (fetchReq.q.trim()) params.q = fetchReq.q.trim();
    if (fetchReq.unappliedOnly) params.unappliedOnly = 'true';
    setLoading(true);
    http
      .get('/api/ar/receipts', { params })
      .then(r => {
        if (cancelled) return;
        setRows(r.rows);
        setTotal(r.total);
      })
      .catch(e => {
        if (cancelled) return;
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load receipts', detail: errorText(e) });
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [fetchReq, page, pageSize, toast]);

  const open = r => navigate('/ar/receipts/' + r.id);

  const reload = (overrides = {}) => {
    setPage(0);
    setFetchReq(prev => ({
      ouId: overrides.ouId !== undefined ? overrides.ouId : ouId,
      customer: overrides.customer !== undefined ? overrides.customer : customer,
      status: overrides.status !== undefined ? overrides.status : status,
      from: overrides.from !== undefined ? overrides.from : from,
      to: overrides.to !== undefined ? overrides.to : to,
      q: overrides.q !== undefined ? overrides.q : q,
      unappliedOnly: overrides.unappliedOnly !== undefined ? overrides.unappliedOnly : unappliedOnly,
      seq: prev.seq + 1,
    }));
  };

  const search = async query => {
    try {
      setFound(await searchCustomers(query));
    } catch {
      setFound([]);
    }
  };

  const setCustomerVal = v => {
    const c = v && typeof v === 'object' ? v : null;
    setCustomer(c);
    reload({ customer: c });
  };

  return (
    <div className="p-ar-receipts-list">
      <style>{`.p-ar-receipts-list tr.clickable { cursor: pointer; }`}</style>
      <PageHeader title="Receipts" subtitle={`${total} receipts`}>
        {auth.can('AR.RECEIPT') && (
          <UiButton icon="plus" label="New receipt" onClick={() => navigate('/ar/receipts/new')} />
        )}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="rl-ou">Operating unit</label>
          <UiSelect
            inputId="rl-ou"
            options={ous}
            optionLabel="code"
            optionValue="id"
            value={ouId}
            onChange={v => {
              setOuId(v);
              reload({ ouId: v });
            }}
            showClear
            placeholder="All"
            ariaLabel="Operating unit"
          />
        </div>
        <div className="field">
          <label htmlFor="rl-cu">Customer</label>
          <UiAutocomplete
            inputId="rl-cu"
            value={customer}
            onChange={setCustomerVal}
            suggestions={found}
            optionLabel="label"
            forceSelection
            completeMethod={search}
            placeholder="Customer"
            ariaLabel="Customer"
          />
        </div>
        <div className="field">
          <label htmlFor="rl-st">Status</label>
          <UiSelect
            inputId="rl-st"
            options={STATUSES}
            value={status}
            onChange={v => {
              setStatus(v);
              reload({ status: v });
            }}
            showClear
            placeholder="All"
            ariaLabel="Status"
          />
        </div>
        <div className="field">
          <label htmlFor="rl-from">From</label>
          <input
            id="rl-from"
            className="ui-input"
            type="date"
            value={from}
            onChange={e => {
              const v = e.target.value;
              setFrom(v);
              reload({ from: v });
            }}
          />
        </div>
        <div className="field">
          <label htmlFor="rl-to">To</label>
          <input
            id="rl-to"
            className="ui-input"
            type="date"
            value={to}
            onChange={e => {
              const v = e.target.value;
              setTo(v);
              reload({ to: v });
            }}
          />
        </div>
        <div className="field">
          <label htmlFor="rl-q">Search</label>
          <input
            id="rl-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={e => setQ(e.target.value)}
            onKeyDown={e => {
              if (e.key === 'Enter') reload();
            }}
            placeholder="Number or reference"
          />
        </div>
        <UiCheckbox
          binary
          checked={unappliedOnly}
          onChange={v => {
            setUnappliedOnly(v);
            reload({ unappliedOnly: v });
          }}
          label="Unapplied only"
          ariaLabel="Unapplied only"
        />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Date</th>
              <th>Customer</th>
              <th>Bank account</th>
              <th>Method</th>
              <th>Reference</th>
              <th>Status</th>
              <th className="num">Amount</th>
              <th className="num">Unapplied</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="No receipts" message="No receipts match the filters." />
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
                    <b>{r.number}</b>
                  </td>
                  <td>{r.receiptDate}</td>
                  <td>{r.customerName ?? 'Unidentified'}</td>
                  <td>{r.bankAccountName}</td>
                  <td>{label(r.method)}</td>
                  <td>{r.reference}</td>
                  <td>
                    <UiTag value={r.status} severity={receiptSeverity(r.status)} />
                  </td>
                  <td className="num">
                    {r.currency} {fmtNumber(r.amount, '1.2-2')}
                  </td>
                  <td className="num">
                    {fmtNumber(r.unapplied, '1.2-2')}
                    {r.onAccount > 0 && (
                      <span className="text-muted"> (+{fmtNumber(r.onAccount, '1.2-2')} on account)</span>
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
