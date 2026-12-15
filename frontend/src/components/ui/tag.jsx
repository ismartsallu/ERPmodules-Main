import { useState } from 'react';
import { humanize } from '@/lib/format';
import { UiIcon } from './icon';

/** Status pill. */
export function UiTag({ value = '', severity, rounded = false, className = '', children }) {
  const text = humanize(value);
  const cls = ['ui-tag-host', severity ?? '', rounded ? 'rounded' : '', className].filter(Boolean).join(' ');
  return (
    <span className={cls}>
      {text}
      {children}
    </span>
  );
}

/** Inline message. */
export function UiMessage({
  severity = 'info',
  text = '',
  closable = false,
  visible: controlledVisible,
  onVisibleChange,
  onClose,
  className = '',
  children,
}) {
  const [internalVisible, setInternalVisible] = useState(true);
  const visible = controlledVisible !== undefined ? controlledVisible : internalVisible;
  if (!visible) return null;

  const sev = severity === 'error' ? 'danger' : severity === 'contrast' ? 'secondary' : severity;
  const icon =
    { success: 'check-circle', warn: 'exclamation-circle', danger: 'exclamation-circle', info: 'info-circle', secondary: 'info-circle' }[
      sev
    ] ?? 'info-circle';

  const close = () => {
    if (controlledVisible === undefined) setInternalVisible(false);
    onVisibleChange?.(false);
    onClose?.();
  };

  return (
    <div className={`ui-message-host ${className}`.trim()}>
      <div className={`msg ${sev}`} role={sev === 'danger' ? 'alert' : 'status'}>
        <UiIcon name={icon} />
        <div className="body">
          {text}
          {children}
        </div>
        {closable && (
          <button type="button" className="x" aria-label="Dismiss" onClick={close}>
            <UiIcon name="times" />
          </button>
        )}
      </div>
    </div>
  );
}
