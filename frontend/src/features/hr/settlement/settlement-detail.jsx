import { useCallback, useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiTableWrap, UiTag, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';
import { settlementSeverity } from './settlement-list';

/** Final settlement: EOSB breakdown, leave, loans, totals and the Draft → Approved → Posted → Paid actions. */
export function SettlementDetailPage() {
  const { id } = useParams();
  const toast = useToast();
  const auth = useAuth();

  const [d, setD] = useState(null);
  const [busy, setBusy] = useState(false);
  const [payOpen, setPayOpen] = useState(false);
  const [otherEarnings, setOtherEarnings] = useState(0);
  const [deductions, setDeductions] = useState(0);
  const [notes, setNotes] = useState('');
  const [paidOn, setPaidOn] = useState(() => new Date().toISOString().slice(0, 10));

  const editable = !!d && d.settlement.status === 'Draft' && !d.awaitingApproval;

  const url = useCallback((path = '') => `/api/hr/settlements/${id}${path}`, [id]);

  const apply = useCallback(o => {
    setD(o);
    breadcrumbService.setDetail(o.settlement.number);
    setOtherEarnings(o.settlement.otherEarnings);
    setDeductions(o.settlement.deductions);
    setNotes(o.settlement.notes ?? '');
  }, []);

  useEffect(() => {
    http
      .get(url())
      .then(apply)
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load the settlement', detail: errorText(e) }));
  }, [url, apply, toast]);

  const act = async path => {
    setBusy(true);
    try {
      apply(await http.post(url('/' + path), {}));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Action failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const save = async () => {
    setBusy(true);
    try {
      apply(await http.put(url(), { otherEarnings: otherEarnings ?? 0, deductions: deductions ?? 0, notes: notes || null }));
      toast.add({ severity: 'success', summary: 'Saved' });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not save', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const pay = async () => {
    setBusy(true);
    try {
      apply(await http.post(url('/pay'), { paidOn }));
      setPayOpen(false);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not mark paid', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const pdf = async () => {
    try {
      const blob = await http.get(url('/pdf'), { responseType: 'blob' });
      window.open(URL.createObjectURL(blob), '_blank');
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not print', detail: errorText(e) });
    }
  };

  return (
    <>
      {d && (
        <>
          <PageHeader title={`Settlement ${d.settlement.number}`} subtitle={`${d.employeeNumber} ${d.employeeName}`}>
            <UiTag
              value={d.awaitingApproval ? 'Awaiting approval' : d.settlement.status}
              severity={d.awaitingApproval ? 'warn' : settlementSeverity(d.settlement.status)}
            />
            <UiButton label="PDF" icon="print" severity="secondary" outlined onClick={pdf} />
            {auth.can('HR.TERMINATE') && (
              <>
                {editable && (
                  <>
                    <UiButton label="Recalculate" icon="refresh" severity="secondary" outlined loading={busy} onClick={() => act('recalculate')} />
                    <UiButton label="Save changes" icon="save" severity="secondary" loading={busy} onClick={save} />
                    <UiButton label="Submit for approval" icon="send" loading={busy} onClick={() => act('submit')} />
                  </>
                )}
                {d.settlement.status === 'Approved' && <UiButton label="Post to GL" loading={busy} onClick={() => act('post')} />}
                {d.settlement.status === 'Posted' && <UiButton label="Mark paid" icon="wallet" onClick={() => setPayOpen(true)} />}
                {(d.settlement.status === 'Draft' || d.settlement.status === 'Approved') && (
                  <UiButton label="Cancel settlement" severity="danger" text onClick={() => act('cancel')} />
                )}
              </>
            )}
          </PageHeader>
          {d.awaitingApproval && (
            <UiMessage severity="info">Submitted: waiting for approval. The settlement is posted to the GL once it is approved.</UiMessage>
          )}
          {d.settlement.status === 'Approved' && (
            <UiMessage severity="warn">Approved but not yet posted (for example the accounting period is closed). Use &quot;Post to GL&quot; to retry.</UiMessage>
          )}

          <div className="surface-card">
            <div className="form-grid cols-4">
              <div className="field">
                <label>Hire date</label>
                <div>{d.hireDate}</div>
              </div>
              <div className="field">
                <label>Termination date</label>
                <div>{d.settlement.terminationDate}</div>
              </div>
              <div className="field">
                <label>Reason</label>
                <div>{fmtLabel(d.settlement.reason)}</div>
              </div>
              <div className="field">
                <label>Service (years)</label>
                <div>{fmtNumber(d.settlement.serviceYears, '1.2-4')}</div>
              </div>
              {d.settlement.paidOn && (
                <div className="field">
                  <label>Paid on</label>
                  <div>{d.settlement.paidOn}</div>
                </div>
              )}
            </div>
          </div>

          <div className="surface-card">
            <h3 className="card-title">End of service benefit (Labour Law art. 84 / 85)</h3>
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>EOSB wage component</th>
                    <th className="num">Monthly amount</th>
                  </tr>
                </thead>
                <tbody>
                  {d.components.map(c => (
                    <tr key={c.componentId}>
                      <td>
                        {c.code} {c.name}
                      </td>
                      <td className="num">{fmtNumber(c.amount, '1.2-2')}</td>
                    </tr>
                  ))}
                  <tr>
                    <td><b>EOSB wage</b></td>
                    <td className="num"><b>{fmtNumber(d.settlement.lastMonthlyWage, '1.2-2')}</b></td>
                  </tr>
                </tbody>
              </table>
            </UiTableWrap>
            <div className="form-grid cols-3 mt-4">
              <div className="field">
                <label>Full amount (art. 84)</label>
                <div>{fmtNumber(d.settlement.eosbFullAmount, '1.2-2')}</div>
              </div>
              <div className="field">
                <label>Factor (art. 85)</label>
                <div>{fmtNumber(d.settlement.eosbFactor, '1.0-6')}</div>
              </div>
              <div className="field">
                <label>EOSB payable</label>
                <div><b>{fmtNumber(d.settlement.eosbAmount, '1.2-2')}</b></div>
              </div>
              <div className="field">
                <label>Accrued provision (posted payroll)</label>
                <div>{fmtNumber(d.accruedProvision, '1.2-2')}</div>
              </div>
            </div>
          </div>

          <div className="surface-card">
            <h3 className="card-title">Leave, other dues and deductions</h3>
            <div className="form-grid cols-3">
              <div className="field">
                <label>Unused annual leave days</label>
                <div>
                  {fmtNumber(d.settlement.leaveDays, '1.0-2')} x {fmtNumber(d.dailyWage, '1.2-2')} per day
                </div>
              </div>
              <div className="field">
                <label>Leave amount</label>
                <div>{fmtNumber(d.settlement.leaveAmount, '1.2-2')}</div>
              </div>
              <div className="field"></div>
              <div className="field">
                <label htmlFor="fs-oe">Other earnings (final month salary, other dues)</label>
                {editable ? (
                  <UiNumber inputId="fs-oe" value={otherEarnings} onChange={setOtherEarnings} min={0} maxFractionDigits={2} ariaLabel="Other earnings" />
                ) : (
                  <div>{fmtNumber(d.settlement.otherEarnings, '1.2-2')}</div>
                )}
              </div>
              <div className="field">
                <label htmlFor="fs-ded">Deductions (loans and other)</label>
                {editable ? (
                  <UiNumber inputId="fs-ded" value={deductions} onChange={setDeductions} min={0} maxFractionDigits={2} ariaLabel="Deductions" />
                ) : (
                  <div>{fmtNumber(d.settlement.deductions, '1.2-2')}</div>
                )}
              </div>
              <div className="field">
                <label htmlFor="fs-nt">Notes</label>
                {editable ? (
                  <input id="fs-nt" className="ui-input" value={notes} onChange={e => setNotes(e.target.value)} maxLength={500} />
                ) : (
                  <div>{d.settlement.notes}</div>
                )}
              </div>
            </div>
            {d.loans.length > 0 && (
              <UiTableWrap>
                <table className="ui-table">
                  <thead>
                    <tr>
                      <th>Loan</th>
                      <th className="num">Amount</th>
                      <th className="num">Outstanding</th>
                      <th>Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {d.loans.map(l => (
                      <tr key={l.id}>
                        <td>{l.number}</td>
                        <td className="num">{fmtNumber(l.amount, '1.2-2')}</td>
                        <td className="num">{fmtNumber(l.outstanding, '1.2-2')}</td>
                        <td>{fmtLabel(l.status)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </UiTableWrap>
            )}
            {editable && (
              <small className="hint">Recalculate refreshes every figure from live data and resets the other earnings and deductions to the automatic amounts.</small>
            )}
          </div>

          <div className="surface-card">
            <h3 className="card-title">Totals</h3>
            <UiTableWrap>
              <table className="ui-table">
                <tbody>
                  <tr>
                    <td>End of service benefit</td>
                    <td className="num">{fmtNumber(d.settlement.eosbAmount, '1.2-2')}</td>
                  </tr>
                  <tr>
                    <td>Unused leave</td>
                    <td className="num">{fmtNumber(d.settlement.leaveAmount, '1.2-2')}</td>
                  </tr>
                  <tr>
                    <td>Other earnings</td>
                    <td className="num">{fmtNumber(d.settlement.otherEarnings, '1.2-2')}</td>
                  </tr>
                  <tr>
                    <td>Deductions</td>
                    <td className="num">- {fmtNumber(d.settlement.deductions, '1.2-2')}</td>
                  </tr>
                  <tr>
                    <td><b>Net settlement</b></td>
                    <td className="num"><b>{fmtNumber(d.settlement.netAmount, '1.2-2')}</b></td>
                  </tr>
                </tbody>
              </table>
            </UiTableWrap>
          </div>
        </>
      )}

      <UiDialog
        header="Mark settlement paid"
        visible={payOpen}
        onVisibleChange={setPayOpen}
        width="min(28rem, 96vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setPayOpen(false)} />
            <UiButton label="Mark paid" loading={busy} onClick={pay} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="fs-paid">Payment date<span className="req">*</span></label>
            <input id="fs-paid" className="ui-input" type="date" value={paidOn} onChange={e => setPaidOn(e.target.value)} />
          </div>
        </div>
      </UiDialog>
    </>
  );
}
