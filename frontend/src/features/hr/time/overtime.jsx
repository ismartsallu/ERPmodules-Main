import { useCallback, useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTableWrap, UiTag, label as fmtLabel, useToast } from '@/components/ui';
import { hm, riyadhTime, statusSeverity } from './hr-time-util';

const STATUSES = ['Pending', 'Approved', 'Rejected'];

/** Overtime approval queue: HR sees everyone in scope, supervisors see their direct reports. */
export function Overtime() {
  const toast = useToast();
  const [status, setStatus] = useState('Pending');
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [dlgError, setDlgError] = useState('');
  const [partialOpen, setPartialOpen] = useState(false);
  const [partial, setPartial] = useState(null);
  const [minutes, setMinutes] = useState(1);

  const load = useCallback(async (st = status) => {
    setLoading(true);
    try {
      setRows(await http.get('/api/hr/time/overtime', { params: { status: st } }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load overtime', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [status, toast]);

  useEffect(() => {
    load(status);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const decide = async (r, approve, mins) => {
    try {
      await http.post(`/api/hr/time/overtime/${r.id}/${approve ? 'approve' : 'reject'}`, approve ? { minutes: mins ?? null } : {});
      toast.add({ severity: 'success', summary: approve ? 'Overtime approved' : 'Overtime rejected' });
      await load(status);
      return true;
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not save decision', detail: errorText(e) });
      return false;
    }
  };

  const openPartial = (r) => {
    setPartial(r);
    setMinutes(Math.max(1, Math.floor(r.overtimeMinutes / 2)));
    setDlgError('');
    setPartialOpen(true);
  };

  const approvePartial = async () => {
    if (partial && (await decide(partial, true, minutes))) setPartialOpen(false);
  };

  return (
    <>
      <PageHeader title="Overtime approval" subtitle={`${rows.length} days`} />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="ot-st">Status</label>
          <UiSelect
            inputId="ot-st"
            options={STATUSES}
            value={status}
            onChange={(v) => {
              setStatus(v);
              load(v);
            }}
            ariaLabel="Status"
          />
        </div>
        <UiButton label="Refresh" icon="refresh" severity="secondary" outlined onClick={() => load(status)} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Employee</th>
              <th>Date</th>
              <th>Day type</th>
              <th>In / out</th>
              <th className="num">Worked</th>
              <th className="num">Overtime</th>
              <th>Decision</th>
              <th className="num">Approved</th>
              <th className="actions" />
            </tr>
          </thead>
          <tbody>
            {rows.length ? (
              rows.map((r) => (
                <tr key={r.id}>
                  <td><b>{r.employeeNumber}</b> {r.employeeName}</td>
                  <td>{r.workDate}</td>
                  <td>{fmtLabel(r.dayType)}</td>
                  <td>{riyadhTime(r.firstIn)} – {riyadhTime(r.lastOut)}</td>
                  <td className="num">{hm(r.workedMinutes)}</td>
                  <td className="num">{hm(r.overtimeMinutes)}</td>
                  <td>
                    <UiTag value={r.overtimeApproval} severity={statusSeverity(r.overtimeApproval)} />
                    {r.locked && <UiTag value="Locked" severity="secondary" />}
                  </td>
                  <td className="num">{hm(r.approvedOvertimeMinutes)}</td>
                  <td className="actions">
                    {!r.locked && (
                      <>
                        <UiButton icon="check" label="Approve" text onClick={() => decide(r, true)} />
                        <UiButton icon="pencil" label="Partial" text onClick={() => openPartial(r)} />
                        <UiButton icon="times" label="Reject" text severity="danger" onClick={() => decide(r, false)} />
                      </>
                    )}
                  </td>
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="Nothing to review" message="No overtime days with this status." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header="Approve part of the overtime"
        visible={partialOpen}
        onVisibleChange={setPartialOpen}
        width="min(26rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setPartialOpen(false)} />
            <UiButton label="Approve" onClick={approvePartial} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="ot-min">Minutes to approve (max {partial?.overtimeMinutes})</label>
            <UiNumber inputId="ot-min" value={minutes} onChange={(v) => setMinutes(v ?? 1)} min={1} max={partial?.overtimeMinutes ?? 1} ariaLabel="Minutes to approve" />
          </div>
        </div>
        {dlgError && <UiMessage severity="error">{dlgError}</UiMessage>}
      </UiDialog>
    </>
  );
}
