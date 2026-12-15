import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiDialog, UiMessage, UiSelect, UiTableWrap, UiTag, label as fmtLabel, useToast } from '@/components/ui';

const KINDS = ['Onboarding', 'Offboarding'];
const blank = () => ({ code: '', name: '', kind: 'Onboarding', isActive: true, tasks: [] });

/** On/offboarding checklist templates. One template per kind is active; hiring and terminating copy it into the employee's checklist. */
export function ChecklistTemplates() {
  const toast = useToast();
  const auth = useAuth();

  const [rows, setRows] = useState([]);
  const [users, setUsers] = useState([]);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [dialog, setDialog] = useState(false);
  const [error, setError] = useState('');
  const [f, setF] = useState(blank);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setRows(await http.get('/api/hr/checklist-templates'));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load templates', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    load();
    http.get('/api/platform/users/lookup').then(setUsers).catch(() => {});
  }, [load]);

  const addTask = () =>
    setF(prev => ({ ...prev, tasks: [...prev.tasks, { title: '', assigneeUserId: null, dueOffsetDays: 0, requiresAcknowledgement: false }] }));

  const patchTask = (idx, p) =>
    setF(prev => ({ ...prev, tasks: prev.tasks.map((t, i) => (i === idx ? { ...t, ...p } : t)) }));

  const removeTask = idx =>
    setF(prev => ({ ...prev, tasks: prev.tasks.filter((_, i) => i !== idx) }));

  const open = async t => {
    setError('');
    if (!t) {
      setF(blank());
      setDialog(true);
      return;
    }
    try {
      const d = await http.get('/api/hr/checklist-templates/' + t.id);
      setF({ ...d, tasks: (d.tasks ?? []).map(k => ({ ...k })) });
      setDialog(true);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load the template', detail: errorText(e) });
    }
  };

  const save = async () => {
    setSaving(true);
    setError('');
    const body = { ...f, tasks: f.tasks.map(t => ({ ...t, dueOffsetDays: Number(t.dueOffsetDays) || 0 })) };
    try {
      await (f.id ? http.put('/api/hr/checklist-templates/' + f.id, body) : http.post('/api/hr/checklist-templates', body));
      setDialog(false);
      toast.add({ severity: 'success', summary: 'Saved' });
      await load();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <PageHeader title="Checklist templates" subtitle={`${rows.length} templates`}>
        {auth.can('HR.MANAGE') && <UiButton icon="plus" label="New template" onClick={() => open()} />}
      </PageHeader>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Code</th>
              <th>Name</th>
              <th>Kind</th>
              <th className="num">Tasks</th>
              <th>Status</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.map(t => (
              <tr key={t.id}>
                <td><b>{t.code}</b></td>
                <td>{t.name}</td>
                <td>{fmtLabel(t.kind)}</td>
                <td className="num">{t.tasks}</td>
                <td><UiTag value={t.isActive ? 'Active' : 'Inactive'} severity={t.isActive ? 'success' : 'secondary'} /></td>
                <td className="actions">
                  {auth.can('HR.MANAGE') && <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit template" onClick={() => open(t)} />}
                </td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={6}>
                  <EmptyState title="No templates" message="Create an onboarding or offboarding template." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={`${f.id ? 'Edit' : 'New'} template`}
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(900px, 96vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Save" loading={saving} onClick={save} />
          </>
        }
      >
        {error && <UiMessage severity="error">{error}</UiMessage>}
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="ct-code">Code<span className="req">*</span></label>
            <input id="ct-code" className="ui-input" value={f.code} onChange={e => setF(p => ({ ...p, code: e.target.value }))} maxLength={30} />
          </div>
          <div className="field">
            <label htmlFor="ct-name">Name<span className="req">*</span></label>
            <input id="ct-name" className="ui-input" value={f.name} onChange={e => setF(p => ({ ...p, name: e.target.value }))} maxLength={150} />
          </div>
          <div className="field">
            <label htmlFor="ct-kind">Kind</label>
            <UiSelect inputId="ct-kind" options={KINDS} value={f.kind} onChange={v => setF(p => ({ ...p, kind: v }))} ariaLabel="Kind" />
          </div>
          <div className="field check">
            <UiCheckbox inputId="ct-active" binary checked={f.isActive} onChange={v => setF(p => ({ ...p, isActive: v }))} />
            <label htmlFor="ct-active">Active (deactivates the other template of this kind)</label>
          </div>
        </div>
        <div className="section-head">
          <h3 className="card-title">Tasks</h3>
          <UiButton icon="plus" label="Add task" size="small" outlined onClick={addTask} />
        </div>
        <UiTableWrap>
          <table className="ui-table">
            <thead>
              <tr>
                <th>#</th>
                <th>Title</th>
                <th>Assignee</th>
                <th>Due offset (days)</th>
                <th>Employee acknowledges</th>
                <th className="actions"></th>
              </tr>
            </thead>
            <tbody>
              {f.tasks.map((t, i) => (
                <tr key={i}>
                  <td>{i + 1}</td>
                  <td>
                    <input className="ui-input" value={t.title} onChange={e => patchTask(i, { title: e.target.value })} maxLength={200} aria-label="Task title" />
                  </td>
                  <td>
                    <UiSelect
                      options={users}
                      optionLabel="fullName"
                      optionValue="id"
                      value={t.assigneeUserId}
                      onChange={v => patchTask(i, { assigneeUserId: v })}
                      showClear
                      placeholder="HR"
                      ariaLabel="Assignee"
                    />
                  </td>
                  <td>
                    <input
                      className="ui-input"
                      type="number"
                      value={t.dueOffsetDays}
                      onChange={e => patchTask(i, { dueOffsetDays: e.target.value })}
                      aria-label="Due offset in days"
                    />
                  </td>
                  <td>
                    <UiCheckbox binary checked={t.requiresAcknowledgement} onChange={v => patchTask(i, { requiresAcknowledgement: v })} ariaLabel="Requires acknowledgement" />
                  </td>
                  <td className="actions">
                    <UiButton icon="trash" text severity="danger" ariaLabel="Remove task" onClick={() => removeTask(i)} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </UiTableWrap>
        <small className="hint">Offsets count from the hire date (onboarding) or the last working day (offboarding; negative = before).</small>
      </UiDialog>
    </>
  );
}
