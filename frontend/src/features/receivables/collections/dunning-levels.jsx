import { useCallback, useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiDialog, UiMessage, UiNumber, UiTableWrap, UiTag, useToast } from '@/components/ui';

const DEFAULT_BODY =
  'Dear {CustomerName},\n\nThe following invoices are past due, totalling {OverdueAmount} {Currency}:\n\n{Items}\n\nKind regards,\n{CompanyName}';

/** Dunning ladder setup. Placeholders: {CustomerName} {OverdueAmount} {Currency} {Items} {CompanyName}. */
export function DunningLevels() {
  const toast = useToast();
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [dlg, setDlg] = useState(false);
  const [id, setId] = useState(null);
  const [code, setCode] = useState('');
  const [name, setName] = useState('');
  const [days, setDays] = useState(0);
  const [subject, setSubject] = useState('');
  const [body, setBody] = useState('');
  const [bodyAr, setBodyAr] = useState('');
  const [active, setActive] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setRows(await http.get('/api/ar/dunning-levels'));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load levels', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    load();
  }, [load]);

  const edit = (l = null) => {
    setId(l?.id ?? null);
    setCode(l?.code ?? '');
    setName(l?.name ?? '');
    setDays(l?.daysOverdue ?? 0);
    setSubject(l?.subject ?? '');
    setBody(l?.body ?? DEFAULT_BODY);
    setBodyAr(l?.bodyAr ?? '');
    setActive(l?.isActive ?? true);
    setError('');
    setDlg(true);
  };

  const save = async () => {
    if (!code.trim() || !name.trim() || !subject.trim() || !body.trim()) {
      setError('Fill in the code, name, subject and body.');
      return;
    }
    setBusy(true);
    const payload = {
      code,
      name,
      daysOverdue: days ?? 0,
      subject,
      body,
      bodyAr: bodyAr || null,
      isActive: active,
    };
    try {
      if (id) await http.put(`/api/ar/dunning-levels/${id}`, payload);
      else await http.post('/api/ar/dunning-levels', payload);
      setDlg(false);
      toast.add({ severity: 'success', summary: 'Level saved' });
      await load();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader
        title="Dunning levels"
        subtitle="A customer gets the highest level whose days overdue its oldest overdue item has reached"
      >
        <UiButton icon="plus" label="New level" onClick={() => edit(null)} />
      </PageHeader>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Code</th>
              <th>Name</th>
              <th className="num">Days overdue</th>
              <th>Subject</th>
              <th>Active</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={6}>
                  <EmptyState title="No dunning levels" message="Add a level to start dunning." />
                </td>
              </tr>
            ) : (
              rows.map(l => (
                <tr key={l.id}>
                  <td>
                    <b>{l.code}</b>
                  </td>
                  <td>{l.name}</td>
                  <td className="num">{l.daysOverdue}</td>
                  <td>{l.subject}</td>
                  <td>
                    <UiTag value={l.isActive ? 'Active' : 'Inactive'} severity={l.isActive ? 'success' : 'secondary'} />
                  </td>
                  <td className="num">
                    <UiButton label="Edit" size="small" text onClick={() => edit(l)} />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiDialog
        header={id ? 'Edit level' : 'New level'}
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
            <label htmlFor="dl-code">
              Code<span className="req">*</span>
            </label>
            <input
              id="dl-code"
              className="ui-input"
              value={code}
              onChange={e => setCode(e.target.value)}
              maxLength={30}
              disabled={!!id}
            />
          </div>
          <div className="field">
            <label htmlFor="dl-name">
              Name<span className="req">*</span>
            </label>
            <input id="dl-name" className="ui-input" value={name} onChange={e => setName(e.target.value)} maxLength={150} />
          </div>
          <div className="field">
            <label htmlFor="dl-days">
              Days overdue<span className="req">*</span>
            </label>
            <UiNumber inputId="dl-days" value={days} onChange={setDays} min={0} maxFractionDigits={0} ariaLabel="Days overdue" />
          </div>
          <div className="field">
            <label htmlFor="dl-sub">
              Subject<span className="req">*</span>
            </label>
            <input id="dl-sub" className="ui-input" value={subject} onChange={e => setSubject(e.target.value)} maxLength={300} />
          </div>
          <div className="field span-all">
            <label htmlFor="dl-body">
              Body (English)<span className="req">*</span>
            </label>
            <textarea
              id="dl-body"
              className="ui-input"
              rows={6}
              value={body}
              onChange={e => setBody(e.target.value)}
              maxLength={8000}
            />
          </div>
          <div className="field span-all">
            <label htmlFor="dl-bar">Body (Arabic)</label>
            <textarea
              id="dl-bar"
              className="ui-input"
              dir="rtl"
              rows={6}
              value={bodyAr}
              onChange={e => setBodyAr(e.target.value)}
              maxLength={8000}
            />
            <small className="hint">Placeholders: {'{CustomerName} {OverdueAmount} {Currency} {Items} {CompanyName}'}</small>
          </div>
          <div className="field">
            <UiCheckbox binary checked={active} onChange={setActive} label="Active" />
          </div>
        </div>
        {error && <UiMessage severity="error">{error}</UiMessage>}
      </UiDialog>
    </>
  );
}
