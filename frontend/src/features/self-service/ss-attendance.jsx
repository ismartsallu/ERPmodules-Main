import { useCallback, useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { EmptyState, PageHeader, UiButton, UiTableWrap, UiTag, label as fmtLabel, useToast } from '@/components/ui';
import { selfServiceApi } from './self-service.api';

const sev = s => (s === 'Present' ? 'success' : s === 'Absent' ? 'danger' : s === 'Leave' ? 'info' : s === 'Incomplete' ? 'warn' : 'secondary');
const time = v => (v ? new Date(v).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : '');
const hours = m => (m ? `${Math.floor(m / 60)}h ${String(m % 60).padStart(2, '0')}m` : '');

/** My attendance: month view and a clock in / out button. */
export function SsAttendance() {
  const toast = useToast();
  const [month, setMonth] = useState(() => new Date().toISOString().slice(0, 7));
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  const present = rows.filter(r => r.status === 'Present').length;

  const load = useCallback(
    async (ym = month) => {
      const [y, m] = ym.split('-').map(Number);
      const last = new Date(y, m, 0).getDate();
      setLoading(true);
      try {
        setRows(await selfServiceApi.attendance(`${ym}-01`, `${ym}-${String(last).padStart(2, '0')}`));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load attendance', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [month, toast],
  );

  useEffect(() => {
    load(month);
  }, [month, load]);

  const clock = async direction => {
    setBusy(true);
    try {
      await selfServiceApi.clock(direction);
      toast.add({ severity: 'success', summary: direction === 'In' ? 'Clocked in' : 'Clocked out' });
      await load(month);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not record the punch', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="My Attendance" subtitle="Your days, punches and worked hours">
        <UiButton label="Clock in" icon="clock" loading={busy} onClick={() => clock('In')} />
        <UiButton label="Clock out" icon="clock" severity="secondary" outlined loading={busy} onClick={() => clock('Out')} />
      </PageHeader>
      <section className="toolbar" aria-label="Month">
        <div className="field">
          <label htmlFor="at-month">Month</label>
          <input id="at-month" className="ui-input" type="month" value={month} onChange={e => setMonth(e.target.value)} />
        </div>
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Date</th>
              <th>Day</th>
              <th>Status</th>
              <th>In</th>
              <th>Out</th>
              <th>Worked</th>
              <th className="num">Late (min)</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.workDate}>
                <td>{r.workDate}</td>
                <td>{fmtLabel(r.dayType)}</td>
                <td><UiTag value={r.status} severity={sev(r.status)} /></td>
                <td>{time(r.firstIn)}</td>
                <td>{time(r.lastOut)}</td>
                <td>{hours(r.workedMinutes)}</td>
                <td className="num">{r.lateMinutes || ''}</td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No attendance" message="No attendance days for this month yet." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <p className="text-muted mt-3">{present} present day(s) this month.</p>
    </>
  );
}
