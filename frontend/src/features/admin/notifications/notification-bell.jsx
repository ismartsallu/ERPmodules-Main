import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { http } from '@/lib/api-client';
import { UiButton, UiPopover } from '@/components/ui';

/** Top-bar bell: unread badge (polled every 60 s) and a quick list; clicking an item marks it read and follows its link. */
export function NotificationBell() {
  const navigate = useNavigate();
  const opRef = useRef(null);
  const [items, setItems] = useState([]);
  const [unread, setUnread] = useState(0);

  const load = async () => {
    try {
      const r = await http.get('/api/notifications');
      setItems(r.items.slice(0, 10));
      setUnread(r.unread);
    } catch {
      /* transient; next poll retries */
    }
  };

  useEffect(() => {
    load();
    const timer = setInterval(load, 60_000);
    return () => clearInterval(timer);
  }, []);

  const open = async n => {
    if (!n.isRead) await http.post(`/api/notifications/${n.id}/read`, {});
    await load();
    if (n.link) navigate(n.link);
  };

  return (
    <span className="app-notification-bell">
      <style>{`
        .app-notification-bell .bell-list { width: 22rem; max-width: 86vw; max-height: 24rem; overflow: auto; margin: -6px; }
        .app-notification-bell .bell-item { display: block; width: 100%; text-align: start; background: none; border: 0; border-radius: 6px; padding: .5rem .6rem; color: var(--ui-text); font: inherit; cursor: pointer; }
        .app-notification-bell .bell-item:hover { background: var(--ui-hover); }
        .app-notification-bell .bell-item.unread { font-weight: 600; }
        .app-notification-bell .bell-item small { font-weight: 400; color: var(--ui-text-muted); }
        .app-notification-bell .none { margin: .75rem; color: var(--ui-text-muted); }
        .app-notification-bell .all { display: block; padding: .5rem .6rem; border-block-start: 1px solid var(--ui-border); margin-block-start: 4px; }
      `}</style>
      <UiButton
        icon="bell"
        text
        severity="secondary"
        ariaLabel="Notifications"
        onClick={e => opRef.current?.toggle(e)}
        badge={unread ? '' + unread : ''}
      />
      <UiPopover ref={opRef}>
        <div className="bell-list">
          {items.length === 0 ? (
            <p className="none">No notifications.</p>
          ) : (
            items.map(n => (
              <button
                key={n.id}
                type="button"
                className={`bell-item ${!n.isRead ? 'unread' : ''}`.trim()}
                onClick={() => {
                  open(n);
                  opRef.current?.hide();
                }}
              >
                {n.subject}
                <br />
                <small>{n.body}</small>
              </button>
            ))
          )}
          <Link className="all" to="/notifications" onClick={() => opRef.current?.hide()}>
            View all
          </Link>
        </div>
      </UiPopover>
    </span>
  );
}
