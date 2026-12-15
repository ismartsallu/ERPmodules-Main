import { useCallback, useEffect, useState } from 'react';
import { ledgerOptions } from '@/features/payables/inquiry/ap-shared';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiMessage, UiSelect, UiTableWrap, fmtNumber, useToast } from '@/components/ui';

/** AR-to-GL reconciliation: sub-ledger open balance against the GL receivable and unapplied cash accounts at period end. */
export function ArReconciliationPage() {
  const toast = useToast();

  const [ledgers, setLedgers] = useState([]);
  const [ledgerId, setLedgerId] = useState(null);
  const [periods, setPeriods] = useState([]);
  const [periodId, setPeriodId] = useState(null);
  const [rec, setRec] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const ledgerChanged = useCallback(async lid => {
    setLedgerId(lid);
    setPeriodId(null);
    setRec(null);
    if (!lid) return;
    try {
      setPeriods(await http.get('/api/ar/periods', { params: { ledgerId: lid } }));
    } catch (e) {
      setError(errorText(e));
    }
  }, []);

  useEffect(() => {
    ledgerOptions()
      .then(l => {
        setLedgers(l);
        if (l.length) ledgerChanged(l[0].id);
      })
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load ledgers', detail: errorText(e) }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const load = async (lid, pid) => {
    if (!lid || !pid) return;
    setLoading(true);
    setError('');
    try {
      setRec(await http.get('/api/ar/reconciliation', { params: { ledgerId: lid, periodId: pid } }));
    } catch (e) {
      setRec(null);
      setError(errorText(e));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="p-ar-extras-reconciliation">
      <style>{`
        .p-ar-extras-reconciliation .bad { color: var(--ui-danger-text); font-weight: 600; }
        .p-ar-extras-reconciliation .hint { color: var(--ui-text-muted); font-size: var(--ui-fs-sm); }
      `}</style>
      <PageHeader title="AR to GL reconciliation" subtitle={rec ? `${rec.periodName} (${rec.currency})` : ''} />
      <section className="toolbar" aria-label="Ledger and period">
        <div className="field">
          <label htmlFor="rc-ledger">Ledger</label>
          <UiSelect
            inputId="rc-ledger"
            options={ledgers}
            optionLabel="name"
            optionValue="id"
            value={ledgerId}
            onChange={ledgerChanged}
            ariaLabel="Ledger"
          />
        </div>
        <div className="field">
          <label htmlFor="rc-period">Period</label>
          <UiSelect
            inputId="rc-period"
            options={periods}
            optionLabel="name"
            optionValue="periodId"
            value={periodId}
            onChange={v => {
              setPeriodId(v);
              load(ledgerId, v);
            }}
            ariaLabel="Period"
          />
        </div>
      </section>
      {error && <UiMessage severity="error">{error}</UiMessage>}
      {rec ? (
        <>
          {rec.totals.difference !== 0 && (
            <UiMessage severity="warn">
              The sub-ledger and the GL receivable accounts differ by {fmtNumber(rec.totals.difference, '1.2-2')}.
            </UiMessage>
          )}
          <h3 className="card-title">Receivable control accounts</h3>
          <UiTableWrap loading={loading} maxHeight="none">
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Account</th>
                  <th className="num">Sub-ledger open balance</th>
                  <th className="num">Revaluation</th>
                  <th className="num">GL balance</th>
                  <th className="num">Difference</th>
                </tr>
              </thead>
              <tbody>
                {rec.receivables.length === 0 ? (
                  <tr>
                    <td colSpan={5}>
                      <EmptyState title="No receivable accounts" message="The ledger's operating units have no AR setup." />
                    </td>
                  </tr>
                ) : (
                  rec.receivables.map(a => (
                    <tr key={a.accountId}>
                      <td>
                        <b>{a.code}</b>
                        {a.byOu.map(o => (
                          <div key={o.ouId} className="hint">
                            {o.ouCode}: {fmtNumber(o.subledger, '1.2-2')}
                          </div>
                        ))}
                      </td>
                      <td className="num">{fmtNumber(a.subledger, '1.2-2')}</td>
                      <td className="num">{fmtNumber(a.revaluation, '1.2-2')}</td>
                      <td className="num">{fmtNumber(a.glBalance, '1.2-2')}</td>
                      <td className={`num ${a.difference !== 0 ? 'bad' : ''}`.trim()}>
                        {fmtNumber(a.difference, '1.2-2')}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
              <tfoot>
                <tr>
                  <td>
                    <b>Total</b>
                  </td>
                  <td className="num">
                    <b>{fmtNumber(rec.totals.subledger, '1.2-2')}</b>
                  </td>
                  <td className="num">
                    <b>{fmtNumber(rec.totals.revaluation, '1.2-2')}</b>
                  </td>
                  <td className="num">
                    <b>{fmtNumber(rec.totals.glBalance, '1.2-2')}</b>
                  </td>
                  <td className={`num ${rec.totals.difference !== 0 ? 'bad' : ''}`.trim()}>
                    <b>{fmtNumber(rec.totals.difference, '1.2-2')}</b>
                  </td>
                </tr>
              </tfoot>
            </table>
          </UiTableWrap>

          <h3 className="card-title mt-4">Unapplied cash</h3>
          <UiTableWrap maxHeight="none">
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Account</th>
                  <th className="num">Receipts unapplied</th>
                  <th className="num">GL balance (credit)</th>
                  <th className="num">Difference</th>
                </tr>
              </thead>
              <tbody>
                {rec.unapplied.map(a => (
                  <tr key={a.accountId}>
                    <td>
                      <b>{a.code}</b>
                    </td>
                    <td className="num">{fmtNumber(a.receipts, '1.2-2')}</td>
                    <td className="num">{fmtNumber(a.glBalance, '1.2-2')}</td>
                    <td className={`num ${a.difference !== 0 ? 'bad' : ''}`.trim()}>
                      {fmtNumber(a.difference, '1.2-2')}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </UiTableWrap>

          <h3 className="card-title mt-4">Not yet in the ledger</h3>
          <UiTableWrap maxHeight="none">
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Item</th>
                  <th className="num">Count</th>
                  <th className="num">Amount</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <td>Draft transactions dated in the period</td>
                  <td className="num">{rec.drafts.count}</td>
                  <td className="num">{fmtNumber(rec.drafts.amount, '1.2-2')}</td>
                </tr>
                <tr>
                  <td>Complete transactions without a journal</td>
                  <td className="num">{rec.unposted.count}</td>
                  <td className="num">{fmtNumber(rec.unposted.amount, '1.2-2')}</td>
                </tr>
              </tbody>
            </table>
          </UiTableWrap>
        </>
      ) : (
        !loading && <EmptyState title="Choose a period" message="Pick a ledger and period to reconcile." />
      )}
    </div>
  );
}
