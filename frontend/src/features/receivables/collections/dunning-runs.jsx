import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { loadOus, runSeverity, today } from './coll-util';

/** Dunning runs: a new run is a draft preview; open it to review the letters and send. */
export function DunningRuns() {
  const toast = useToast();
  const navigate = useNavigate();
  const auth = useAuth();
  const [rows, setRows] = useState([]);
  const [ous, setOus] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [dlg, setDlg] = useState(false);
  const [asOf, setAsOf] = useState(() => today());
  const [minimum, setMinimum] = useState(0);
  const [ouId, setOuId] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setRows(await http.get('/api/ar/dunning-runs'));
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load dunning runs', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    loadOus().then(setOus).catch(() => {});
    load();
  }, [load]);

  const open = r => navigate(`/ar/collections/dunning-runs/${r.id}`);

  const create = async () => {
    setBusy(true);
    setError('');
    try {
      const r = await http.post('/api/ar/dunning-runs', {
        asOfDate: asOf,
        ouId,
        minimumAmount: minimum ?? 0,
      });
      setDlg(false);
      navigate(`/ar/collections/dunning-runs/${r.run.id}`);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Dunning runs" subtitle="Overdue letters by level, excluding disputed amounts and payment plans">
        {auth.can('AR.COLLECTIONS') && <UiButton icon="plus" label="New dunning run" onClick={() => setDlg(true)} />}
      </PageHeader>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Run</th>
              <th>As of</th>
              <th>Status</th>
              <th className="num">Letters</th>
              <th className="num">Pending</th>
              <th className="num">Sent</th>
              <th className="num">Skipped</th>
              <th className="num">Total overdue</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="No dunning runs" message="Create a run to preview the letters." />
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
                  <td>{r.asOfDate}</td>
                  <td>
                    <UiTag value={r.status} severity={runSeverity(r.status)} />
                  </td>
                  <td className="num">{r.letterCount}</td>
                  <td className="num">{r.pending}</td>
                  <td className="num">{r.sent}</td>
                  <td className="num">{r.skipped}</td>
                  <td className="num">{fmtNumber(r.totalOverdue, '1.2-2')}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiDialog
        header="New dunning run"
        visible={dlg}
        onVisibleChange={setDlg}
        width="min(30rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDlg(false)} />
            <UiButton label="Create preview" loading={busy} onClick={create} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field">
            <label htmlFor="dn-asof">As of date</label>
            <input id="dn-asof" className="ui-input" type="date" value={asOf} onChange={e => setAsOf(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="dn-min">Minimum amount</label>
            <UiNumber inputId="dn-min" value={minimum} onChange={setMinimum} min={0} maxFractionDigits={2} ariaLabel="Minimum amount" />
          </div>
          <div className="field span-all">
            <label htmlFor="dn-ou">Operating unit</label>
            <UiSelect
              inputId="dn-ou"
              options={ous}
              optionLabel="code"
              optionValue="id"
              value={ouId}
              onChange={setOuId}
              showClear
              placeholder="All"
              ariaLabel="Operating unit"
            />
          </div>
        </div>
        {error && <UiMessage severity="error">{error}</UiMessage>}
      </UiDialog>
    </>
  );
}
