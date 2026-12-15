import { useCallback, useEffect, useMemo, useState } from 'react';
import { useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { EmptyState, PageHeader, StatCard, UiButton, UiDialog, UiMessage, UiNumber, UiTableWrap, UiTag, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';
import { today } from './payroll-common';

/** Salary history of one employee. A change closes the row in force the day before the effective date and opens a new one. */
export function PayrollEmployeeSalary() {
  const toast = useToast();
  const auth = useAuth();
  const { id } = useParams();

  const [d, setD] = useState(null);
  const [warnings, setWarnings] = useState([]);
  const [edits, setEdits] = useState([]);
  const [dialog, setDialog] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [effectiveFrom, setEffectiveFrom] = useState(() => today());
  const [reason, setReason] = useState('');

  const changed = useMemo(() => edits.filter((e) => e.amount !== null && e.amount !== e.before), [edits]);

  const load = useCallback(async () => {
    try {
      const res = await http.get(`/api/payroll/employees/${id}/salaries`);
      setD(res);
      breadcrumbService.setDetail(res.employee.employeeNumber);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load salary', detail: errorText(e) });
    }
  }, [id, toast]);

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  const openChange = async () => {
    if (!d) return;
    setError('');
    try {
      const comps = (await http.get('/api/payroll/components')).filter((c) => c.isRecurring && c.isActive);
      const cur = new Map(d.current.map((r) => [r.componentId, r.amount]));
      setEdits(
        comps.map((c) => ({
          componentId: c.id,
          code: c.code,
          name: c.name,
          kind: c.kind,
          amount: cur.get(c.id) ?? 0,
          before: cur.get(c.id) ?? 0,
        })),
      );
      setDialog(true);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load components', detail: errorText(e) });
    }
  };

  const save = async () => {
    setSaving(true);
    setError('');
    try {
      const r = await http.post(`/api/payroll/employees/${id}/salaries`, {
        effectiveFrom,
        reason: reason || null,
        items: changed.map((e) => ({ componentId: e.componentId, amount: e.amount })),
      });
      setD(r.salaries);
      setWarnings(r.warnings ?? []);
      setDialog(false);
      toast.add({ severity: 'success', summary: 'Salary changed' });
    } catch (e) {
      setError(errorText(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <PageHeader title={d ? d.employee.fullName : 'Employee salary'} subtitle={d ? `${d.employee.employeeNumber} · ${d.employee.jobTitle}` : ''}>
        {auth.can('HR.SALARY_EDIT') && <UiButton icon="pencil" label="Change salary" onClick={openChange} />}
      </PageHeader>
      {warnings.map((w, i) => (
        <UiMessage key={i} severity="warn">{w}</UiMessage>
      ))}
      {d && (
        <>
          <div className="kpis">
            <StatCard label="Current gross (monthly)" icon="wallet" value={fmtNumber(d.gross, '1.2-2')} />
          </div>
          <div className="surface-card">
            <h3 className="card-title">Salary in force today</h3>
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Component</th>
                    <th>Kind</th>
                    <th>Since</th>
                    <th className="num">Monthly amount</th>
                  </tr>
                </thead>
                <tbody>
                  {d.current.length ? (
                    d.current.map((r) => (
                      <tr key={r.id}>
                        <td><b>{r.componentCode}</b> {r.componentName}</td>
                        <td>{fmtLabel(r.kind)}</td>
                        <td>{r.effectiveFrom}</td>
                        <td className="num">{fmtNumber(r.amount, '1.2-2')}</td>
                      </tr>
                    ))
                  ) : (
                    <tr>
                      <td colSpan={4}>
                        <EmptyState title="No salary" message="No salary components are in force for this employee." />
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </div>
          <div className="surface-card">
            <h3 className="card-title">History</h3>
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Component</th>
                    <th>From</th>
                    <th>To</th>
                    <th className="num">Amount</th>
                    <th>Reason</th>
                  </tr>
                </thead>
                <tbody>
                  {d.history.map((r) => (
                    <tr key={r.id}>
                      <td><b>{r.componentCode}</b></td>
                      <td>{r.effectiveFrom}</td>
                      <td>{r.effectiveTo ? r.effectiveTo : <UiTag value="Open" severity="success" />}</td>
                      <td className="num">{fmtNumber(r.amount, '1.2-2')}</td>
                      <td>{fmtLabel(r.reason)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </UiTableWrap>
          </div>
        </>
      )}

      <UiDialog
        header="Change salary"
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(640px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Save change" loading={saving} disabled={!changed.length} onClick={save} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="cs-date">Effective from<span className="req">*</span></label>
            <input id="cs-date" className="ui-input" type="date" value={effectiveFrom} onChange={(e) => setEffectiveFrom(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="cs-reason">Reason</label>
            <input id="cs-reason" className="ui-input" value={reason} onChange={(e) => setReason(e.target.value)} maxLength={200} placeholder="Annual increment, promotion..." />
          </div>
        </div>
        <UiTableWrap>
          <table className="ui-table">
            <thead>
              <tr>
                <th>Component</th>
                <th className="num">Current</th>
                <th className="num">New monthly amount</th>
              </tr>
            </thead>
            <tbody>
              {edits.map((e, idx) => (
                <tr key={e.componentId}>
                  <td><b>{e.code}</b> {e.name}</td>
                  <td className="num">{fmtNumber(e.before, '1.2-2')}</td>
                  <td className="num">
                    <UiNumber
                      value={e.amount}
                      onChange={(v) => setEdits((arr) => arr.map((row, i) => (i === idx ? { ...row, amount: v } : row)))}
                      min={0}
                      ariaLabel={`New amount for ${e.code}`}
                    />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </UiTableWrap>
        <small className="hint">Only components whose amount changed are saved.</small>
        {error && <p className="error" role="alert">{error}</p>}
      </UiDialog>
    </>
  );
}
