import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTableWrap, fmtNumber, useToast } from '@/components/ui';
import { iso, loadEmployees } from './hr-time-util';

/** Employee leave balances with opening/adjustment entry and monthly accrual runner. */
export function LeaveBalances() {
  const toast = useToast();
  const canEdit = useAuth().can('HR.LEAVE_ADMIN');

  const [asOf, setAsOf] = useState(() => iso(new Date()));
  const [employeeId, setEmployeeId] = useState(null);
  const [leaveTypeId, setLeaveTypeId] = useState(null);
  const [employees, setEmployees] = useState([]);
  const [types, setTypes] = useState([]);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);

  const [entryDlg, setEntryDlg] = useState(false);
  const [entryErr, setEntryErr] = useState('');
  const [entry, setEntry] = useState({ employeeId: null, leaveTypeId: null, kind: 'Opening', date: iso(new Date()), days: 0, reference: '' });

  const [acDlg, setAcDlg] = useState(false);
  const [acErr, setAcErr] = useState('');
  const [acFrom, setAcFrom] = useState('');
  const [acTo, setAcTo] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const params = { asOf };
      if (employeeId) params.employeeId = String(employeeId);
      if (leaveTypeId) params.leaveTypeId = String(leaveTypeId);
      setRows(await http.get('/api/hr/leave/balances', { params }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load balances', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [asOf, employeeId, leaveTypeId, toast]);

  useEffect(() => {
    loadEmployees().then(setEmployees).catch(() => {});
    http.get('/api/hr/leave/types')
      .then((t) => setTypes((t ?? []).filter((x) => x.isActive)))
      .catch(() => {});
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const openEntry = () => {
    setEntryErr('');
    setEntry({
      employeeId: employeeId ?? null,
      leaveTypeId: leaveTypeId ?? types[0]?.id ?? null,
      kind: 'Opening',
      date: iso(new Date()),
      days: 0,
      reference: '',
    });
    setEntryDlg(true);
  };

  const saveEntry = async () => {
    setBusy(true);
    setEntryErr('');
    try {
      await http.post('/api/hr/leave/entries', { ...entry, reference: entry.reference?.trim() || null });
      setEntryDlg(false);
      toast.add({ severity: 'success', summary: 'Leave entry posted' });
      await load();
    } catch (e) {
      setEntryErr(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const openAccrual = () => {
    const d = new Date();
    d.setUTCMonth(d.getUTCMonth() - 1);
    const prev = d.toISOString().slice(0, 7);
    setAcFrom(prev);
    setAcTo(prev);
    setAcErr('');
    setAcDlg(true);
  };

  const runAccrual = async () => {
    setBusy(true);
    setAcErr('');
    try {
      const res = await http.post('/api/hr/leave/accrual/run', { fromMonth: acFrom, toMonth: acTo });
      setAcDlg(false);
      toast.add({ severity: 'success', summary: `Created ${res.created ?? 0} accrual entries` });
      await load();
    } catch (e) {
      setAcErr(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Leave balances" subtitle={`${rows.length} balance rows`}>
        {canEdit && (
          <>
            <UiButton icon="calendar-plus" label="Run accrual" severity="secondary" outlined onClick={openAccrual} />
            <UiButton icon="plus" label="Opening / adjustment" onClick={openEntry} />
          </>
        )}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="lb-asof">As of</label>
          <input id="lb-asof" className="ui-input" type="date" value={asOf} onChange={(e) => setAsOf(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="lb-emp">Employee</label>
          <UiSelect inputId="lb-emp" options={employees} optionLabel="label" optionValue="id" filter showClear placeholder="All employees" value={employeeId} onChange={setEmployeeId} ariaLabel="Employee" />
        </div>
        <div className="field">
          <label htmlFor="lb-lt">Leave type</label>
          <UiSelect inputId="lb-lt" options={types} optionLabel="name" optionValue="id" showClear placeholder="All leave types" value={leaveTypeId} onChange={setLeaveTypeId} ariaLabel="Leave type" />
        </div>
        <UiButton label="Show" icon="search" severity="secondary" outlined onClick={load} />
      </section>

      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Employee</th>
              <th>Leave type</th>
              <th className="num">Opening</th>
              <th className="num">Accrued</th>
              <th className="num">Adjustment</th>
              <th className="num">Taken</th>
              <th className="num">Balance</th>
            </tr>
          </thead>
          <tbody>
            {rows.length ? (
              rows.map((r, i) => (
                <tr key={`${r.employeeId}-${r.leaveTypeId}-${i}`}>
                  <td><b>{r.employeeNumber}</b> {r.employeeName}</td>
                  <td>{r.leaveTypeName}</td>
                  <td className="num">{fmtNumber(r.opening, '1.2-2')}</td>
                  <td className="num">{fmtNumber(r.accrued, '1.2-2')}</td>
                  <td className="num">{fmtNumber(r.adjustment, '1.2-2')}</td>
                  <td className="num">{fmtNumber(r.taken, '1.2-2')}</td>
                  <td className="num"><b>{fmtNumber(r.balance, '1.2-2')}</b></td>
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No balances" message="No leave balances match the filter." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header="Opening balance / adjustment"
        visible={entryDlg}
        onVisibleChange={setEntryDlg}
        width="min(32rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setEntryDlg(false)} />
            <UiButton label="Post" loading={busy} onClick={saveEntry} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field span-all">
            <label htmlFor="le-emp">Employee<span className="req">*</span></label>
            <UiSelect inputId="le-emp" options={employees} optionLabel="label" optionValue="id" filter value={entry.employeeId} onChange={(v) => setEntry((x) => ({ ...x, employeeId: v }))} ariaLabel="Employee" />
          </div>
          <div className="field">
            <label htmlFor="le-lt">Leave type<span className="req">*</span></label>
            <UiSelect inputId="le-lt" options={types} optionLabel="name" optionValue="id" value={entry.leaveTypeId} onChange={(v) => setEntry((x) => ({ ...x, leaveTypeId: v }))} ariaLabel="Leave type" />
          </div>
          <div className="field">
            <label htmlFor="le-kind">Kind</label>
            <UiSelect inputId="le-kind" options={['Opening', 'Adjustment']} value={entry.kind} onChange={(v) => setEntry((x) => ({ ...x, kind: v }))} ariaLabel="Kind" />
          </div>
          <div className="field">
            <label htmlFor="le-date">Date<span className="req">*</span></label>
            <input id="le-date" className="ui-input" type="date" value={entry.date} onChange={(e) => setEntry((x) => ({ ...x, date: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="le-days">Days<span className="req">*</span></label>
            <UiNumber inputId="le-days" value={entry.days} onChange={(v) => setEntry((x) => ({ ...x, days: v ?? 0 }))} maxFractionDigits={2} ariaLabel="Days" />
          </div>
          <div className="field span-all">
            <label htmlFor="le-ref">Reference / note</label>
            <input id="le-ref" className="ui-input" maxLength={200} value={entry.reference} onChange={(e) => setEntry((x) => ({ ...x, reference: e.target.value }))} />
          </div>
        </div>
        {entryErr && <UiMessage severity="error">{entryErr}</UiMessage>}
      </UiDialog>

      <UiDialog
        header="Run monthly accrual"
        visible={acDlg}
        onVisibleChange={setAcDlg}
        width="min(28rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setAcDlg(false)} />
            <UiButton label="Run accrual" loading={busy} onClick={runAccrual} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field">
            <label htmlFor="ac-from">From month<span className="req">*</span></label>
            <input id="ac-from" className="ui-input" type="month" value={acFrom} onChange={(e) => setAcFrom(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="ac-to">To month<span className="req">*</span></label>
            <input id="ac-to" className="ui-input" type="month" value={acTo} onChange={(e) => setAcTo(e.target.value)} />
          </div>
        </div>
        {acErr && <UiMessage severity="error">{acErr}</UiMessage>}
      </UiDialog>
    </>
  );
}
