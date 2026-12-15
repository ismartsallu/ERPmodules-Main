import { useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiSelect, UiTableWrap, UiTag, fmtNumber, label, useToast } from '@/components/ui';
import { ledgerOptions } from './ap-shared';

/** Unrealised FX revaluation of open foreign-currency AP at period end. One auto-reversing journal per run. */
export function ApRevaluation() {
  const toast = useToast();
  const canRun = useAuth().can('AP.PERIOD_CLOSE');

  const [ledgers, setLedgers] = useState([]);
  const [ledgerId, setLedgerId] = useState(null);
  const [periods, setPeriods] = useState([]);
  const [periodId, setPeriodId] = useState(null);
  const [rateType, setRateType] = useState('CORPORATE');
  const [runs, setRuns] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);

  const ledgerChanged = async (nextLedgerId = ledgerId) => {
    setPeriodId(null);
    if (!nextLedgerId) return;
    setLoading(true);
    try {
      const [p, r] = await Promise.all([
        http.get('/api/ap/periods', { params: { ledgerId: nextLedgerId } }),
        http.get('/api/ap/revaluation', { params: { ledgerId: nextLedgerId } }),
      ]);
      setPeriods(p);
      setRuns(r);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load revaluation', detail: errorText(e) });
    }
    setLoading(false);
  };

  useEffect(() => {
    ledgerOptions()
      .then(l => {
        setLedgers(l);
        if (l.length) {
          setLedgerId(l[0].id);
          ledgerChanged(l[0].id);
        }
      })
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load ledgers', detail: errorText(e) }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const periodName = () => periods.find(p => p.periodId === periodId)?.name ?? '';

  const run = async () => {
    if (!ledgerId || !periodId) return;
    setBusy(true);
    try {
      const r = await http.post('/api/ap/revaluation', {
        ledgerId,
        periodId,
        rateType: rateType.trim() || null,
      });
      toast.add({ severity: 'success', summary: 'Revaluation posted', detail: `Journal ${r.journalId}, net ${r.netUnrealised}` });
      setConfirmOpen(false);
      await ledgerChanged();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Revaluation not run', detail: errorText(e), life: 8000 });
      setConfirmOpen(false);
    }
    setBusy(false);
  };

  return (
    <div className="p-ap-inquiry-revaluation">
      <style>{`
        .p-ap-inquiry-revaluation .hint { color: var(--ui-text-muted); font-size: var(--ui-fs-sm); margin: 0 0 1rem; max-width: 70ch; }
        .p-ap-inquiry-revaluation .gain { color: var(--ui-success-text); }
        .p-ap-inquiry-revaluation .loss { color: var(--ui-danger-text); }
      `}</style>
      <PageHeader title="FX revaluation of open AP" subtitle={`${runs.length} runs`} />
      <p className="hint">
        Open foreign-currency invoices are revalued at the period-end rate. A loss (liability grew) debits exchange loss; a gain credits exchange gain.
        The journal is dated period end and reverses automatically into the next period.
      </p>
      <section className="toolbar" aria-label="Run revaluation">
        <div className="field">
          <label htmlFor="rv-ledger">Ledger</label>
          <UiSelect
            inputId="rv-ledger"
            options={ledgers}
            optionLabel="name"
            optionValue="id"
            value={ledgerId}
            onChange={v => {
              setLedgerId(v);
              ledgerChanged(v);
            }}
            ariaLabel="Ledger"
          />
        </div>
        <div className="field">
          <label htmlFor="rv-period">Period</label>
          <UiSelect
            inputId="rv-period"
            options={periods}
            optionLabel="name"
            optionValue="periodId"
            value={periodId}
            onChange={setPeriodId}
            ariaLabel="Period"
          />
        </div>
        <div className="field">
          <label htmlFor="rv-rate">Rate type</label>
          <input
            id="rv-rate"
            className="ui-input"
            maxLength={20}
            value={rateType}
            onChange={e => setRateType(e.target.value)}
            aria-label="Rate type"
          />
        </div>
        {canRun && <UiButton label="Run revaluation" icon="play" disabled={!ledgerId || !periodId} onClick={() => setConfirmOpen(true)} />}
      </section>

      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Period</th>
              <th>Rate type</th>
              <th>Period end</th>
              <th className="num">Invoices</th>
              <th className="num">Net unrealised</th>
              <th>Journal</th>
              <th>Status</th>
              <th>Run at</th>
            </tr>
          </thead>
          <tbody>
            {runs.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <EmptyState
                    title="No revaluation runs"
                    message="Run the revaluation after the period's foreign-currency invoices are validated."
                  />
                </td>
              </tr>
            ) : (
              runs.map(r => (
                <tr key={r.id}>
                  <td>
                    <b>{r.periodName}</b>
                  </td>
                  <td>{label(r.rateType)}</td>
                  <td>{r.periodEndDate}</td>
                  <td className="num">{r.invoiceCount}</td>
                  <td className={`num ${r.netUnrealised > 0 ? 'loss' : r.netUnrealised < 0 ? 'gain' : ''}`.trim()}>
                    {fmtNumber(r.netUnrealised, '1.2-2')}{' '}
                    <span className="hint">{r.netUnrealised > 0 ? 'loss' : r.netUnrealised < 0 ? 'gain' : ''}</span>
                  </td>
                  <td>{r.journalNumber ?? ''}</td>
                  <td>
                    <UiTag value={r.reversed ? 'Reversed' : 'Active'} severity={r.reversed ? 'secondary' : 'success'} />
                  </td>
                  <td>{r.createdAt.slice(0, 16).replace('T', ' ')}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog header="Run FX revaluation" visible={confirmOpen} onVisibleChange={setConfirmOpen} width="min(480px, 95vw)">
        <p>
          Revalue open foreign-currency AP for {periodName()} at its period-end {label(rateType)} rate? One journal is posted and reverses into the
          next period. A period can be revalued again only after its journal is reversed.
        </p>
        <div className="dialog-actions">
          <UiButton label="Cancel" outlined onClick={() => setConfirmOpen(false)} />
          <UiButton label="Run" loading={busy} onClick={run} />
        </div>
      </UiDialog>
    </div>
  );
}
