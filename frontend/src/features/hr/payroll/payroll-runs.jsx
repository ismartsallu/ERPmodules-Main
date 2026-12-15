import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, paginate, useToast } from '@/components/ui';
import { runSeverity } from './payroll-common';

const STATUSES = ['Draft', 'Calculated', 'Approved', 'Posted', 'Paid', 'Cancelled'];

/** Payroll runs: one regular run per period and operating unit. */
export function PayrollRuns() {
  const toast = useToast();
  const navigate = useNavigate();
  const auth = useAuth();

  const [periodId, setPeriodId] = useState(null);
  const [status, setStatus] = useState(null);
  const [newPeriod, setNewPeriod] = useState(null);
  const [newOu, setNewOu] = useState(null);
  const [rows, setRows] = useState([]);
  const [periods, setPeriods] = useState([]);
  const [ous, setOus] = useState([]);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [dialog, setDialog] = useState(false);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);

  const pageRows = useMemo(() => paginate(rows, page, pageSize), [rows, page, pageSize]);
  const openPeriods = useMemo(() => periods.filter((p) => p.status === 'Open'), [periods]);

  const load = useCallback(async (pid = periodId, st = status) => {
    setLoading(true);
    setPage(0);
    const params = {};
    if (pid) params.periodId = String(pid);
    if (st) params.status = st;
    try {
      setRows(await http.get('/api/payroll/runs', { params }));
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load runs', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [periodId, status, toast]);

  useEffect(() => {
    http.get('/api/payroll/periods').then(setPeriods).catch(() => {});
    http.get('/api/org/operating-units').then(setOus).catch(() => {});
    load(null, null);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const open = () => {
    setError('');
    setNewPeriod(openPeriods[0]?.id ?? null);
    setNewOu(null);
    setDialog(true);
  };

  const create = async () => {
    setSaving(true);
    setError('');
    try {
      const r = await http.post('/api/payroll/runs', { periodId: newPeriod, operatingUnitId: newOu });
      setDialog(false);
      navigate(`/payroll/runs/${r.id}`);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <style>{'tr.clickable { cursor: pointer }'}</style>
      <PageHeader title="Payroll runs" subtitle={`${rows.length} runs`}>
        {auth.can('PAY.RUN') && <UiButton icon="plus" label="New run" onClick={open} />}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="pr-period">Period</label>
          <UiSelect
            inputId="pr-period"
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
          <label htmlFor="pr-status">Status</label>
          <UiSelect
            inputId="pr-status"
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
              <th>Run</th>
              <th>Period</th>
              <th>Operating unit</th>
              <th>Status</th>
              <th className="num">Employees</th>
              <th className="num">Earnings</th>
              <th className="num">Deductions</th>
              <th className="num">Net pay</th>
              <th className="num">Employer GOSI</th>
            </tr>
          </thead>
          <tbody>
            {pageRows.length ? (
              pageRows.map((r) => (
                <tr key={r.id} className="clickable" tabIndex={0} onClick={() => navigate(`/payroll/runs/${r.id}`)} onKeyDown={(e) => e.key === 'Enter' && navigate(`/payroll/runs/${r.id}`)}>
                  <td><b>{r.number}</b></td>
                  <td>{r.year}-{r.month < 10 ? '0' : ''}{r.month}</td>
                  <td>{r.operatingUnit}</td>
                  <td><UiTag value={r.status} severity={runSeverity(r.status)} /></td>
                  <td className="num">{r.employeeCount}</td>
                  <td className="num">{fmtNumber(r.totalEarnings, '1.2-2')}</td>
                  <td className="num">{fmtNumber(r.totalDeductions, '1.2-2')}</td>
                  <td className="num">{fmtNumber(r.totalNet, '1.2-2')}</td>
                  <td className="num">{fmtNumber(r.totalEmployerGosi, '1.2-2')}</td>
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="No payroll runs" message="Create a run for an open period, then calculate it." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={rows.length} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />

      <UiDialog
        header="New payroll run"
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Create run" loading={saving} disabled={!newPeriod} onClick={create} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="pr-new-period">Period<span className="req">*</span></label>
            <UiSelect inputId="pr-new-period" options={openPeriods} optionLabel="name" optionValue="id" value={newPeriod} onChange={setNewPeriod} ariaLabel="Period" placeholder="Select period" />
          </div>
          <div className="field">
            <label htmlFor="pr-new-ou">Operating unit</label>
            <UiSelect inputId="pr-new-ou" options={ous} optionLabel="name" optionValue="id" value={newOu} onChange={setNewOu} showClear ariaLabel="Operating unit" placeholder="All operating units" />
            <small className="hint">Leave empty to pay every employee in one run.</small>
          </div>
        </div>
        {error && <p className="error" role="alert">{error}</p>}
      </UiDialog>
    </>
  );
}
