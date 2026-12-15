import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiNumber, UiTableWrap, UiTag, useToast } from '@/components/ui';

/** Payroll periods of a year. A period closes automatically once its regular run is paid; reopening is possible for corrections. */
export function PayrollPeriods() {
  const toast = useToast();
  const auth = useAuth();

  const [year, setYear] = useState(() => new Date().getFullYear());
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async (y = year) => {
    setLoading(true);
    try {
      const list = await http.get('/api/payroll/periods', { params: { year: y } });
      setRows(list.slice().sort((a, b) => a.month - b.month));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load periods', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [year, toast]);

  useEffect(() => {
    load(year);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const generate = async () => {
    setBusy(true);
    try {
      await http.post('/api/payroll/periods/generate', { year });
      await load(year);
      toast.add({ severity: 'success', summary: `Periods for ${year} are ready` });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not generate periods', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const setStatus = async (p, action) => {
    try {
      await http.post(`/api/payroll/periods/${p.id}/${action}`, {});
      await load(year);
    } catch (e) {
      toast.add({ severity: 'error', summary: `Could not ${action} the period`, detail: errorText(e) });
    }
  };

  return (
    <>
      <PageHeader title="Payroll periods" subtitle={`${rows.length} periods in ${year}`}>
        {auth.can('PAY.SETUP') && (
          <UiButton icon="calendar-plus" label="Generate year" severity="secondary" outlined loading={busy} onClick={generate} />
        )}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="pp-year">Year</label>
          <UiNumber inputId="pp-year" value={year} onChange={(v) => setYear(v ?? new Date().getFullYear())} min={2000} max={2100} useGrouping={false} ariaLabel="Year" />
        </div>
        <UiButton label="Show" icon="search" severity="secondary" outlined onClick={() => load(year)} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Period</th>
              <th>From</th>
              <th>To</th>
              <th>Pay date</th>
              <th>Runs</th>
              <th>Status</th>
              {auth.can('PAY.APPROVE') && <th className="actions" />}
            </tr>
          </thead>
          <tbody>
            {rows.length ? (
              rows.map((p) => (
                <tr key={p.id}>
                  <td><b>{p.name}</b></td>
                  <td>{p.startDate}</td>
                  <td>{p.endDate}</td>
                  <td>{p.payDate}</td>
                  <td>{(p.runStatuses ?? []).join(', ') || '-'}</td>
                  <td><UiTag value={p.status} severity={p.status === 'Open' ? 'success' : 'secondary'} /></td>
                  {auth.can('PAY.APPROVE') && (
                    <td className="actions">
                      {p.status === 'Open' ? (
                        <UiButton label="Close" size="small" severity="secondary" outlined onClick={() => setStatus(p, 'close')} />
                      ) : (
                        <UiButton label="Reopen" size="small" severity="secondary" outlined onClick={() => setStatus(p, 'reopen')} />
                      )}
                    </td>
                  )}
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No periods" message="Generate the twelve payroll periods of this year." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
    </>
  );
}
