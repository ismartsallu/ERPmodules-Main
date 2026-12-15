import { useCallback, useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiTableWrap, fmtNumber, useToast } from '@/components/ui';

/** Accrued EOSB provision (posted payroll accruals) against the full art. 84 liability. */
export function EosbProvisionPage() {
  const toast = useToast();
  const [asOf, setAsOf] = useState(() => new Date().toISOString().slice(0, 10));
  const [rep, setRep] = useState(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(
    async (date = asOf) => {
      setLoading(true);
      try {
        setRep(await http.get('/api/hr/eosb/provision', { params: { asOf: date } }));
      } catch (e) {
        setRep(null);
        toast.add({ severity: 'error', summary: 'Could not load the report', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [asOf, toast],
  );

  useEffect(() => {
    load(asOf);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <>
      <PageHeader title="EOSB Provision Report" subtitle="Accrued provision against the liability as of a date" />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="pv-date">As of</label>
          <input id="pv-date" className="ui-input" type="date" value={asOf} onChange={e => setAsOf(e.target.value)} />
        </div>
        <UiButton label="Run" icon="play" loading={loading} onClick={() => load()} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Employee</th>
              <th>Hire date</th>
              <th className="num">Years</th>
              <th className="num">EOSB wage</th>
              <th className="num">Liability</th>
              <th className="num">Provision</th>
              <th className="num">Shortfall</th>
            </tr>
          </thead>
          <tbody>
            {(rep?.rows ?? []).map(r => (
              <tr key={r.employeeId}>
                <td>
                  {r.employeeNumber} {r.employeeName}
                </td>
                <td>{r.hireDate}</td>
                <td className="num">{fmtNumber(r.serviceYears, '1.2-2')}</td>
                <td className="num">{fmtNumber(r.wage, '1.2-2')}</td>
                <td className="num">{fmtNumber(r.liability, '1.2-2')}</td>
                <td className="num">{fmtNumber(r.provision, '1.2-2')}</td>
                <td className="num">{fmtNumber(r.shortfall, '1.2-2')}</td>
              </tr>
            ))}
            {!(rep?.rows?.length ?? 0) && !loading && (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No employees" message="No active employees with a hire date." />
                </td>
              </tr>
            )}
          </tbody>
          {rep && (
            <tfoot>
              <tr>
                <th colSpan={4}>Total</th>
                <th className="num">{fmtNumber(rep.totalLiability, '1.2-2')}</th>
                <th className="num">{fmtNumber(rep.totalProvision, '1.2-2')}</th>
                <th className="num">{fmtNumber(rep.totalShortfall, '1.2-2')}</th>
              </tr>
            </tfoot>
          )}
        </table>
      </UiTableWrap>
    </>
  );
}
