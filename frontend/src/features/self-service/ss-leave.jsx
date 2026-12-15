import { useCallback, useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { EmptyState, PageHeader, UiButton, UiDialog, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { selfServiceApi } from './self-service.api';

const sev = s => (s === 'Approved' ? 'success' : s === 'Submitted' ? 'info' : s === 'Rejected' ? 'danger' : 'secondary');

/** My leave: balances, my requests, a new request form and cancel. */
export function SsLeave() {
  const toast = useToast();
  const [balances, setBalances] = useState([]);
  const [requests, setRequests] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [open, setOpen] = useState(false);
  const [typeId, setTypeId] = useState(null);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [reason, setReason] = useState('');

  const typeName = r => r.leaveType ?? balances.find(b => b.leaveTypeId === r.leaveTypeId)?.name ?? '';

  const load = useCallback(async () => {
    try {
      const [b, r] = await Promise.all([selfServiceApi.balances(), selfServiceApi.leaveRequests()]);
      setBalances(b);
      setRequests(r);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load leave', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    load();
  }, [load]);

  const openNew = () => {
    const today = new Date().toISOString().slice(0, 10);
    setTypeId(null);
    setFrom(today);
    setTo(today);
    setReason('');
    setOpen(true);
  };

  const submit = async () => {
    setBusy(true);
    try {
      await selfServiceApi.requestLeave({ leaveTypeId: typeId, startDate: from, endDate: to, reason: reason.trim() || null });
      setOpen(false);
      toast.add({ severity: 'success', summary: 'Leave request submitted' });
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not submit the request', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const cancel = async r => {
    try {
      await selfServiceApi.cancelLeave(r.id);
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not cancel', detail: errorText(e) });
    }
  };

  return (
    <>
      <PageHeader title="My Leave" subtitle="Balances and requests">
        <UiButton icon="plus" label="New request" onClick={openNew} />
      </PageHeader>
      <div className="surface-card">
        <h3 className="card-title">Balances</h3>
        <UiTableWrap>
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
              {!balances.length && (
                <tr>
                  <td colSpan={2} className="text-muted">
                    No leave balances.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </UiTableWrap>
      </div>
      <div className="surface-card">
        <h3 className="card-title">My requests</h3>
        <UiTableWrap loading={loading}>
          <table className="ui-table">
            <thead>
              <tr>
                <th>Number</th>
                <th>Type</th>
                <th>From</th>
                <th>To</th>
                <th className="num">Days</th>
                <th>Status</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {requests.map(r => (
                <tr key={r.id}>
                  <td><b>{r.number}</b></td>
                  <td>{typeName(r)}</td>
                  <td>{r.startDate}</td>
                  <td>{r.endDate}</td>
                  <td className="num">{fmtNumber(r.days, '1.0-2')}</td>
                  <td><UiTag value={r.status} severity={sev(r.status)} /></td>
                  <td>
                    {(r.status === 'Draft' || r.status === 'Submitted' || r.status === 'Approved') && (
                      <UiButton label="Cancel" severity="danger" text onClick={() => cancel(r)} />
                    )}
                  </td>
                </tr>
              ))}
              {!requests.length && !loading && (
                <tr>
                  <td colSpan={7}>
                    <EmptyState title="No requests" message="You have not requested any leave." />
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </UiTableWrap>
      </div>

      <UiDialog
        header="New leave request"
        visible={open}
        onVisibleChange={setOpen}
        width="min(32rem, 96vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setOpen(false)} />
            <UiButton label="Submit request" loading={busy} disabled={!typeId || !from || !to} onClick={submit} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="lv-type">Leave type<span className="req">*</span></label>
            <UiSelect inputId="lv-type" options={balances} optionLabel="name" optionValue="leaveTypeId" value={typeId} onChange={setTypeId} placeholder="Select type" ariaLabel="Leave type" />
          </div>
          <div className="field">
            <label htmlFor="lv-from">From<span className="req">*</span></label>
            <input id="lv-from" className="ui-input" type="date" value={from} onChange={e => setFrom(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="lv-to">To<span className="req">*</span></label>
            <input id="lv-to" className="ui-input" type="date" value={to} onChange={e => setTo(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="lv-reason">Reason</label>
            <textarea id="lv-reason" className="ui-textarea" rows={2} maxLength={500} value={reason} onChange={e => setReason(e.target.value)} />
          </div>
        </div>
      </UiDialog>
    </>
  );
}
