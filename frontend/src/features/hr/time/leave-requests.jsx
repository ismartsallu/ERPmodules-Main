import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiSelect, UiTableWrap, UiTag, label as fmtLabel, useToast } from '@/components/ui';
import { statusSeverity } from './hr-time-util';

const STATUSES = ['Submitted', 'Approved', 'Rejected', 'Cancelled'];

/** All leave requests in scope with their approval trail. Approvals happen in the workflow inbox. */
export function LeaveRequests() {
  const toast = useToast();
  const navigate = useNavigate();

  const [status, setStatus] = useState('Submitted');
  const [rows, setRows] = useState([]);
  const [sel, setSel] = useState(null);
  const [steps, setSteps] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [dlg, setDlg] = useState(false);

  const load = useCallback(async (st = status) => {
    setLoading(true);
    try {
      setRows(await http.get('/api/hr/leave/requests', { params: st ? { status: st } : {} }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load requests', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [status, toast]);

  useEffect(() => {
    load(status);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const cancellable = (r) => ['Submitted', 'Approved'].includes(r.status) && r.startDate > new Date().toISOString().slice(0, 10);

  const open = async (r) => {
    setSel(r);
    setSteps([]);
    setDlg(true);
    try {
      const h = await http.get('/api/workflow/history', { params: { documentType: 'LEAVE', documentId: String(r.id) } });
      setSteps(h[0]?.steps ?? []);
    } catch {
      /* the trail is informational */
    }
  };

  const cancel = async () => {
    if (!sel) return;
    setBusy(true);
    try {
      await http.post(`/api/hr/leave/requests/${sel.id}/cancel`, {});
      toast.add({ severity: 'success', summary: 'Request cancelled' });
      setDlg(false);
      await load(status);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not cancel', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <style>{'tr.clickable { cursor: pointer }'}</style>
      <PageHeader title="Leave requests" subtitle={`${rows.length} requests`}>
        <UiButton icon="inbox" label="Approval inbox" severity="secondary" outlined onClick={() => navigate('/workflow/inbox')} />
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="lr-st">Status</label>
          <UiSelect
            inputId="lr-st"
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
        <UiButton label="Refresh" icon="refresh" severity="secondary" outlined onClick={() => load(status)} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Employee</th>
              <th>Type</th>
              <th>From</th>
              <th>To</th>
              <th className="num">Days</th>
              <th>Status</th>
              <th>Pay in advance</th>
            </tr>
          </thead>
          <tbody>
            {rows.length ? (
              rows.map((r) => (
                <tr key={r.id} className="clickable" tabIndex={0} onClick={() => open(r)} onKeyDown={(e) => e.key === 'Enter' && open(r)}>
                  <td><b>{r.number}</b></td>
                  <td>{r.employeeNumber} {r.employeeName}</td>
                  <td>{r.leaveTypeName}</td>
                  <td>{r.startDate}</td>
                  <td>{r.endDate}</td>
                  <td className="num">{r.days}</td>
                  <td><UiTag value={r.status} severity={statusSeverity(r.status)} /></td>
                  <td>{r.payInAdvance ? 'Yes' : ''}</td>
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="No leave requests" message="No requests match the filter." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={sel?.number ?? ''}
        visible={dlg}
        onVisibleChange={setDlg}
        width="min(36rem, 95vw)"
        footer={
          <>
            <UiButton label="Close" severity="secondary" text onClick={() => setDlg(false)} />
            {sel && cancellable(sel) && <UiButton label="Cancel request" severity="danger" icon="ban" loading={busy} onClick={cancel} />}
          </>
        }
      >
        {sel && (
          <>
            <div className="form-grid cols-2">
              <div><span className="text-muted">Employee</span><br />{sel.employeeNumber} {sel.employeeName}</div>
              <div><span className="text-muted">Type</span><br />{sel.leaveTypeName}</div>
              <div><span className="text-muted">Period</span><br />{sel.startDate} to {sel.endDate} ({sel.days} days)</div>
              <div><span className="text-muted">Status</span><br /><UiTag value={sel.status} severity={statusSeverity(sel.status)} /></div>
              <div className="span-all"><span className="text-muted">Reason</span><br />{sel.reason || '–'}</div>
            </div>
            <h3 className="card-title mt-4">Approval trail</h3>
            <ul>
              {steps.length ? (
                steps.map((s) => (
                  <li key={s.seq}>
                    {s.seq}. {s.approverName}: <b>{fmtLabel(s.status)}</b>
                    {s.comment ? ` (${s.comment})` : ''}
                  </li>
                ))
              ) : (
                <li className="text-muted">No approval steps recorded.</li>
              )}
            </ul>
          </>
        )}
      </UiDialog>
    </>
  );
}
