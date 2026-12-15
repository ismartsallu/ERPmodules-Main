import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { PageHeader, StatCard, UiTableWrap, fmtNumber, useToast } from '@/components/ui';
import { selfServiceApi } from './self-service.api';

const pad = n => String(n).padStart(2, '0');

/** My dashboard: leave balances, last payslip net, open tasks. */
export function SsDashboard() {
  const toast = useToast();
  const [balances, setBalances] = useState([]);
  const [payslips, setPayslips] = useState([]);
  const [tasks, setTasks] = useState([]);
  const [loading, setLoading] = useState(true);

  const last = [...payslips].sort((a, b) => b.year * 100 + b.month - (a.year * 100 + a.month))[0] ?? null;
  const annual = balances.find(b => /annual/i.test(b.name) || /annual/i.test(b.code ?? ''))?.balance ?? 0;

  useEffect(() => {
    const run = async (p, set, what) => {
      try {
        set(await p);
      } catch (e) {
        toast.add({ severity: 'error', summary: `Could not load ${what}`, detail: errorText(e) });
      }
    };
    Promise.all([
      run(selfServiceApi.balances(), setBalances, 'leave balances'),
      run(selfServiceApi.payslips(), setPayslips, 'payslips'),
      run(selfServiceApi.profile(), v => setTasks(v.tasks ?? []), 'tasks'),
    ]).finally(() => setLoading(false));
  }, [toast]);

  return (
    <>
      <PageHeader title="My Portal" subtitle="Your leave, payslips, attendance and tasks" />
      <div className="kpis">
        <StatCard
          label="Last payslip (net)"
          icon="wallet"
          value={last ? fmtNumber(last.net, '1.2-2') : '–'}
          hint={last ? `${last.year}-${pad(last.month)}` : 'No payslip yet'}
        />
        <StatCard label="Annual leave balance" icon="calendar" value={fmtNumber(annual, '1.0-2') ?? '–'} hint="days" />
        <StatCard label="Open tasks" icon="check-square" value={tasks.length} hint="waiting for you" />
      </div>
      <div className="surface-card">
        <h3 className="card-title">Leave balances</h3>
        <UiTableWrap loading={loading}>
          <table className="ui-table">
            <thead>
              <tr>
                <th>Leave type</th>
                <th className="num">Balance (days)</th>
              </tr>
            </thead>
            <tbody>
              {balances.map(b => (
                <tr key={b.leaveTypeId}>
                  <td>{b.name}</td>
                  <td className="num">{fmtNumber(b.balance, '1.0-2')}</td>
                </tr>
              ))}
              {!balances.length && !loading && (
                <tr>
                  <td colSpan={2} className="text-muted">
                    No leave balances.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </UiTableWrap>
        <p className="mt-3">
          <Link to="/self-service/leave">Request leave</Link> · <Link to="/self-service/payslips">My payslips</Link> ·{' '}
          <Link to="/self-service/attendance">Clock in / out</Link>
        </p>
      </div>
      {tasks.length > 0 && (
        <div className="surface-card">
          <h3 className="card-title">Open tasks</h3>
          <ul>
            {tasks.map(t => (
              <li key={t.id}>
                {t.title}
                {t.dueDate && <span className="text-muted"> (due {t.dueDate})</span>}
              </li>
            ))}
          </ul>
          <Link to="/self-service/tasks">Open my tasks</Link>
        </div>
      )}
    </>
  );
}
