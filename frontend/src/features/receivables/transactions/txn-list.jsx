import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiAutocomplete, UiButton, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { AR_CLASSES, AR_DUE_STATUSES, AR_STATUSES, arSeverity, classLabel } from './ar-util';

/** Invoices, credit memos and debit memos with filters and paging. */
export function TxnList() {
  const toast = useToast();
  const navigate = useNavigate();
  const auth = useAuth();

  const [q, setQ] = useState('');
  const [cls, setCls] = useState(null);
  const [status, setStatus] = useState(null);
  const [dueStatus, setDueStatus] = useState(null);
  const [ouId, setOuId] = useState(null);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [customer, setCustomer] = useState(null);
  const [found, setFound] = useState([]);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [total, setTotal] = useState(0);
  const [rows, setRows] = useState([]);
  const [ous, setOus] = useState([]);
  const [loading, setLoading] = useState(false);
  const [fetchReq, setFetchReq] = useState({
    q: '',
    cls: null,
    status: null,
    dueStatus: null,
    ouId: null,
    customer: null,
    from: '',
    to: '',
    seq: 0,
  });

  useEffect(() => {
    http.get('/api/org/operating-units').then(v => setOus(v)).catch(() => {});
  }, []);

  useEffect(() => {
    let cancelled = false;
    const params = { page: String(page + 1), pageSize: String(pageSize) };
    if (fetchReq.q.trim()) params.q = fetchReq.q.trim();
    if (fetchReq.cls) params.class = fetchReq.cls;
    if (fetchReq.status) params.status = fetchReq.status;
    if (fetchReq.dueStatus) params.dueStatus = fetchReq.dueStatus;
    if (fetchReq.ouId) params.ouId = String(fetchReq.ouId);
    if (fetchReq.customer) params.customerId = String(fetchReq.customer.id);
    if (fetchReq.from) params.from = fetchReq.from;
    if (fetchReq.to) params.to = fetchReq.to;
    setLoading(true);
    http
      .get('/api/ar/transactions', { params })
      .then(r => {
        if (cancelled) return;
        setRows(r.rows);
        setTotal(r.total);
      })
      .catch(e => {
        if (cancelled) return;
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load transactions', detail: errorText(e) });
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [fetchReq, page, pageSize, toast]);

  const open = r => navigate('/ar/transactions/' + r.id);

  const reload = (overrides = {}) => {
    setPage(0);
    setFetchReq(prev => ({
      q: overrides.q !== undefined ? overrides.q : q,
      cls: overrides.cls !== undefined ? overrides.cls : cls,
      status: overrides.status !== undefined ? overrides.status : status,
      dueStatus: overrides.dueStatus !== undefined ? overrides.dueStatus : dueStatus,
      ouId: overrides.ouId !== undefined ? overrides.ouId : ouId,
      customer: overrides.customer !== undefined ? overrides.customer : customer,
      from: overrides.from !== undefined ? overrides.from : from,
      to: overrides.to !== undefined ? overrides.to : to,
      seq: prev.seq + 1,
    }));
  };

  const setCustomerVal = v => {
    const c = v && typeof v === 'object' ? v : null;
    setCustomer(c);
    reload({ customer: c });
  };

  const search = async query => {
    try {
      const r = await http.get('/api/ar/customers/options', { params: { q: query, take: '15' } });
      setFound(r.map(c => ({ ...c, label: `${c.number} - ${c.name}` })));
    } catch {
      setFound([]);
    }
  };

  return (
    <div className="p-ar-txn-list">
      <style>{`.p-ar-txn-list tr.clickable { cursor: pointer; }`}</style>
      <PageHeader title="Invoices and memos" subtitle={`${total} transactions`}>
        {auth.can('AR.TXN_ENTER') && (
          <UiButton icon="plus" label="New transaction" onClick={() => navigate('/ar/transactions/new')} />
        )}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="tx-q">Search</label>
          <input
            id="tx-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={e => setQ(e.target.value)}
            onKeyDown={e => {
              if (e.key === 'Enter') reload();
            }}
            placeholder="Number, customer or PO"
            aria-label="Search transactions"
          />
        </div>
        <div className="field">
          <label htmlFor="tx-cust">Customer</label>
          <UiAutocomplete
            inputId="tx-cust"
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
          <label htmlFor="tx-class">Class</label>
          <UiSelect
            inputId="tx-class"
            options={AR_CLASSES}
            optionLabel="label"
            optionValue="value"
            value={cls}
            onChange={v => {
              setCls(v);
              reload({ cls: v });
            }}
            showClear
            placeholder="All classes"
            ariaLabel="Class"
          />
        </div>
        <div className="field">
          <label htmlFor="tx-status">Status</label>
          <UiSelect
            inputId="tx-status"
            options={AR_STATUSES}
            value={status}
            onChange={v => {
              setStatus(v);
              reload({ status: v });
            }}
            showClear
            placeholder="All statuses"
            ariaLabel="Status"
          />
        </div>
        <div className="field">
          <label htmlFor="tx-due">Due status</label>
          <UiSelect
            inputId="tx-due"
            options={AR_DUE_STATUSES}
            value={dueStatus}
            onChange={v => {
              setDueStatus(v);
              reload({ dueStatus: v });
            }}
            showClear
            placeholder="Any"
            ariaLabel="Due status"
          />
        </div>
        <div className="field">
          <label htmlFor="tx-ou">Operating unit</label>
          <UiSelect
            inputId="tx-ou"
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
          <label htmlFor="tx-from">From</label>
          <input
            id="tx-from"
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
          <label htmlFor="tx-to">To</label>
          <input
            id="tx-to"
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
        <UiButton label="Search" icon="search" severity="secondary" outlined onClick={() => reload()} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Class</th>
              <th>Customer</th>
              <th>OU</th>
              <th>Date</th>
              <th>Due</th>
              <th className="num">Amount</th>
              <th className="num">Due amount</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="No transactions" message="No invoices or memos match the filters." />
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
                  <td>{classLabel(r.class)}</td>
                  <td>{r.customerName}</td>
                  <td>{r.ouCode}</td>
                  <td className="whitespace-nowrap">{r.transactionDate}</td>
                  <td className="whitespace-nowrap">{r.dueDate}</td>
                  <td className="num">
                    {r.currency} {fmtNumber(r.amount, '1.2-2')}
                  </td>
                  <td className="num">{r.status === 'Complete' ? fmtNumber(r.amountDue, '1.2-2') : ''}</td>
                  <td>
                    <UiTag value={r.status} severity={arSeverity(r.status)} />
                    {r.status === 'Complete' && (
                      <>
                        {' '}
                        <UiTag value={r.dueStatus} severity={arSeverity(r.dueStatus)} />
                      </>
                    )}
                    {r.einvoiceStatus && (
                      <>
                        {' '}
                        <UiTag value={`E-invoice ${r.einvoiceStatus}`} severity={arSeverity(r.einvoiceStatus)} />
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
