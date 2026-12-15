import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiTableWrap, fmtDate, useToast } from '@/components/ui';

export function NotificationsPage() {
  const navigate = useNavigate();
  const toast = useToast();
  const [items, setItems] = useState([]);
  const [unread, setUnread] = useState(0);

  const load = async () => {
    try {
      const r = await http.get('/api/notifications');
      setItems(r.items);
      setUnread(r.unread);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const read = async n => {
    await http.post(`/api/notifications/${n.id}/read`, {});
    await load();
  };

  const open = async n => {
    await read(n);
    navigate(n.link);
  };

  const readAll = async () => {
    await http.post('/api/notifications/read-all', {});
    await load();
  };

  return (
    <>
      <PageHeader title="Notifications">
        <UiButton label="Mark all read" icon="check" severity="secondary" onClick={readAll} disabled={!unread} />
      </PageHeader>
      <UiTableWrap>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Subject</th>
              <th>Message</th>
              <th>Received</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {items.length === 0 ? (
              <tr>
                <td colSpan={4}>No notifications.</td>
              </tr>
            ) : (
              items.map(n => (
                <tr key={n.id} style={{ fontWeight: n.isRead ? 'normal' : '600' }}>
                  <td>{n.subject}</td>
                  <td>{n.body}</td>
                  <td>{fmtDate(n.createdAt, 'short')}</td>
                  <td className="actions">
                    {n.link && <UiButton icon="external-link" text ariaLabel="Open" onClick={() => open(n)} />}
                    {!n.isRead && <UiButton icon="check" text ariaLabel="Mark read" onClick={() => read(n)} />}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
    </>
  );
}
