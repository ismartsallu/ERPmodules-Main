import { useCallback, useEffect, useMemo, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiNumber, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, paginate, useToast } from '@/components/ui';
import { loadEmployees } from './payroll-common';

const STATUSES = ['Open', 'Processed', 'Cancelled'];

/** One-off amounts for a period (bonus, commission, manual deduction) that the run of that period pays. */
export function PayrollEntries() {
  const toast = useToast();
  const auth = useAuth();

  const [periodId, setPeriodId] = useState(null);
  const [status, setStatus] = useState(null);
  const [rows, setRows] = useState([]);
  const [periods, setPeriods] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [components, setComponents] = useState([]);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [dialog, setDialog] = useState(false);
  const [editing, setEditing] = useState(null);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [m, setM] = useState({});

  const pageRows = useMemo(() => paginate(rows, page, pageSize), [rows, page, pageSize]);
  const openPeriods = useMemo(() => periods.filter((p) => p.status === 'Open'), [periods]);
  const periodName = (id) => periods.find((p) => p.id === id)?.name ?? id;

  const load = useCallback(async (pid = periodId, st = status) => {
    setLoading(true);
    setPage(0);
    const params = {};
    if (pid) params.periodId = String(pid);
    if (st) params.status = st;
    try {
      setRows(await http.get('/api/payroll/entries', { params }));
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load entries', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [periodId, status, toast]);

  useEffect(() => {
    http.get('/api/payroll/periods').then(setPeriods).catch(() => {});
    loadEmployees().then(setEmployees).catch(() => {});
    http.get('/api/payroll/components')
      .then((c) => setComponents(c.filter((x) => x.isActive && !['Gosi', 'Eosb', 'Loan'].includes(x.category)).map((x) => ({ label: `${x.code} - ${x.name}`, value: x.id }))))
      .catch(() => {});
    load(null, null);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const open = (r) => {
    setError('');
    setEditing(r ?? null);
    setM(
      r
        ? { employeeId: r.employeeId, periodId: r.periodId, componentId: r.componentId, amount: r.amount, note: r.note ?? '' }
        : { employeeId: null, periodId, componentId: null, amount: null, note: '' },
    );
    setDialog(true);
  };

  const save = async () => {
    setSaving(true);
    setError('');
    try {
      if (editing) await http.put(`/api/payroll/entries/${editing.id}`, m);
      else await http.post('/api/payroll/entries', m);
      setDialog(false);
      toast.add({ severity: 'success', summary: 'Entry saved' });
      await load(periodId, status);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setSaving(false);
    }
  };

  const remove = async (r) => {
    try {
      await http.delete(`/api/payroll/entries/${r.id}`);
      await load(periodId, status);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not delete the entry', detail: errorText(e) });
    }
  };

  return (
    <>
      <PageHeader title="One-off entries" subtitle={`${rows.length} entries`}>
        {auth.can('PAY.RUN') && <UiButton icon="plus" label="New entry" onClick={() => open()} />}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="pe-period">Period</label>
          <UiSelect
            inputId="pe-period"
            options={periods}
            optionLabel="name"
            optionValue="id"
            value={periodId}
            onChange={(v) => {
              setPeriodId(v);
              load(v, status);
            }}
            showClear
            placeholder="All periods"
            ariaLabel="Period"
          />
        </div>
        <div className="field">
          <label htmlFor="pe-status">Status</label>
          <UiSelect
            inputId="pe-status"
            options={STATUSES}
            value={status}
            onChange={(v) => {
              setStatus(v);
              load(periodId, v);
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
              <th>Employee</th>
              <th>Period</th>
              <th>Component</th>
              <th>Kind</th>
              <th className="num">Amount</th>
              <th>Note</th>
              <th>Status</th>
              <th className="actions" />
            </tr>
          </thead>
          <tbody>
            {pageRows.length ? (
              pageRows.map((r) => (
                <tr key={r.id}>
                  <td><b>{r.employeeNumber}</b> {r.employeeName}</td>
                  <td>{periodName(r.periodId)}</td>
                  <td>{r.componentCode}</td>
                  <td><UiTag value={r.kind} severity={r.kind === 'Earning' ? 'success' : 'warn'} /></td>
                  <td className="num">{fmtNumber(r.amount, '1.2-2')}</td>
                  <td>{r.note}</td>
                  <td><UiTag value={r.status} severity={r.status === 'Open' ? 'info' : 'secondary'} /></td>
                  <td className="actions">
                    {auth.can('PAY.RUN') && r.status !== 'Cancelled' && (
                      <>
                        <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit entry" onClick={() => open(r)} />
                        <UiButton icon="trash" text severity="danger" ariaLabel="Delete entry" onClick={() => remove(r)} />
                      </>
                    )}
                  </td>
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="No entries" message="No one-off entries match the filters." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={rows.length} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />

      <UiDialog
        header={editing ? 'Edit entry' : 'New entry'}
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(520px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Save" loading={saving} onClick={save} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="pe-emp">Employee<span className="req">*</span></label>
            <UiSelect inputId="pe-emp" options={employees} optionLabel="name" optionValue="id" filter value={m.employeeId ?? null} onChange={(v) => setM((x) => ({ ...x, employeeId: v }))} disabled={!!editing} ariaLabel="Employee" placeholder="Select employee" />
          </div>
          <div className="field">
            <label htmlFor="pe-per">Period<span className="req">*</span></label>
            <UiSelect inputId="pe-per" options={openPeriods} optionLabel="name" optionValue="id" value={m.periodId ?? null} onChange={(v) => setM((x) => ({ ...x, periodId: v }))} disabled={!!editing} ariaLabel="Period" placeholder="Select period" />
          </div>
          <div className="field">
            <label htmlFor="pe-comp">Component<span className="req">*</span></label>
            <UiSelect inputId="pe-comp" options={components} optionLabel="label" optionValue="value" value={m.componentId ?? null} onChange={(v) => setM((x) => ({ ...x, componentId: v }))} ariaLabel="Component" placeholder="Select component" />
          </div>
          <div className="field">
            <label htmlFor="pe-amt">Amount<span className="req">*</span></label>
            <UiNumber inputId="pe-amt" value={m.amount ?? null} onChange={(v) => setM((x) => ({ ...x, amount: v }))} min={0.01} />
          </div>
          <div className="field">
            <label htmlFor="pe-note">Note</label>
            <input id="pe-note" className="ui-input" value={m.note ?? ''} onChange={(e) => setM((x) => ({ ...x, note: e.target.value }))} maxLength={200} />
          </div>
        </div>
        {error && <p className="error" role="alert">{error}</p>}
      </UiDialog>
    </>
  );
}
