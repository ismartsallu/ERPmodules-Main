import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, StatCard, UiAutocomplete, UiButton, UiTableWrap, UiTag, fmtNumber, label, useToast } from '@/components/ui';
import { searchSuppliers, todayIso } from './ap-shared';

/** Supplier balance, running statement and payment history. Opened from the aging with ?supplierId=. */
export function ApSupplierStatement() {
  const toast = useToast();
  const [searchParams] = useSearchParams();

  const [suggestions, setSuggestions] = useState([]);
  const [picked, setPicked] = useState(null);
  const [supplier, setSupplier] = useState(null);
  const [supplierId, setSupplierId] = useState(null);
  const [from, setFrom] = useState(() => `${new Date().getFullYear()}-01-01`);
  const [to, setTo] = useState(() => todayIso());
  const [balance, setBalance] = useState(null);
  const [statement, setStatement] = useState(null);
  const [payments, setPayments] = useState([]);
  const [loading, setLoading] = useState(false);

  const fmt = v => v.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

  const load = async (id = supplierId, nextFrom = from, nextTo = to) => {
    if (!id) return;
    const base = `/api/ap/suppliers/${id}`;
    const range = { from: nextFrom, to: nextTo };
    setLoading(true);
    try {
      const [bal, stmt, pays] = await Promise.all([
        http.get(`${base}/balance`),
        http.get(`${base}/statement`, { params: range }),
        http.get(`${base}/payment-history`, { params: range }),
      ]);
      setBalance(bal);
      setStatement(stmt);
      setPayments(pays);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load the statement', detail: errorText(e) });
    }
    setLoading(false);
  };

  /** Picks a supplier (from the autocomplete, or by id from the aging drill) and loads its statement. */
  const pick = async v => {
    setSupplierId(v.id);
    setBalance(null);
    setStatement(null);
    setPayments([]);
    try {
      const d = await http.get(`/api/po/suppliers/${v.id}`);
      setSupplier(d.supplier);
      setPicked({ id: v.id, number: d.supplier.number, name: d.supplier.name, label: `${d.supplier.number} ${d.supplier.name}` });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load supplier', detail: errorText(e) });
      return;
    }
    await load(v.id);
  };

  useEffect(() => {
    const id = Number(searchParams.get('supplierId'));
    if (id > 0) pick({ id });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const search = async q => {
    try {
      setSuggestions(await searchSuppliers(q));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Supplier search failed', detail: errorText(e) });
    }
  };

  return (
    <div className="p-ap-inquiry-statement">
      <style>{`
        .p-ap-inquiry-statement tr.total td { font-weight: 700; background: var(--ui-hover); }
        .p-ap-inquiry-statement .sub { color: var(--ui-text-muted); font-size: .8rem; }
      `}</style>
      <PageHeader title="Supplier statement" subtitle={supplier ? `${supplier.number} ${supplier.name}` : 'Balance, statement and payments'} />
      <section className="toolbar" aria-label="Filters">
        <div className="field min-w-80">
          <label htmlFor="st-sup">Supplier</label>
          <UiAutocomplete
            inputId="st-sup"
            value={picked}
            onChange={v => setPicked(v && typeof v === 'object' ? v : null)}
            suggestions={suggestions}
            completeMethod={search}
            onSelect={item => pick(item)}
            optionLabel="label"
            forceSelection
            placeholder="Supplier number or name"
            ariaLabel="Supplier"
          />
        </div>
        <div className="field">
          <label htmlFor="st-from">From</label>
          <input id="st-from" className="ui-input" type="date" value={from} onChange={e => setFrom(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="st-to">To</label>
          <input id="st-to" className="ui-input" type="date" value={to} onChange={e => setTo(e.target.value)} />
        </div>
        <UiButton label="Run" icon="search" disabled={!supplierId} loading={loading} onClick={() => load()} />
      </section>

      {balance && (
        <div className="kpis">
          <StatCard label="Balance" icon="wallet" value={fmt(balance.balance)} hint="Functional currency, all operating units you can view" />
          <StatCard label="Overdue" icon="exclamation-circle" value={fmt(balance.overdue)} hint="Past due date today" />
          <StatCard label="Open invoices" icon="file" value={balance.openInvoices} />
        </div>
      )}

      {statement && (
        <>
          <h3 className="mt-5 mb-2">Statement</h3>
          <UiTableWrap loading={loading}>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Type</th>
                  <th>Reference</th>
                  <th>Description</th>
                  <th className="num">Debit</th>
                  <th className="num">Credit</th>
                  <th className="num">Balance</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <td>{statement.from ?? ''}</td>
                  <td colSpan={5}>
                    <b>Opening balance</b>
                  </td>
                  <td className="num">
                    <b>{fmtNumber(statement.opening, '1.2-2')}</b>
                  </td>
                </tr>
                {statement.lines.length === 0 ? (
                  <tr>
                    <td colSpan={7}>
                      <EmptyState title="No activity" message="No invoices, memos or payments in this range." />
                    </td>
                  </tr>
                ) : (
                  statement.lines.map((l, idx) => (
                    <tr key={idx}>
                      <td>{l.date}</td>
                      <td>
                        <UiTag value={l.type} severity="secondary" />
                      </td>
                      <td>{l.reference}</td>
                      <td className="sub">{l.description}</td>
                      <td className="num">{l.debit ? fmtNumber(l.debit, '1.2-2') : ''}</td>
                      <td className="num">{l.credit ? fmtNumber(l.credit, '1.2-2') : ''}</td>
                      <td className="num">{fmtNumber(l.balance, '1.2-2')}</td>
                    </tr>
                  ))
                )}
                <tr className="total">
                  <td colSpan={6}>Closing balance</td>
                  <td className="num">{fmtNumber(statement.closing, '1.2-2')}</td>
                </tr>
              </tbody>
            </table>
          </UiTableWrap>

          <h3 className="mt-5 mb-2">Payment history</h3>
          <UiTableWrap loading={loading}>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Payment</th>
                  <th>Method</th>
                  <th>Status</th>
                  <th className="num">Amount</th>
                  <th>Invoices settled</th>
                </tr>
              </thead>
              <tbody>
                {payments.length === 0 ? (
                  <tr>
                    <td colSpan={6}>
                      <EmptyState title="No payments" message="This supplier has no payments in the range." />
                    </td>
                  </tr>
                ) : (
                  payments.map(p => (
                    <tr key={p.id}>
                      <td>{p.paymentDate}</td>
                      <td>
                        <b>{p.number}</b>
                      </td>
                      <td>{label(p.method)}</td>
                      <td>
                        <UiTag value={p.status} severity={p.status === 'Voided' ? 'danger' : 'secondary'} />
                      </td>
                      <td className="num">
                        {p.currency} {fmtNumber(p.amount, '1.2-2')}
                      </td>
                      <td>
                        {p.invoices.map((i, idx) => (
                          <div key={`${i.number}-${idx}`} className="sub">
                            {i.number} ({i.supplierInvoiceNumber}): {fmtNumber(i.amountPaid, '1.2-2')}
                            {i.whtWithheld ? ` + WHT ${fmtNumber(i.whtWithheld, '1.2-2')}` : ''}
                          </div>
                        ))}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </>
      )}
    </div>
  );
}
