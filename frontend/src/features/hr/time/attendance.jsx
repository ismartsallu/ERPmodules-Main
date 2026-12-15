import { useCallback, useEffect, useMemo, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiTag, humanize, useToast } from '@/components/ui';
import { hm, monthEnd, monthStart, riyadhTime, statusSeverity } from './hr-time-util';

const LETTER = { Present: 'P', Absent: 'A', Leave: 'L', Off: '–', Incomplete: '?' };

function dateRange(fromStr, toStr) {
  const out = [];
  if (!fromStr || !toStr || fromStr > toStr) return out;
  const cur = new Date(`${fromStr}T00:00:00Z`);
  const end = new Date(`${toStr}T00:00:00Z`);
  while (cur <= end && out.length < 63) {
    out.push(cur.toISOString().slice(0, 10));
    cur.setUTCDate(cur.getUTCDate() + 1);
  }
  return out;
}

const STYLES = `
.att-grid-wrap { overflow-x: auto; }
.att-cell { border: 0; border-radius: var(--radius-xs); width: 1.75rem; height: 1.75rem; font-size: var(--fs-xs); font-weight: 600; cursor: pointer; display: inline-flex; align-items: center; justify-content: center; background: var(--surface-alt); color: var(--ink); }
.att-cell.Present { background: var(--ok-soft, #dcfce7); color: #166534; }
.att-cell.Absent { background: var(--danger-soft, #fee2e2); color: #991b1b; }
.att-cell.Leave { background: var(--info-soft, #dbeafe); color: #1e40af; }
.att-cell.Incomplete { background: var(--warn-soft, #fef3c7); color: #92400e; }
.att-cell.weekend { opacity: 0.7; }
.att-cell.late { outline: 2px solid var(--warn, #d97706); }
.att-cell.ot { box-shadow: inset 0 -3px 0 var(--brand, #2563eb); }
.att-cell.selected { ring: 2px solid var(--ink); outline: 2px solid var(--ink); }
`;

/** Processed attendance grid and day detail inspector. */
export function Attendance() {
  const toast = useToast();
  const canProcess = useAuth().can('HR.TIME');

  const [from, setFrom] = useState(() => monthStart());
  const [to, setTo] = useState(() => monthEnd());
  const [q, setQ] = useState('');
  const [data, setData] = useState(null);
  const [selected, setSelected] = useState(null);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const params = { from, to };
      if (q.trim()) params.q = q.trim();
      const res = await http.get('/api/hr/time/attendance', { params });
      setData(res);
      setSelected(null);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load attendance', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [from, to, q, toast]);

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const processAttendance = async () => {
    setBusy(true);
    try {
      const res = await http.post('/api/hr/time/attendance/process', { from, to });
      toast.add({
        severity: 'success',
        summary: `Processed ${res.processed ?? 0} days`,
        detail: res.locked ? `${res.locked} locked day(s) were skipped` : undefined,
      });
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Processing failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const dates = useMemo(() => dateRange(from, to), [from, to]);
  const dayMap = useMemo(() => {
    const map = new Map();
    for (const d of data?.days ?? []) {
      map.set(`${d.employeeId}:${d.workDate}`, d);
    }
    return map;
  }, [data]);
  const employees = data?.employees ?? [];

  return (
    <>
      <style>{STYLES}</style>
      <PageHeader title="Attendance" subtitle={`${employees.length} employees`}>
        {canProcess && (
          <UiButton icon="refresh" label="Process attendance" loading={busy} onClick={processAttendance} />
        )}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="att-from">From</label>
          <input id="att-from" className="ui-input" type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="att-to">To</label>
          <input id="att-to" className="ui-input" type="date" value={to} onChange={(e) => setTo(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="att-q">Search</label>
          <input
            id="att-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            onKeyDown={(e) => e.key === 'Enter' && load()}
            placeholder="Number or name"
            aria-label="Search employees"
          />
        </div>
        <UiButton label="Show" icon="search" severity="secondary" outlined loading={loading} onClick={load} />
      </section>

      <div className="surface-card att-grid-wrap">
        {employees.length ? (
          <table className="ui-table">
            <thead>
              <tr>
                <th>Employee</th>
                {dates.map((d) => (
                  <th key={d} className="num" title={d}>
                    {d.slice(8, 10)}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {employees.map((emp) => (
                <tr key={emp.id}>
                  <td>
                    <b>{emp.employeeNumber}</b> {emp.fullName}
                  </td>
                  {dates.map((dt) => {
                    const cell = dayMap.get(`${emp.id}:${dt}`);
                    const dow = new Date(`${dt}T00:00:00Z`).getUTCDay();
                    const weekend = dow === 5 || dow === 6;
                    const status = cell?.status ?? (weekend ? 'Off' : 'None');
                    const cls = [
                      'att-cell',
                      status,
                      weekend ? 'weekend' : '',
                      cell?.lateMinutes > 0 ? 'late' : '',
                      cell?.overtimeMinutes > 0 ? 'ot' : '',
                      selected && selected.employeeId === emp.id && selected.workDate === dt ? 'selected' : '',
                    ]
                      .filter(Boolean)
                      .join(' ');
                    return (
                      <td key={dt} className="num">
                        <button
                          type="button"
                          className={cls}
                          title={`${emp.fullName} · ${dt} · ${status}`}
                          onClick={() => setSelected(cell ?? { employeeId: emp.id, employeeNumber: emp.employeeNumber, employeeName: emp.fullName, workDate: dt, status })}
                        >
                          {LETTER[status] ?? '·'}
                        </button>
                      </td>
                    );
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        ) : (
          <EmptyState title="No attendance records" message="Choose a date range and process attendance." />
        )}
      </div>

      {selected && (
        <section className="surface-card mt-4" aria-label="Day detail">
          <div className="flex items-center justify-between mb-3">
            <h3 className="card-title">
              Day detail — {selected.employeeNumber ? `${selected.employeeNumber} ${selected.employeeName} · ` : ''}
              {selected.workDate}
            </h3>
            <div className="flex items-center gap-2">
              <UiTag value={selected.status} severity={statusSeverity(selected.status)} />
              {selected.locked && <UiTag value="Locked by payroll" severity="secondary" />}
            </div>
          </div>
          <div className="form-grid cols-3">
            <div>
              <span className="text-muted">Day type</span>
              <br />
              {humanize(selected.dayType) || '–'}
            </div>
            <div>
              <span className="text-muted">In / out</span>
              <br />
              {riyadhTime(selected.firstIn)} – {riyadhTime(selected.lastOut)}
            </div>
            <div>
              <span className="text-muted">Worked / Late / Early out</span>
              <br />
              {hm(selected.workedMinutes)} / {hm(selected.lateMinutes)} / {hm(selected.earlyOutMinutes)}
            </div>
            <div>
              <span className="text-muted">Overtime</span>
              <br />
              {hm(selected.overtimeMinutes)}
              {selected.overtimeApproval ? ` (${selected.overtimeApproval}${selected.approvedOvertimeMinutes ? `: ${hm(selected.approvedOvertimeMinutes)}` : ''})` : ''}
            </div>
            <div>
              <span className="text-muted">Night differential</span>
              <br />
              {hm(selected.shiftDifferentialMinutes)}
            </div>
          </div>
        </section>
      )}
    </>
  );
}
