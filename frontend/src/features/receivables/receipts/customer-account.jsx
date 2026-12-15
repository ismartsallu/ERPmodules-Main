import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, StatCard, UiButton, UiMessage, fmtNumber, label, useToast } from '@/components/ui';
import { blobErrorText, saveBlob, today } from './ar-util';

/** Customer account: balance, overdue, credit available, open items, unapplied receipts and statements. */
export function CustomerAccount() {
  const toast = useToast();
  const { id: paramId } = useParams();
  const id = Number(paramId);
  const navigate = useNavigate();

  const [a, setA] = useState(null);
  const [st, setSt] = useState(null);
  const [error, setError] = useState('');
  const [to, setTo] = useState(today);
  const [from, setFrom] = useState(() => new Date(new Date().getFullYear(), 0, 1).toISOString().slice(0, 10));

  const fmt = v => new Intl.NumberFormat('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(v);

  const load = useCallback(async targetId => {
    try {
      const acct = await http.get(`/api/ar/customers/${targetId}/account`);
      setA(acct);
      breadcrumbService.setDetail(acct.customer.name);
    } catch (e) {
      setError(errorText(e));
    }
  }, []);

  useEffect(() => {
    load(id);
  }, [id, load]);

  const view = async () => {
    try {
      setSt(await http.get(`/api/ar/customers/${id}/statement`, { params: { from, to } }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load the statement', detail: errorText(e) });
    }
  };

  const pdf = async () => {
    try {
      const blob = await http.get(`/api/ar/customers/${id}/statement.pdf`, {
        params: { from, to },
        responseType: 'blob',
      });
      saveBlob(blob, `Statement-${a?.customer.number}.pdf`);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not download the statement', detail: await blobErrorText(e) });
    }
  };

  return (
    <div className="p-ar-receipts-customer-account">
      <style>{`
        .p-ar-receipts-customer-account .cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(14rem, 1fr)); gap: .75rem; margin-bottom: 1rem; }
        .p-ar-receipts-customer-account .muted { font-size: .8rem; }
      `}</style>
      {a ? (
        <>
          <PageHeader title={a.customer.name} subtitle={`Customer ${a.customer.number} · functional currency amounts`}>
            <UiButton
              icon="plus"
              label="New receipt"
              severity="secondary"
              outlined
              onClick={() => navigate('/ar/receipts/new')}
            />
          </PageHeader>
          {error && <UiMessage severity="error">{error}</UiMessage>}
          {a.customer.creditHold && <UiMessage severity="warn">This customer is on credit hold.</UiMessage>}
          <div className="cards">
            <StatCard
              label="Balance"
              icon="wallet"
              value={fmt(a.balance)}
              hint="Open items less unapplied receipts"
            />
            <StatCard label="Overdue" icon="exclamation-circle" value={fmt(a.overdue)} hint="Past due date today" />
            <StatCard
              label="Credit available"
              icon="shield"
              value={a.availableCredit === null ? 'No limit' : fmt(a.availableCredit)}
              hint={a.creditLimit === null ? '' : `Limit ${fmt(a.creditLimit)}`}
            />
            <StatCard label="Disputed" icon="flag" value={fmt(a.disputed)} />
          </div>
          <div className="surface-card">
            <h2 className="form-section">Statement</h2>
            <div className="toolbar">
              <div className="field">
                <label htmlFor="ca-from">From</label>
                <input id="ca-from" className="ui-input" type="date" value={from} onChange={e => setFrom(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="ca-to">To</label>
                <input id="ca-to" className="ui-input" type="date" value={to} onChange={e => setTo(e.target.value)} />
              </div>
              <UiButton icon="eye" label="View" severity="secondary" outlined onClick={view} />
              <UiButton icon="file-pdf" label="Download PDF" severity="secondary" outlined onClick={pdf} />
            </div>
            {st && (
              <>
                <p>
                  Opening balance <b>{fmtNumber(st.openingBalance, '1.2-2')}</b> · closing balance{' '}
                  <b>{fmtNumber(st.closingBalance, '1.2-2')}</b>
                </p>
                <div className="ui-table-wrap">
                  <table className="ui-table">
                    <thead>
                      <tr>
                        <th>Date</th>
                        <th>Type</th>
                        <th>Number</th>
                        <th>Description</th>
                        <th className="num">Debit</th>
                        <th className="num">Credit</th>
                        <th className="num">Balance</th>
                      </tr>
                    </thead>
                    <tbody>
                      {st.lines.length === 0 ? (
                        <tr>
                          <td colSpan={7} className="muted">
                            No movements in this period.
                          </td>
                        </tr>
                      ) : (
                        st.lines.map((l, idx) => (
                          <tr key={idx}>
                            <td>{l.date}</td>
                            <td>{label(l.type)}</td>
                            <td>{l.number}</td>
                            <td>{l.description}</td>
                            <td className="num">{l.debit ? fmtNumber(l.debit, '1.2-2') : ''}</td>
                            <td className="num">{l.credit ? fmtNumber(l.credit, '1.2-2') : ''}</td>
                            <td className="num">{fmtNumber(l.balance, '1.2-2')}</td>
                          </tr>
                        ))
                      )}
                    </tbody>
                  </table>
                </div>
              </>
            )}
          </div>
          <div className="surface-card">
            <h2 className="form-section">Open items</h2>
            <div className="ui-table-wrap">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Document</th>
                    <th>Type</th>
                    <th>Date</th>
                    <th>Due</th>
                    <th className="num">Days overdue</th>
                    <th className="num">Amount</th>
                    <th className="num">Amount due</th>
                  </tr>
                </thead>
                <tbody>
                  {a.openItems.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="muted">
                        No open items.
                      </td>
                    </tr>
                  ) : (
                    a.openItems.map(i => (
                      <tr key={i.id}>
                        <td>
                          <b>{i.number}</b>
                          {i.inDispute && <span className="muted"> disputed</span>}
                        </td>
                        <td>{i.class}</td>
                        <td>{i.transactionDate}</td>
                        <td>{i.dueDate}</td>
                        <td className="num">{i.daysOverdue}</td>
                        <td className="num">
                          {i.currency} {fmtNumber(i.amount, '1.2-2')}
                        </td>
                        <td className="num">{fmtNumber(i.amountDue, '1.2-2')}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
          <div className="surface-card">
            <h2 className="form-section">Unapplied receipts</h2>
            <div className="ui-table-wrap">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Receipt</th>
                    <th>Date</th>
                    <th>Reference</th>
                    <th className="num">Amount</th>
                    <th className="num">Unapplied</th>
                  </tr>
                </thead>
                <tbody>
                  {a.receipts.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="muted">
                        No unapplied receipts.
                      </td>
                    </tr>
                  ) : (
                    a.receipts.map(r => (
                      <tr
                        key={r.id}
                        className="clickable"
                        tabIndex={0}
                        onClick={() => navigate('/ar/receipts/' + r.id)}
                        onKeyDown={e => {
                          if (e.key === 'Enter') navigate('/ar/receipts/' + r.id);
                        }}
                      >
                        <td>
                          <b>{r.number}</b>
                        </td>
                        <td>{r.receiptDate}</td>
                        <td>{r.reference}</td>
                        <td className="num">
                          {r.currency} {fmtNumber(r.amount, '1.2-2')}
                        </td>
                        <td className="num">{fmtNumber(r.unapplied, '1.2-2')}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </>
      ) : (
        error && <UiMessage severity="error">{error}</UiMessage>
      )}
    </div>
  );
}
