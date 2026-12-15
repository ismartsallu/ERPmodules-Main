import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiMessage, UiSelect, useToast } from '@/components/ui';

/** Start a final settlement for an employee with a termination date. */
export function SettlementNew() {
  const navigate = useNavigate();
  const toast = useToast();

  const [list, setList] = useState([]);
  const [employeeId, setEmployeeId] = useState(null);
  const [notes, setNotes] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  const options = list.map(e => ({
    ...e,
    label: `${e.employeeNumber} ${e.employeeName} (${e.terminationDate}${e.reason ? ', ' + e.reason : ''})`,
  }));

  useEffect(() => {
    http
      .get('/api/hr/settlements/eligible')
      .then(setList)
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load employees', detail: errorText(e) }))
      .finally(() => setLoading(false));
  }, [toast]);

  const create = async () => {
    setBusy(true);
    try {
      const r = await http.post('/api/hr/settlements', { employeeId, notes: notes || null });
      navigate('/hr/settlements/' + r.settlement.id);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not create the settlement', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="New Final Settlement" subtitle="Employees with a termination date and no settlement yet" />
      <div className="surface-card">
        {!loading && !options.length && (
          <UiMessage severity="info">
            No terminated employees are waiting for a settlement. Terminate the employee first (termination date and reason).
          </UiMessage>
        )}
        <div className="form-grid">
          <div className="field span-2">
            <label htmlFor="fs-emp">Employee<span className="req">*</span></label>
            <UiSelect
              inputId="fs-emp"
              options={options}
              optionLabel="label"
              optionValue="employeeId"
              value={employeeId}
              onChange={setEmployeeId}
              filter
              placeholder="Select employee"
              ariaLabel="Employee"
            />
          </div>
          <div className="field span-2">
            <label htmlFor="fs-notes">Notes</label>
            <textarea id="fs-notes" className="ui-textarea" value={notes} onChange={e => setNotes(e.target.value)} maxLength={500} rows={2} />
          </div>
        </div>
        <div className="form-actions">
          <UiButton label="Cancel" severity="secondary" text onClick={() => navigate('/hr/settlements')} />
          <UiButton label="Create settlement" loading={busy} disabled={!employeeId} onClick={create} />
        </div>
      </div>
    </>
  );
}
