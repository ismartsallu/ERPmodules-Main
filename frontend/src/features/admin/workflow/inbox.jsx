import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiDialog, UiSelect, UiTableWrap, UiTag, fmtNumber, formatDateTime, humanize, useToast } from '@/components/ui';

/** Pending approvals for the signed-in user, with step history and approve / reject / return / delegate. */
export function Inbox() {
  const toast = useToast();

  const [tasks, setTasks] = useState([]);
  const [users, setUsers] = useState([]);
  const [detail, setDetail] = useState(null);
  const [current, setCurrent] = useState(null);
  const [loading, setLoading] = useState(false);
  const [comment, setComment] = useState('');
  const [delegateTo, setDelegateTo] = useState(null);

  const load = async () => {
    setLoading(true);
    try {
      setTasks(await http.get('/api/workflow/my-tasks'));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
    // The user list needs MANAGE_USERS; without it the delegate picker is simply empty.
    http.get('/api/platform/users/lookup').then(setUsers).catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const open = async t => {
    setComment('');
    setDelegateTo(null);
    try {
      setDetail(await http.get(`/api/workflow/instances/${t.instanceId}`));
      setCurrent(t);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
    }
  };

  const act = async action => {
    try {
      await http.post(`/api/workflow/steps/${current.stepId}/${action}`, {
        comment: comment || null,
        delegateTo,
      });
      toast.add({ severity: 'success', summary: 'Done' });
      setCurrent(null);
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Not done', detail: errorText(e) });
    }
  };

  return (
    <>
      <PageHeader title="My Approvals" />
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Document</th>
              <th className="num">Amount</th>
              <th>Submitted by</th>
              <th>Waiting since</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {tasks.length === 0 ? (
              <tr>
                <td colSpan={5}>Nothing is waiting for you.</td>
              </tr>
            ) : (
              tasks.map(t => (
                <tr key={t.stepId}>
                  <td>
                    {humanize(t.documentType)} #{t.documentId}
                  </td>
                  <td className="num">{fmtNumber(t.amount, '1.2-2')}</td>
                  <td>{t.submittedBy}</td>
                  <td>{formatDateTime(t.since)}</td>
                  <td className="actions">
                    <UiButton label="Open" size="small" outlined onClick={() => open(t)} />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={detail ? `${humanize(detail.documentType)} #${detail.documentId}` : ''}
        visible={!!current}
        onVisibleChange={v => {
          if (!v) setCurrent(null);
        }}
        width="min(640px, 95vw)"
        footer={
          <>
            <UiButton label="Delegate" severity="secondary" outlined disabled={!delegateTo} onClick={() => act('delegate')} />
            <UiButton label="Return" severity="warn" outlined onClick={() => act('return')} />
            <UiButton label="Reject" severity="danger" outlined onClick={() => act('reject')} />
            <UiButton label="Approve" severity="success" onClick={() => act('approve')} />
          </>
        }
      >
        {detail && (
          <>
            <p>
              Amount <strong>{fmtNumber(detail.amount, '1.2-2')}</strong>{' '}
              {detail.emergency && <UiTag severity="danger" value="Emergency" />}
            </p>
            <UiTableWrap maxHeight="none">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>#</th>
                    <th>Approver</th>
                    <th>Status</th>
                    <th>When</th>
                    <th>Comment</th>
                  </tr>
                </thead>
                <tbody>
                  {detail.steps.map(s => (
                    <tr key={s.id}>
                      <td>{s.seq}</td>
                      <td>
                        {s.approverName}
                        {s.delegatedFrom ? ' (delegated)' : ''}
                      </td>
                      <td>{humanize(s.status)}</td>
                      <td>{formatDateTime(s.actedAt)}</td>
                      <td>{s.comment}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </UiTableWrap>
            <div className="form-grid">
              <div className="field span-all">
                <label htmlFor="cmt">Comment</label>
                <textarea
                  className="ui-textarea"
                  id="cmt"
                  rows={2}
                  value={comment}
                  onChange={e => setComment(e.target.value)}
                />
              </div>
              <div className="field span-all">
                <label htmlFor="del">Delegate to</label>
                <UiSelect
                  inputId="del"
                  options={users}
                  optionLabel="fullName"
                  optionValue="id"
                  value={delegateTo}
                  onChange={setDelegateTo}
                  filter
                  placeholder="Select user"
                />
              </div>
            </div>
          </>
        )}
      </UiDialog>
    </>
  );
}
