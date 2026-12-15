import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ledgerOptions } from '@/features/payables/inquiry/ap-shared';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiMessage, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';

/** AR period close checks: blockers and warnings for a ledger period, with a link to the AR periods page where the period is closed. */
export function ArPeriodClose() {
  const toast = useToast();

  const [ledgers, setLedgers] = useState([]);
  const [ledgerId, setLedgerId] = useState(null);
  const [periods, setPeriods] = useState([]);
  const [periodId, setPeriodId] = useState(null);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async (lid, pid) => {
    if (!lid || !pid) return;
    setLoading(true);
    setError('');
    try {
      setData(await http.get(`/api/ar/periods/${lid}/${pid}/close-checks`));
    } catch (e) {
      setData(null);
      setError(errorText(e));
    } finally {
      setLoading(false);
    }
  }, []);

  const ledgerChanged = useCallback(
    async lid => {
      setLedgerId(lid);
      setPeriodId(null);
      setData(null);
      if (!lid) return;
      try {
        const rows = await http.get('/api/ar/periods', { params: { ledgerId: lid } });
        setPeriods(rows);
        const open = rows.find(p => p.arStatus === 'Open');
        if (open) {
          setPeriodId(open.periodId);
          load(lid, open.periodId);
        }
      } catch (e) {
        setError(errorText(e));
      }
    },
    [load],
  );

  useEffect(() => {
    ledgerOptions()
      .then(l => {
        setLedgers(l);
        if (l.length) ledgerChanged(l[0].id);
      })
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load ledgers', detail: errorText(e) }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <>
      <PageHeader title="AR period close checks" subtitle={data?.periodName ?? ''} />
      <section className="toolbar" aria-label="Ledger and period">
        <div className="field">
          <label htmlFor="pc-ledger">Ledger</label>
          <UiSelect
            inputId="pc-ledger"
            options={ledgers}
            optionLabel="name"
            optionValue="id"
            value={ledgerId}
            onChange={ledgerChanged}
            ariaLabel="Ledger"
          />
        </div>
        <div className="field">
          <label htmlFor="pc-period">Period</label>
          <UiSelect
            inputId="pc-period"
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
        <Link to="/ar/periods" className="self-end pb-2">
          Open AR periods
        </Link>
      </section>
      {error && <UiMessage severity="error">{error}</UiMessage>}
      {data ? (
        <>
          <UiMessage severity={data.canClose ? 'success' : 'error'}>
            {data.canClose
              ? 'No blockers: the period can be closed.'
              : 'Blockers must be cleared before the period can be closed.'}
          </UiMessage>
          <UiTableWrap loading={loading} maxHeight="none">
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Check</th>
                  <th>Result</th>
                  <th>Level</th>
                  <th className="num">Items</th>
                  <th className="num">Amount</th>
                </tr>
              </thead>
              <tbody>
                {data.checks.map(c => (
                  <tr key={c.code}>
                    <td>{c.message}</td>
                    <td>
                      <UiTag
                        value={c.count === 0 ? 'Passed' : c.severity === 'Blocker' ? 'Blocks close' : 'Review'}
                        severity={c.count === 0 ? 'success' : c.severity === 'Blocker' ? 'danger' : 'warn'}
                      />
                    </td>
                    <td>{c.severity}</td>
                    <td className="num">{c.count}</td>
                    <td className="num">{c.amount ? fmtNumber(c.amount, '1.2-2') : ''}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </UiTableWrap>
        </>
      ) : (
        !loading && (
          <EmptyState
            title="Choose a period"
            message="Pick a ledger and period to see what stands in the way of closing it."
          />
        )
      )}
    </>
  );
}
