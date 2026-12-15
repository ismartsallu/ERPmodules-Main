import { useSyncExternalStore } from 'react';
import { UiIcon } from './icon';

let messagesState = [];
let seq = 0;
const listeners = new Set();

function notify() {
  for (const fn of listeners) fn();
}

export const toastService = {
  get messages() {
    return messagesState;
  },
  add(m) {
    const item = { ...m, id: ++seq };
    messagesState = [...messagesState, item].slice(-6);
    notify();
    if (!m.sticky) setTimeout(() => toastService.remove(item.id), m.life ?? 4000);
  },
  addAll(list) {
    list.forEach(m => toastService.add(m));
  },
  remove(id) {
    messagesState = messagesState.filter(x => x.id !== id);
    notify();
  },
  clear(_key) {
    messagesState = [];
    notify();
  },
  subscribe(fn) {
    listeners.add(fn);
    return () => listeners.delete(fn);
  },
  getSnapshot() {
    return messagesState;
  },
};

export function useToast() {
  return toastService;
}

/** Mount once in the app root: <UiToaster />. */
export function UiToaster() {
  const messages = useSyncExternalStore(toastService.subscribe, toastService.getSnapshot, toastService.getSnapshot);
  const sev = m => {
    const s = m.severity ?? 'info';
    return s === 'error' ? 'danger' : s === 'contrast' ? 'secondary' : s;
  };
  const icon = m => ({ success: 'check-circle', warn: 'exclamation-circle', danger: 'exclamation-circle' }[sev(m)] ?? 'info-circle');

  return (
    <div className="ui-toaster-host" role="region" aria-label="Notifications" aria-live="polite">
      {messages.map(m => (
        <div key={m.id} className={`t ${sev(m)}`} role={sev(m) === 'danger' ? 'alert' : 'status'}>
          <UiIcon className="ic" name={icon(m)} />
          <div className="tx">
            {m.summary && <strong>{m.summary}</strong>}
            {m.detail && <span>{m.detail}</span>}
          </div>
          <button type="button" className="x" aria-label="Dismiss" onClick={() => toastService.remove(m.id)}>
            <UiIcon name="times" />
          </button>
        </div>
      ))}
    </div>
  );
}
