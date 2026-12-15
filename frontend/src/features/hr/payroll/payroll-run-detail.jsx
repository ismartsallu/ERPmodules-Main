import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { JournalRef } from '@/features/gl/journals/journal-ref';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { EmptyState, PageHeader, StatCard, UiButton, UiCheckbox, UiDialog, UiMessage, UiPaginator, UiTableWrap, UiTag, fmtNumber, label as fmtLabel, paginate, useToast } from '@/components/ui';
import { blobErrorText, resultSeverity, runSeverity, saveBlob, today } from './payroll-common';

const pad = (m) => (m < 10 ? '0' : '') + m;

/** Payroll run workbench: totals, per-employee results with warnings, and the calculate / approve / post / pay actions. */
export function PayrollRunDetail() {
  const toast = useToast();
  const navigate = useNavigate();
  const auth = useAuth();
  const { id } = useParams();

  const [r, setR] = useState(null);
  const [approval, setApproval] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [dialog, setDialog] = useState(false);
  const [act, setAct] = useState('submit');
  const [emergency, setEmergency] = useState(false);
  const [reason, setReason] = useState('');
  const [date, setDate] = useState(() => today());
  const [problemsOnly, setProblemsOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(25);

  const pending = r?.status === 'Calculated' && approval === 'Pending';
  const filtered = useMemo(() => (r?.results ?? []).filter((e) => !problemsOnly || e.status !== 'Ok'), [r, problemsOnly]);
  const pageRows = useMemo(() => paginate(filtered, page, pageSize), [filtered, page, pageSize]);

  const dlg = {
    cancel: {
      header: 'Cancel run',
      label: 'Cancel run',
      message: 'The results are discarded and the attendance days, one-off entries and loan installments the run consumed are released.',
    },
    submit: {
      header: 'Submit for approval',
      label: 'Submit',
      message: `Submit ${r?.number} for approval? The total net pay is ${r?.totalNet.toFixed(2)}.`,
    },
    post: {
      header: 'Post to GL',
      label: 'Post',
      message: 'Creates the payroll accrual journal (expenses by cost centre, deductions, payroll payable, GOSI and EOSB).',
    },
    pay: {
      header: 'Mark paid',
      label: 'Mark paid',
      message: 'Records the salary payment from the payroll bank account and closes the period when all its runs are paid.',
    },
  }[act];

  const load = useCallback(async () => {
    try {
      const x = await http.get(`/api/payroll/runs/${id}`);
      setR(x);
      breadcrumbService.setDetail(x.number);
      setApproval(null);
      if (x.workflowInstanceId && x.status === 'Calculated') {
        http.get(`/api/workflow/instances/${x.workflowInstanceId}`)
          .then((i) => setApproval(i.status))
          .catch(() => {});
      }
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load the run', detail: errorText(e) });
    }
  }, [id, toast]);

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  const calculate = async () => {
    setBusy(true);
    try {
      await http.post(`/api/payroll/runs/${id}/calculate`, {});
      await load();
      toast.add({ severity: 'success', summary: 'Run calculated' });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Calculation failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const ask = (a) => {
    setAct(a);
    setError('');
    setEmergency(false);
    setReason('');
    setDate(today());
    setDialog(true);
  };

  const runAction = async () => {
    setBusy(true);
    setError('');
    const body =
      act === 'submit'
        ? { emergency, reason: emergency ? reason : null }
        : act === 'post'
          ? { accountingDate: date || null }
          : act === 'pay'
            ? { paidOn: date || null }
            : {};
    try {
      await http.post(`/api/payroll/runs/${id}/${act}`, body);
      setDialog(false);
      await load();
      toast.add({ severity: 'success', summary: `${dlg.header} done` });
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const emailSlips = async () => {
    setBusy(true);
    try {
      const res = await http.post(`/api/payroll/runs/${id}/email-payslips`, {});
      toast.add({
        severity: res.sent ? 'success' : 'warn',
        summary: `${res.sent} payslip(s) emailed, ${res.skipped} skipped`,
        detail: res.reason ?? undefined,
      });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not email payslips', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const slip = async (e) => {
    try {
      saveBlob(await http.get(`/api/payroll/payslips/${e.id}/pdf`, { responseType: 'blob' }), `Payslip-${e.employeeNumber}.pdf`);
    } catch (err) {
      toast.add({ severity: 'error', summary: 'Could not create the payslip', detail: await blobErrorText(err) });
    }
  };

  return (
    <>
      <style>{'tr.clickable { cursor: pointer }'}</style>
      <PageHeader title={`Payroll run ${r?.number ?? ''}`} subtitle={r ? `${r.year}-${pad(r.month)} · ${r.operatingUnit}` : ''}>
        {r && (
          <>
            <UiTag value={r.status} severity={runSeverity(r.status)} />
            {pending && <UiTag value="Awaiting approval" severity="info" />}
          </>
        )}
      </PageHeader>

      {r && (
        <>
          {(approval === 'Rejected' || approval === 'Returned') && (
            <UiMessage severity="warn">The last approval was {approval.toLowerCase()}. Fix the issues, recalculate and submit again.</UiMessage>
          )}
          {r.errors > 0 ? (
            <UiMessage severity="error">{r.errors} employee(s) have errors. Errors block approval: fix them (salary, bank account, components) and recalculate.</UiMessage>
          ) : r.warnings > 0 ? (
            <UiMessage severity="warn">{r.warnings} employee(s) have warnings. Review them before approval.</UiMessage>
          ) : null}

          <div className="kpis">
            <StatCard label="Employees" icon="users" value={r.employeeCount} />
            <StatCard label="Earnings" icon="wallet" value={fmtNumber(r.totalEarnings, '1.2-2')} />
            <StatCard label="Deductions" icon="wallet" value={fmtNumber(r.totalDeductions, '1.2-2')} />
            <StatCard label="Net pay" icon="wallet" value={fmtNumber(r.totalNet, '1.2-2')} />
            <StatCard label="Employer GOSI" icon="wallet" value={fmtNumber(r.totalEmployerGosi, '1.2-2')} />
            <StatCard label="EOSB accrual" icon="wallet" value={fmtNumber(r.totalEosbAccrual, '1.2-2')} />
          </div>

          <div className="toolbar" aria-label="Run actions">
            {auth.can('PAY.RUN') && (r.status === 'Draft' || r.status === 'Calculated') && !pending && (
              <>
                <UiButton icon="refresh" label={r.status === 'Draft' ? 'Calculate' : 'Recalculate'} loading={busy} onClick={calculate} />
                <UiButton label="Cancel run" severity="danger" outlined onClick={() => ask('cancel')} />
              </>
            )}
            {auth.can('PAY.APPROVE') && (
              <>
                {r.status === 'Calculated' && !pending && (
                  <UiButton icon="check-circle" label="Submit for approval" severity="success" disabled={r.errors > 0 || r.employeeCount === 0} onClick={() => ask('submit')} />
                )}
                {r.status === 'Approved' && <UiButton icon="check-circle" label="Post to GL" onClick={() => ask('post')} />}
                {r.status === 'Posted' && <UiButton icon="check-circle" label="Mark paid" onClick={() => ask('pay')} />}
              </>
            )}
            {auth.can('PAY.PAYSLIP') && (r.status === 'Posted' || r.status === 'Paid') && (
              <UiButton icon="envelope" label="Email payslips" severity="secondary" outlined loading={busy} onClick={emailSlips} />
            )}
            {r.journalId && <span className="hint">Accrual journal <JournalRef id={r.journalId} /></span>}
            {r.paidOn && <span className="hint">Paid on {r.paidOn}</span>}
          </div>

          <section className="toolbar" aria-label="Result filters">
            <div className="field check">
              <UiCheckbox
                inputId="rd-prob"
                checked={problemsOnly}
                onChange={(v) => {
                  setProblemsOnly(v);
                  setPage(0);
                }}
                binary
              />
              <label htmlFor="rd-prob">Only results with errors or warnings</label>
            </div>
          </section>

          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Employee</th>
                  <th>Department</th>
                  <th>Cost centre</th>
                  <th>Method</th>
                  <th className="num">Days</th>
                  <th className="num">Unpaid</th>
                  <th className="num">Earnings</th>
                  <th className="num">Deductions</th>
                  <th className="num">Net</th>
                  <th>Status</th>
                  <th className="actions" />
                </tr>
              </thead>
              <tbody>
                {pageRows.length ? (
                  pageRows.map((e) => (
                    <tr
                      key={e.id}
                      className="clickable"
                      tabIndex={0}
                      onClick={() => navigate(`/payroll/runs/${id}/results/${e.id}`)}
                      onKeyDown={(ev) => ev.key === 'Enter' && navigate(`/payroll/runs/${id}/results/${e.id}`)}
                    >
                      <td>
                        <b>{e.employeeNumber}</b> {e.employeeName}
                        {e.message && <div className="hint">{e.message}</div>}
                      </td>
                      <td>{e.department}</td>
                      <td>{e.costCentre}</td>
                      <td>{fmtLabel(e.payMethod)}</td>
                      <td className="num">{fmtNumber(e.paidDays, '1.0-2')} / {fmtNumber(e.calendarDays, '1.0-2')}</td>
                      <td className="num">{fmtNumber(e.unpaidDays, '1.0-2')}</td>
                      <td className="num">{fmtNumber(e.earnings, '1.2-2')}</td>
                      <td className="num">{fmtNumber(e.deductions, '1.2-2')}</td>
                      <td className="num"><b>{fmtNumber(e.net, '1.2-2')}</b></td>
                      <td><UiTag value={e.status} severity={resultSeverity(e.status)} /></td>
                      <td className="actions" onClick={(ev) => ev.stopPropagation()}>
                        <UiButton icon="file-pdf" text severity="secondary" ariaLabel="Payslip PDF" onClick={() => slip(e)} />
                      </td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={11}>
                      <EmptyState title="No results" message="Calculate the run to see one result per employee." />
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </UiTableWrap>
          <UiPaginator total={filtered.length} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />
        </>
      )}

      <UiDialog
        header={dlg.header}
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Back" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label={dlg.label} severity={act === 'cancel' ? 'danger' : 'primary'} loading={busy} onClick={runAction} />
          </>
        }
      >
        <p>{dlg.message}</p>
        {act === 'submit' && auth.can('WF.EMERGENCY') && (
          <div className="form-grid cols-1">
            <div className="field check">
              <UiCheckbox inputId="rd-emerg" checked={emergency} onChange={setEmergency} binary />
              <label htmlFor="rd-emerg">Emergency: bypass the approval chain</label>
            </div>
            {emergency && (
              <div className="field">
                <label htmlFor="rd-reason">Reason<span className="req">*</span></label>
                <input id="rd-reason" className="ui-input" value={reason} onChange={(e) => setReason(e.target.value)} maxLength={500} />
              </div>
            )}
          </div>
        )}
        {act === 'post' && (
          <div className="form-grid cols-1">
            <div className="field">
              <label htmlFor="rd-adate">Accounting date</label>
              <input id="rd-adate" className="ui-input" type="date" value={date} onChange={(e) => setDate(e.target.value)} />
            </div>
          </div>
        )}
        {act === 'pay' && (
          <div className="form-grid cols-1">
            <div className="field">
              <label htmlFor="rd-pdate">Payment date</label>
              <input id="rd-pdate" className="ui-input" type="date" value={date} onChange={(e) => setDate(e.target.value)} />
            </div>
          </div>
        )}
        {error && <p className="error" role="alert">{error}</p>}
      </UiDialog>
    </>
  );
}
