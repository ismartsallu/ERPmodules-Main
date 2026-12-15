import { useEffect, useMemo, useRef } from 'react';
import { UiIcon } from './icon';
import { uid } from './overlay';

let locks = 0;
const lockScroll = on => {
  locks = Math.max(0, locks + (on ? 1 : -1));
  document.documentElement.style.overflow = locks ? 'hidden' : '';
};

/**
 * Dialog on native <dialog> (focus trap, Esc, top layer).
 */
export function UiDialog({
  visible = false,
  onVisibleChange,
  header = '',
  modal = true,
  width = '32rem',
  closable = true,
  dismissableMask = false,
  onHide,
  footer,
  children,
}) {
  const titleId = useMemo(() => uid('ui-dlg'), []);
  const dlgRef = useRef(null);
  const lockedRef = useRef(false);
  const onVisibleChangeRef = useRef(onVisibleChange);
  const onHideRef = useRef(onHide);
  onVisibleChangeRef.current = onVisibleChange;
  onHideRef.current = onHide;

  const release = () => {
    if (lockedRef.current) {
      lockedRef.current = false;
      lockScroll(false);
    }
  };

  useEffect(() => {
    const el = dlgRef.current;
    if (!el) return;
    if (visible && !el.open) {
      if (modal && typeof el.showModal === 'function') el.showModal();
      else if (typeof el.show === 'function') el.show();
      else el.setAttribute('open', '');
      if (modal && !lockedRef.current) {
        lockedRef.current = true;
        lockScroll(true);
      }
      queueMicrotask(() =>
        el
          .querySelector('.body input:not([type=hidden]):not([disabled]), .body textarea:not([disabled]), .body select:not([disabled]), .body .trigger:not([disabled])')
          ?.focus(),
      );
    } else if (!visible && el.open) {
      if (typeof el.close === 'function') el.close();
      else el.removeAttribute('open');
      release();
    }
  }, [visible, modal]);

  useEffect(() => () => release(), []);

  const hide = () => {
    const el = dlgRef.current;
    onVisibleChangeRef.current?.(false);
    if (el && el.open) {
      if (typeof el.close === 'function') el.close();
      else {
        el.removeAttribute('open');
        release();
        onHideRef.current?.();
      }
    }
  };

  return (
    <div className="ui-dialog-host">
      <dialog
        ref={dlgRef}
        style={{ width }}
        aria-labelledby={titleId}
        onClose={() => {
          onVisibleChangeRef.current?.(false);
          release();
          onHideRef.current?.();
        }}
        onCancel={e => {
          if (!closable) e.preventDefault();
        }}
        onClick={e => {
          if (dismissableMask && e.target === dlgRef.current) hide();
        }}
      >
        <header>
          <h2 id={titleId}>{header}</h2>
          {closable && (
            <button type="button" className="x" aria-label="Close" onClick={hide}>
              <UiIcon name="times" />
            </button>
          )}
        </header>
        <div className="body">{children}</div>
        <div className="foot">{footer}</div>
      </dialog>
    </div>
  );
}
