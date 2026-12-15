import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiPaginator, UiSelect, UiTableWrap, fmtNumber, paginate, useToast } from '@/components/ui';

/** Trial balance for a ledger + period. Opening/ending are signed Dr - Cr. */
export function TrialBalance() {
  const toast = useToast();
  const [ledgers, setLedgers] = useState([]);
  const [periods, setPeriods] = useState([]);
  const [tb, setTb] = useState(null);
  const [loading, setLoading] = useState(false);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(50);
  const [ledgerId, setLedgerId] = useState(null);
  const [periodId, setPeriodId] = useState(null);

  const pageRows = useMemo(() => paginate(tb?.rows ?? [], page, size), [tb, page, size]);

  useEffect(() => {
    http.get('/api/org/ledgers').then(setLedgers);
  }, []);

  const loadPeriods = async lid => {
    setPeriodId(null);
    if (!lid) {
      setPeriods([]);
      return;
    }
    setPeriods(await http.get(`/api/org/ledgers/${lid}/periods`));
  };

  const run = async () => {
    setLoading(true);
    try {
      setTb(await http.get('/api/gl/balances/trial-balance', { params: { ledgerId, periodId } }));
      setPage(0);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Failed', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  };

  const download = async () => {
    try {
      const blob = await http.post(
        '/api/reports/trial-balance/export',
        { ledger: String(ledgerId), period: String(periodId) },
        { params: { format: 'xlsx' }, responseType: 'blob' },
      );
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = 'trial-balance.xlsx';
      a.click();
      URL.revokeObjectURL(a.href);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Export failed', detail: errorText(e) });
    }
  };

  return (
    <>
      <PageHeader title="Trial Balance" />
      <section className="toolbar" aria-label="Filter">
        <UiSelect
          options={ledgers}
          optionLabel="name"
          optionValue="id"
          value={ledgerId}
          onChange={v => {
            setLedgerId(v);
            loadPeriods(v);
          }}
          placeholder="Ledger"
          ariaLabel="Ledger"
        />
        <UiSelect
          options={periods}
          optionLabel="name"
          optionValue="id"
          value={periodId}
          onChange={setPeriodId}
          placeholder="Period"
          ariaLabel="Period"
        />
        <UiButton
          label="Run"
          icon="play"
          onClick={run}
          disabled={!ledgerId || !periodId}
          loading={loading}
        />
        <UiButton label="Export Excel" icon="file-excel" severity="secondary" onClick={download} disabled={!tb} />
      </section>
      {tb && (
        <>
          {!tb.balanced && <p role="alert">Total debits do not equal total credits.</p>}
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Account</th>
                  <th>Description</th>
                  <th className="num">Opening</th>
                  <th className="num">Period Dr</th>
                  <th className="num">Period Cr</th>
                  <th className="num">Ending</th>
                </tr>
              </thead>
              <tbody>
                {pageRows.length === 0 ? (
                  <tr>
                    <td colSpan={6}>
                      <EmptyState title="No balances" message="No balances for this period." />
                    </td>
                  </tr>
                ) : (
                  pageRows.map(r => (
                    <tr key={r.ccid}>
                      <td>
                        <Link
                          to={`/gl/account-inquiry?${new URLSearchParams({
                            ledgerId: String(ledgerId),
                            periodId: String(periodId),
                            code: r.code,
                          }).toString()}`}
                        >
                          {r.code}
                        </Link>
                      </td>
                      <td>{r.description}</td>
                      <td className="num">{fmtNumber(r.opening, '1.2-2')}</td>
                      <td className="num">{fmtNumber(r.periodDr, '1.2-2')}</td>
                      <td className="num">{fmtNumber(r.periodCr, '1.2-2')}</td>
                      <td className="num">{fmtNumber(r.ending, '1.2-2')}</td>
                    </tr>
                  ))
                )}
              </tbody>
              <tfoot>
                <tr>
                  <td colSpan={2}>
                    <strong>Total</strong>
                  </td>
                  <td className="num">{fmtNumber(tb.totals.opening, '1.2-2')}</td>
                  <td className="num">{fmtNumber(tb.totals.dr, '1.2-2')}</td>
                  <td className="num">{fmtNumber(tb.totals.cr, '1.2-2')}</td>
                  <td className="num">{fmtNumber(tb.totals.ending, '1.2-2')}</td>
                </tr>
              </tfoot>
            </table>
          </UiTableWrap>
          {tb.rows.length > 50 && (
            <UiPaginator total={tb.rows.length} page={page} pageSize={size} onPageChange={setPage} onPageSizeChange={setSize} />
          )}
        </>
      )}
    </>
  );
}
