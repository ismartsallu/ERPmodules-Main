import { useCallback, useEffect, useMemo, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiDialog, UiMessage, UiNumber, UiSelect, UiTab, UiTableWrap, UiTabs, UiTag, useToast } from '@/components/ui';
import { DAYS, loadEmployees } from './hr-time-util';

const blankShift = () => ({
  code: '',
  name: '',
  startTime: '08:00',
  endTime: '17:00',
  breakMinutes: 60,
  graceMinutes: 15,
  differentialPercent: 0,
  isActive: true,
});

/** Shift definitions (cross-midnight allowed) and effective-dated employee assignments. */
export function Shifts() {
  const toast = useToast();
  const canEdit = useAuth().can('HR.TIME');

  const [tab, setTab] = useState('shifts');
  const [shifts, setShifts] = useState([]);
  const [assignments, setAssignments] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [dlgError, setDlgError] = useState('');

  const [shiftOpen, setShiftOpen] = useState(false);
  const [editId, setEditId] = useState(null);
  const [form, setForm] = useState(blankShift);
  const [off, setOff] = useState([false, false, false, false, false, true, true]);

  const [assignOpen, setAssignOpen] = useState(false);
  const [aForm, setAForm] = useState({ employeeId: null, shiftId: null, effectiveFrom: '', effectiveTo: '' });

  const activeShifts = useMemo(() => shifts.filter((s) => s.isActive), [shifts]);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [s, a] = await Promise.all([http.get('/api/hr/time/shifts'), http.get('/api/hr/time/assignments')]);
      setShifts(s);
      setAssignments(a);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load shifts', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    load();
    loadEmployees().then(setEmployees).catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const crosses = (s) => s.endTime <= s.startTime;
  const offText = (s) => (s.weeklyOffDays ?? []).map((d) => DAYS[d]).join(', ') || 'none';

  const openShift = (s) => {
    setEditId(s?.id ?? null);
    setDlgError('');
    setForm(
      s
        ? {
            code: s.code,
            name: s.name,
            startTime: s.startTime.slice(0, 5),
            endTime: s.endTime.slice(0, 5),
            breakMinutes: s.breakMinutes,
            graceMinutes: s.graceMinutes,
            differentialPercent: s.differentialPercent,
            isActive: s.isActive,
          }
        : blankShift(),
    );
    setOff(DAYS.map((_, i) => (s ? s.weeklyOffDays.includes(i) : i >= 5)));
    setShiftOpen(true);
  };

  const saveShift = async () => {
    setBusy(true);
    setDlgError('');
    const t = (v) => (v.length === 5 ? `${v}:00` : v);
    const body = {
      ...form,
      startTime: t(form.startTime),
      endTime: t(form.endTime),
      weeklyOffDays: off.flatMap((x, i) => (x ? [i] : [])),
    };
    try {
      if (editId) await http.put(`/api/hr/time/shifts/${editId}`, body);
      else await http.post('/api/hr/time/shifts', body);
      setShiftOpen(false);
      toast.add({ severity: 'success', summary: 'Shift saved' });
      await load();
    } catch (e) {
      setDlgError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const openAssign = () => {
    setDlgError('');
    setAForm({ employeeId: null, shiftId: null, effectiveFrom: '', effectiveTo: '' });
    setAssignOpen(true);
  };

  const saveAssign = async () => {
    setBusy(true);
    setDlgError('');
    try {
      await http.post('/api/hr/time/assignments', { ...aForm, effectiveTo: aForm.effectiveTo || null });
      setAssignOpen(false);
      toast.add({ severity: 'success', summary: 'Shift assigned' });
      await load();
    } catch (e) {
      setDlgError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const removeAssign = async (a) => {
    try {
      await http.delete(`/api/hr/time/assignments/${a.id}`);
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not remove', detail: errorText(e) });
    }
  };

  return (
    <>
      <PageHeader title="Shifts" subtitle="Working hours, weekly off days and employee assignments" />
      <UiTabs value={tab} onValueChange={setTab}>
        <UiTab value="shifts" label="Shifts">
          {canEdit && (
            <div className="mb-3">
              <UiButton icon="plus" label="New shift" onClick={() => openShift()} />
            </div>
          )}
          <UiTableWrap loading={loading}>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Code</th>
                  <th>Name</th>
                  <th>Hours</th>
                  <th className="num">Break (min)</th>
                  <th className="num">Grace (min)</th>
                  <th>Off days</th>
                  <th className="num">Differential %</th>
                  <th>Status</th>
                  <th className="actions" />
                </tr>
              </thead>
              <tbody>
                {shifts.length ? (
                  shifts.map((s) => (
                    <tr key={s.id}>
                      <td><b>{s.code}</b></td>
                      <td>{s.name}</td>
                      <td>
                        {s.startTime.slice(0, 5)} – {s.endTime.slice(0, 5)} {crosses(s) && <UiTag value="Overnight" severity="info" />}
                      </td>
                      <td className="num">{s.breakMinutes}</td>
                      <td className="num">{s.graceMinutes}</td>
                      <td>{offText(s)}</td>
                      <td className="num">{s.differentialPercent}</td>
                      <td><UiTag value={s.isActive ? 'Active' : 'Inactive'} severity={s.isActive ? 'success' : 'secondary'} /></td>
                      <td className="actions">{canEdit && <UiButton icon="pencil" text ariaLabel="Edit shift" onClick={() => openShift(s)} />}</td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={9}>
                      <EmptyState title="No shifts" message="Create a day shift to get started." />
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </UiTab>
        <UiTab value="assign" label="Assignments">
          {canEdit && (
            <div className="mb-3">
              <UiButton icon="plus" label="Assign shift" onClick={openAssign} />
            </div>
          )}
          <UiTableWrap loading={loading}>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Employee</th>
                  <th>Shift</th>
                  <th>From</th>
                  <th>To</th>
                  <th className="actions" />
                </tr>
              </thead>
              <tbody>
                {assignments.length ? (
                  assignments.map((a) => (
                    <tr key={a.id}>
                      <td><b>{a.employeeNumber}</b> {a.employeeName}</td>
                      <td>{a.shiftCode} · {a.shiftName}</td>
                      <td>{a.effectiveFrom}</td>
                      <td>{a.effectiveTo ?? 'open'}</td>
                      <td className="actions">{canEdit && <UiButton icon="trash" text severity="danger" ariaLabel="Remove assignment" onClick={() => removeAssign(a)} />}</td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={5}>
                      <EmptyState title="No assignments" message="Employees without an assignment use the first active shift." />
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </UiTab>
      </UiTabs>

      <UiDialog
        header={editId ? 'Edit shift' : 'New shift'}
        visible={shiftOpen}
        onVisibleChange={setShiftOpen}
        width="min(36rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setShiftOpen(false)} />
            <UiButton label="Save" loading={busy} onClick={saveShift} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field">
            <label htmlFor="sh-code">Code<span className="req">*</span></label>
            <input id="sh-code" className="ui-input" maxLength={30} value={form.code} onChange={(e) => setForm((f) => ({ ...f, code: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="sh-name">Name<span className="req">*</span></label>
            <input id="sh-name" className="ui-input" maxLength={100} value={form.name} onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="sh-start">Start time<span className="req">*</span></label>
            <input id="sh-start" className="ui-input" type="time" value={form.startTime} onChange={(e) => setForm((f) => ({ ...f, startTime: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="sh-end">End time<span className="req">*</span></label>
            <input id="sh-end" className="ui-input" type="time" value={form.endTime} onChange={(e) => setForm((f) => ({ ...f, endTime: e.target.value }))} />
            <small className="hint">An end before the start crosses midnight.</small>
          </div>
          <div className="field">
            <label htmlFor="sh-break">Break (minutes)</label>
            <UiNumber inputId="sh-break" value={form.breakMinutes} onChange={(v) => setForm((f) => ({ ...f, breakMinutes: v ?? 0 }))} min={0} max={600} ariaLabel="Break minutes" />
          </div>
          <div className="field">
            <label htmlFor="sh-grace">Grace (minutes)</label>
            <UiNumber inputId="sh-grace" value={form.graceMinutes} onChange={(v) => setForm((f) => ({ ...f, graceMinutes: v ?? 0 }))} min={0} max={120} ariaLabel="Grace minutes" />
          </div>
          <div className="field">
            <label htmlFor="sh-diff">Differential %</label>
            <UiNumber inputId="sh-diff" value={form.differentialPercent} onChange={(v) => setForm((f) => ({ ...f, differentialPercent: v ?? 0 }))} min={0} max={200} maxFractionDigits={2} ariaLabel="Differential percent" />
          </div>
          <div className="field check">
            <UiCheckbox inputId="sh-act" binary checked={form.isActive} onChange={(v) => setForm((f) => ({ ...f, isActive: v }))} />
            <label htmlFor="sh-act">Active</label>
          </div>
          <div className="form-section">Weekly off days</div>
          {DAYS.map((d, i) => (
            <div key={d} className="field check">
              <UiCheckbox
                inputId={`sh-off-${i}`}
                binary
                checked={off[i]}
                onChange={(v) => setOff((o) => o.map((x, n) => (n === i ? v : x)))}
              />
              <label htmlFor={`sh-off-${i}`}>{d}</label>
            </div>
          ))}
        </div>
        {dlgError && <UiMessage severity="error">{dlgError}</UiMessage>}
      </UiDialog>

      <UiDialog
        header="Assign shift"
        visible={assignOpen}
        onVisibleChange={setAssignOpen}
        width="min(32rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setAssignOpen(false)} />
            <UiButton label="Save" loading={busy} onClick={saveAssign} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="as-emp">Employee<span className="req">*</span></label>
            <UiSelect inputId="as-emp" options={employees} optionLabel="label" optionValue="id" filter value={aForm.employeeId} onChange={(v) => setAForm((f) => ({ ...f, employeeId: v }))} ariaLabel="Employee" />
          </div>
          <div className="field">
            <label htmlFor="as-shift">Shift<span className="req">*</span></label>
            <UiSelect inputId="as-shift" options={activeShifts} optionLabel="name" optionValue="id" value={aForm.shiftId} onChange={(v) => setAForm((f) => ({ ...f, shiftId: v }))} ariaLabel="Shift" />
          </div>
          <div className="field">
            <label htmlFor="as-from">Effective from<span className="req">*</span></label>
            <input id="as-from" className="ui-input" type="date" value={aForm.effectiveFrom} onChange={(e) => setAForm((f) => ({ ...f, effectiveFrom: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="as-to">Effective to</label>
            <input id="as-to" className="ui-input" type="date" value={aForm.effectiveTo} onChange={(e) => setAForm((f) => ({ ...f, effectiveTo: e.target.value }))} />
            <small className="hint">Leave empty for open-ended. Periods may not overlap.</small>
          </div>
        </div>
        {dlgError && <UiMessage severity="error">{dlgError}</UiMessage>}
      </UiDialog>
    </>
  );
}
