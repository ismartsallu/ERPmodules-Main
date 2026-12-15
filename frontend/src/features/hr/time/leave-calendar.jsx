import { useCallback, useEffect, useMemo, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiCheckbox, useToast } from '@/components/ui';

const STYLES = `
.cal-grid-wrap { overflow-x: auto; }
.cal-cell { display: inline-flex; align-items: center; justify-content: center; width: 1.75rem; height: 1.75rem; border-radius: var(--radius-xs); font-size: var(--fs-xs); font-weight: 600; background: var(--surface-alt); }
.cal-cell.off { opacity: 0.55; }
.cal-cell.hol { background: var(--warn-soft, #fef3c7); color: #92400e; }
.cal-cell.leave { background: var(--ok-soft, #dcfce7); color: #166534; }
.cal-cell.leave.Submitted { background: var(--info-soft, #dbeafe); color: #1e40af; border: 1px dashed #2563eb; }
`;

/** Monthly leave calendar across the team or department. */
export function LeaveCalendar() {
  const toast = useToast();
  const [month, setMonth] = useState(() => new Date().toISOString().slice(0, 7));
  const [team, setTeam] = useState(false);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(async (m = month, t = team) => {
    setLoading(true);
    try {
      setData(await http.get('/api/hr/leave/calendar', { params: { month: m, team: String(t) } }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load leave calendar', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [month, team, toast]);

  useEffect(() => {
    load(month, team);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const dates = useMemo(() => {
    if (!data?.from || !data?.to) return [];
    const out = [];
    const cur = new Date(`${data.from}T00:00:00Z`);
    const end = new Date(`${data.to}T00:00:00Z`);
    while (cur <= end && out.length < 35) {
      out.push(cur.toISOString().slice(0, 10));
      cur.setUTCDate(cur.getUTCDate() + 1);
    }
    return out;
  }, [data]);

  const holidayMap = useMemo(() => new Map((data?.holidays ?? []).map((h) => [h.date, h.name])), [data]);
  const employees = data?.employees ?? [];
  const requests = data?.requests ?? [];

  const leaveOn = (empId, dt) =>
    requests.find((r) => r.employeeId === empId && dt >= r.startDate && dt <= r.endDate);

  return (
    <>
      <style>{STYLES}</style>
      <PageHeader title="Leave calendar" subtitle={`${employees.length} employees · ${month}`} />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="lc-month">Month</label>
          <input id="lc-month" className="ui-input" type="month" value={month} onChange={(e) => setMonth(e.target.value)} />
        </div>
        <div className="field check">
          <UiCheckbox inputId="lc-team" binary checked={team} onChange={setTeam} />
          <label htmlFor="lc-team">My team only</label>
        </div>
        <UiButton label="Refresh" icon="refresh" severity="secondary" outlined loading={loading} onClick={() => load(month, team)} />
      </section>

      <div className="surface-card cal-grid-wrap">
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
                    const req = leaveOn(emp.id, dt);
                    const hol = holidayMap.get(dt);
                    const dow = new Date(`${dt}T00:00:00Z`).getUTCDay();
                    const off = dow === 5 || dow === 6;
                    const cls = [
                      'cal-cell',
                      off ? 'off' : '',
                      hol ? 'hol' : '',
                      req ? `leave ${req.status}` : '',
                    ]
                      .filter(Boolean)
                      .join(' ');
                    const title = req
                      ? `${req.leaveTypeName} (${req.number}, ${req.status})`
                      : hol
                        ? hol
                        : dt;
                    return (
                      <td key={dt} className="num">
                        <span className={cls} title={title}>
                          {req ? (req.leaveTypeCode ?? '').slice(0, 2) : hol ? 'H' : off ? '–' : ''}
                        </span>
                      </td>
                    );
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        ) : (
          <EmptyState title="No employees" message="No leave calendar entries found for this month." />
        )}
      </div>
    </>
  );
}
