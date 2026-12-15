import { useCallback, useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { EmptyState, PageHeader, UiButton, UiTableWrap, UiTag, useToast } from '@/components/ui';
import { selfServiceApi } from './self-service.api';

/** My tasks: onboarding / offboarding items that need my acknowledgement. */
export function SsTasks() {
  const toast = useToast();
  const [tasks, setTasks] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState(null);

  const load = useCallback(async () => {
    try {
      setTasks((await selfServiceApi.profile()).tasks ?? []);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load tasks', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    load();
  }, [load]);

  const ack = async t => {
    setBusyId(t.id);
    try {
      await selfServiceApi.acknowledge(t.id);
      toast.add({ severity: 'success', summary: 'Acknowledged' });
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not acknowledge', detail: errorText(e) });
    } finally {
      setBusyId(null);
    }
  };

  return (
    <>
      <PageHeader title="My Tasks" subtitle="Items that need your acknowledgement" />
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Task</th>
              <th>Due</th>
              <th>Status</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {tasks.map(t => (
              <tr key={t.id}>
                <td>{t.title}</td>
                <td>{t.dueDate}</td>
                <td><UiTag value={t.status} severity={t.status === 'Done' ? 'success' : 'warn'} /></td>
                <td>
                  {t.requiresAcknowledgement && t.status === 'Pending' && (
                    <UiButton label="Acknowledge" icon="check" loading={busyId === t.id} onClick={() => ack(t)} />
                  )}
                </td>
              </tr>
            ))}
            {!tasks.length && !loading && (
              <tr>
                <td colSpan={4}>
                  <EmptyState title="Nothing to do" message="You have no open tasks." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
    </>
  );
}
