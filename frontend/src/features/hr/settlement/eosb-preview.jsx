import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiSelect, UiTableWrap, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';

export const TERMINATION_REASONS = ['Resignation', 'EmployerTermination', 'ContractEnd', 'Article80', 'Retirement', 'Death', 'Other'];

/** What would an employee receive if their service ended on a date (Labour Law art. 84 and 85). */
export function EosbPreviewPage() {
  const toast = useToast();
  const [emps, setEmps] = useState([]);
  const [employeeId, setEmployeeId] = useState(null);
  const [reason, setReason] = useState('EmployerTermination');
  const [asOf, setAsOf] = useState(() => new Date().toISOString().slice(0, 10));
  const [p, setP] = useState(null);
  const [busy, setBusy] = useState(false);

  const options = emps.filter(e => e.isActive).map(e => ({ id: e.id, label: `${e.employeeNumber} ${e.fullName}` }));

  useEffect(() => {
    http
      .get('/api/hr/employees')
      .then(r => setEmps(Array.isArray(r) ? r : r.items ?? []))
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load employees', detail: errorText(e) }));
  }, [toast]);

  const run = async () => {
    setBusy(true);
    try {
      setP(await http.get('/api/hr/eosb/preview', { params: { employeeId: String(employeeId), asOf, reason } }));
    } catch (e) {
      setP(null);
      toast.add({ severity: 'error', summary: 'Could not calculate', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="EOSB Calculator" subtitle="End of service benefit preview for an active employee" />
      <section className="toolbar" aria-label="Inputs">
        <div className="field">
          <label htmlFor="ep-emp">Employee</label>
          <UiSelect inputId="ep-emp" options={options} optionLabel="label" optionValue="id" value={employeeId} onChange={setEmployeeId} filter placeholder="Select employee" ariaLabel="Employee" />
        </div>
        <div className="field">
          <label htmlFor="ep-date">As of</label>
          <input id="ep-date" className="ui-input" type="date" value={asOf} onChange={e => setAsOf(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="ep-reason">Reason</label>
          <UiSelect inputId="ep-reason" options={TERMINATION_REASONS} value={reason} onChange={setReason} ariaLabel="Reason" />
        </div>
        <UiButton label="Calculate" icon="calculator" disabled={!employeeId} loading={busy} onClick={run} />
      </section>
      {p && (
        <div className="surface-card">
          <h3 className="card-title">
            {p.employeeNumber} {p.employeeName}
          </h3>
          <div className="form-grid cols-3">
            <div className="field">
              <label>Hire date</label>
              <div>{p.hireDate}</div>
            </div>
            <div className="field">
              <label>Service (years) as of {p.asOf}</label>
              <div>{fmtNumber(p.serviceYears, '1.2-4')}</div>
            </div>
            <div className="field">
              <label>EOSB wage</label>
              <div>{fmtNumber(p.wage, '1.2-2')}</div>
            </div>
            <div className="field">
              <label>Full amount (art. 84)</label>
              <div>{fmtNumber(p.fullAmount, '1.2-2')}</div>
            </div>
            <div className="field">
              <label>Factor ({fmtLabel(p.reason)})</label>
              <div>{fmtNumber(p.factor, '1.0-6')}</div>
            </div>
            <div className="field">
              <label>EOSB payable</label>
              <div><b>{fmtNumber(p.amount, '1.2-2')}</b></div>
            </div>
          </div>
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Wage component</th>
                  <th className="num">Monthly amount</th>
                </tr>
              </thead>
              <tbody>
                {p.components.map(c => (
                  <tr key={c.componentId}>
                    <td>
                      {c.code} {c.name}
                    </td>
                    <td className="num">{fmtNumber(c.amount, '1.2-2')}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </UiTableWrap>
        </div>
      )}
    </>
  );
}
