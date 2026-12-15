import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiDialog, UiMessage, UiNumber, UiSelect, UiTableWrap, UiTag, label as fmtLabel, useToast } from '@/components/ui';

const KINDS = ['Annual', 'Sick', 'Unpaid', 'Maternity', 'Paternity', 'Hajj', 'Marriage', 'Bereavement', 'Exam', 'Other'];
const ACCRUALS = ['None', 'Monthly'];

const blank = () => ({
  code: '',
  name: '',
  nameAr: '',
  kind: 'Annual',
  payPercent: 100,
  accrual: 'None',
  daysPerYear: 0,
  seniorDaysPerYear: 0,
  seniorAfterYears: 5,
  maxCarryForward: 0,
  countsCalendarDays: false,
  requiresAttachment: false,
  allowNegative: false,
  isActive: true,
});

/** Leave types: pay percent, accrual rule, carry-forward limit and request rules. */
export function LeaveTypes() {
  const toast = useToast();
  const canEdit = useAuth().can('HR.LEAVE_ADMIN');

  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [dlgError, setDlgError] = useState('');
  const [dlg, setDlg] = useState(false);
  const [editId, setEditId] = useState(null);
  const [form, setForm] = useState(blank);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setRows(await http.get('/api/hr/leave/types'));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load leave types', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const open = (t) => {
    setEditId(t?.id ?? null);
    setDlgError('');
    setForm(t ? { ...t, nameAr: t.nameAr ?? '' } : blank());
    setDlg(true);
  };

  const save = async () => {
    setBusy(true);
    setDlgError('');
    const body = { ...form, nameAr: form.nameAr?.trim() || null };
    try {
      if (editId) await http.put(`/api/hr/leave/types/${editId}`, body);
      else await http.post('/api/hr/leave/types', body);
      setDlg(false);
      toast.add({ severity: 'success', summary: 'Leave type saved' });
      await load();
    } catch (e) {
      setDlgError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Leave types" subtitle={`${rows.length} types`}>
        {canEdit && <UiButton icon="plus" label="New leave type" onClick={() => open()} />}
      </PageHeader>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Code</th>
              <th>Name</th>
              <th>Kind</th>
              <th className="num">Pay %</th>
              <th>Accrual</th>
              <th className="num">Days / year</th>
              <th className="num">Carry limit</th>
              <th>Rules</th>
              <th>Status</th>
              <th className="actions" />
            </tr>
          </thead>
          <tbody>
            {rows.length ? (
              rows.map((t) => (
                <tr key={t.id}>
                  <td><b>{t.code}</b></td>
                  <td>{t.name}</td>
                  <td>{fmtLabel(t.kind)}</td>
                  <td className="num">{t.payPercent}</td>
                  <td>{t.accrual}</td>
                  <td className="num">
                    {t.daysPerYear}
                    {t.seniorDaysPerYear ? ` / ${t.seniorDaysPerYear} after ${t.seniorAfterYears}y` : ''}
                  </td>
                  <td className="num">{t.maxCarryForward || 'no limit'}</td>
                  <td>
                    {t.countsCalendarDays ? 'Calendar days' : 'Working days'}
                    {t.requiresAttachment ? ', attachment' : ''}
                    {t.allowNegative ? ', may go negative' : ''}
                  </td>
                  <td><UiTag value={t.isActive ? 'Active' : 'Inactive'} severity={t.isActive ? 'success' : 'secondary'} /></td>
                  <td className="actions">{canEdit && <UiButton icon="pencil" text ariaLabel="Edit leave type" onClick={() => open(t)} />}</td>
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={10}>
                  <EmptyState title="No leave types" message="Define annual, sick and other leave types." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={editId ? 'Edit leave type' : 'New leave type'}
        visible={dlg}
        onVisibleChange={setDlg}
        width="min(44rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDlg(false)} />
            <UiButton label="Save" loading={busy} onClick={save} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field">
            <label htmlFor="lt-code">Code<span className="req">*</span></label>
            <input id="lt-code" className="ui-input" maxLength={30} value={form.code} onChange={(e) => setForm((f) => ({ ...f, code: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="lt-kind">Kind</label>
            <UiSelect inputId="lt-kind" options={KINDS} value={form.kind} onChange={(v) => setForm((f) => ({ ...f, kind: v }))} ariaLabel="Kind" />
          </div>
          <div className="field">
            <label htmlFor="lt-name">Name<span className="req">*</span></label>
            <input id="lt-name" className="ui-input" maxLength={100} value={form.name} onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="lt-ar">Arabic name</label>
            <input id="lt-ar" className="ui-input" dir="rtl" lang="ar" maxLength={100} value={form.nameAr} onChange={(e) => setForm((f) => ({ ...f, nameAr: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="lt-pay">Pay %</label>
            <UiNumber inputId="lt-pay" value={form.payPercent} onChange={(v) => setForm((f) => ({ ...f, payPercent: v ?? 0 }))} min={0} max={100} ariaLabel="Pay percent" />
            <small className="hint">0 = unpaid; payroll deducts the days.</small>
          </div>
          <div className="field">
            <label htmlFor="lt-acc">Accrual</label>
            <UiSelect inputId="lt-acc" options={ACCRUALS} value={form.accrual} onChange={(v) => setForm((f) => ({ ...f, accrual: v }))} ariaLabel="Accrual" />
          </div>
          <div className="field">
            <label htmlFor="lt-dpy">Days per year</label>
            <UiNumber inputId="lt-dpy" value={form.daysPerYear} onChange={(v) => setForm((f) => ({ ...f, daysPerYear: v ?? 0 }))} min={0} maxFractionDigits={2} ariaLabel="Days per year" />
          </div>
          <div className="field">
            <label htmlFor="lt-sdpy">Senior days per year</label>
            <UiNumber inputId="lt-sdpy" value={form.seniorDaysPerYear} onChange={(v) => setForm((f) => ({ ...f, seniorDaysPerYear: v ?? 0 }))} min={0} maxFractionDigits={2} ariaLabel="Senior days per year" />
          </div>
          <div className="field">
            <label htmlFor="lt-say">Senior after (years of service)</label>
            <UiNumber inputId="lt-say" value={form.seniorAfterYears} onChange={(v) => setForm((f) => ({ ...f, seniorAfterYears: v ?? 0 }))} min={0} ariaLabel="Senior after years" />
          </div>
          <div className="field">
            <label htmlFor="lt-cf">Max carry forward (days)</label>
            <UiNumber inputId="lt-cf" value={form.maxCarryForward} onChange={(v) => setForm((f) => ({ ...f, maxCarryForward: v ?? 0 }))} min={0} maxFractionDigits={2} ariaLabel="Max carry forward" />
            <small className="hint">0 = no limit. Excess expires at year end.</small>
          </div>
          <div className="field check">
            <UiCheckbox inputId="lt-cal" binary checked={form.countsCalendarDays} onChange={(v) => setForm((f) => ({ ...f, countsCalendarDays: v }))} />
            <label htmlFor="lt-cal">Count calendar days (weekends and holidays included)</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="lt-att" binary checked={form.requiresAttachment} onChange={(v) => setForm((f) => ({ ...f, requiresAttachment: v }))} />
            <label htmlFor="lt-att">Requires attachment</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="lt-neg" binary checked={form.allowNegative} onChange={(v) => setForm((f) => ({ ...f, allowNegative: v }))} />
            <label htmlFor="lt-neg">Allow negative balance</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="lt-act" binary checked={form.isActive} onChange={(v) => setForm((f) => ({ ...f, isActive: v }))} />
            <label htmlFor="lt-act">Active</label>
          </div>
        </div>
        {dlgError && <UiMessage severity="error">{dlgError}</UiMessage>}
      </UiDialog>
    </>
  );
}
