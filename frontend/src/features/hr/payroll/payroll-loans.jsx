import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiNumber, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { loadEmployees, today } from './payroll-common';

const STATUSES = ['Active', 'Settled', 'Cancelled'];

/** Employee loans: every payroll run deducts the installment (or what is left) and the balance falls when the run is posted. */
export function PayrollLoans() {
  const toast = useToast();
  const auth = useAuth();

  const [status, setStatus] = useState(null);
  const [rows, setRows] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [components, setComponents] = useState([]);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [dialog, setDialog] = useState(false);
  const [m, setM] = useState({});

  const load = useCallback(async (st = status) => {
    setLoading(true);
    try {
      setRows(await http.get('/api/payroll/loans', { params: st ? { status: st } : {} }));
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load loans', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [status, toast]);

  useEffect(() => {
    loadEmployees().then(setEmployees).catch(() => {});
    http.get('/api/payroll/components')
      .then((c) => setComponents(c.filter((x) => x.isActive && x.kind === 'Deduction').map((x) => ({ label: `${x.code} - ${x.name}`, value: x.id }))))
      .catch(() => {});
    load(null);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const open = () => {
    setError('');
    setM({ employeeId: null, componentId: components[0]?.value ?? null, amount: null, installmentAmount: null, startDate: today() });
    setDialog(true);
  };

  const save = async () => {
    setSaving(true);
    setError('');
    try {
      await http.post('/api/payroll/loans', m);
      setDialog(false);
      toast.add({ severity: 'success', summary: 'Loan created' });
      await load(status);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setSaving(false);
    }
  };

  const cancel = async (r) => {
    try {
      await http.post(`/api/payroll/loans/${r.id}/cancel`, {});
      await load(status);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not cancel the loan', detail: errorText(e) });
    }
  };

  return (
    <>
      <PageHeader title="Employee loans" subtitle={`${rows.length} loans`}>
        {auth.can('PAY.RUN') && <UiButton icon="plus" label="New loan" onClick={open} />}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="ln-status">Status</label>
          <UiSelect
            inputId="ln-status"
            options={STATUSES}
            value={status}
            onChange={(v) => {
              setStatus(v);
              load(v);
            }}
            showClear
            placeholder="All statuses"
            ariaLabel="Status"
          />
        </div>
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Employee</th>
              <th>Deduction component</th>
              <th>Start</th>
              <th className="num">Amount</th>
              <th className="num">Installment</th>
              <th className="num">Outstanding</th>
              <th>Status</th>
              <th className="actions" />
            </tr>
          </thead>
          <tbody>
            {rows.length ? (
              rows.map((r) => (
                <tr key={r.id}>
                  <td><b>{r.number}</b></td>
                  <td><b>{r.employeeNumber}</b> {r.employeeName}</td>
                  <td>{r.componentName}</td>
                  <td>{r.startDate}</td>
                  <td className="num">{fmtNumber(r.amount, '1.2-2')}</td>
                  <td className="num">{fmtNumber(r.installmentAmount, '1.2-2')}</td>
                  <td className="num">{fmtNumber(r.outstanding, '1.2-2')}</td>
                  <td><UiTag value={r.status} severity={r.status === 'Active' ? 'info' : r.status === 'Settled' ? 'success' : 'secondary'} /></td>
                  <td className="actions">
                    {auth.can('PAY.RUN') && r.status === 'Active' && (
                      <UiButton label="Cancel" size="small" severity="danger" text onClick={() => cancel(r)} />
                    )}
                  </td>
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="No loans" message="No employee loans match the filter." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header="New employee loan"
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(520px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Create loan" loading={saving} onClick={save} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="ln-emp">Employee<span className="req">*</span></label>
            <UiSelect inputId="ln-emp" options={employees} optionLabel="name" optionValue="id" filter value={m.employeeId ?? null} onChange={(v) => setM((x) => ({ ...x, employeeId: v }))} ariaLabel="Employee" placeholder="Select employee" />
          </div>
          <div className="field">
            <label htmlFor="ln-comp">Deduction component<span className="req">*</span></label>
            <UiSelect inputId="ln-comp" options={components} optionLabel="label" optionValue="value" value={m.componentId ?? null} onChange={(v) => setM((x) => ({ ...x, componentId: v }))} ariaLabel="Deduction component" placeholder="Select component" />
          </div>
          <div className="field">
            <label htmlFor="ln-amt">Loan amount<span className="req">*</span></label>
            <UiNumber inputId="ln-amt" value={m.amount ?? null} onChange={(v) => setM((x) => ({ ...x, amount: v }))} min={0.01} />
          </div>
          <div className="field">
            <label htmlFor="ln-inst">Monthly installment<span className="req">*</span></label>
            <UiNumber inputId="ln-inst" value={m.installmentAmount ?? null} onChange={(v) => setM((x) => ({ ...x, installmentAmount: v }))} min={0.01} />
          </div>
          <div className="field">
            <label htmlFor="ln-start">First deducted period contains<span className="req">*</span></label>
            <input id="ln-start" className="ui-input" type="date" value={m.startDate ?? ''} onChange={(e) => setM((x) => ({ ...x, startDate: e.target.value }))} />
          </div>
        </div>
        {error && <p className="error" role="alert">{error}</p>}
      </UiDialog>
    </>
  );
}
