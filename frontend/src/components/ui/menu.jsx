import { forwardRef, useEffect, useImperativeHandle, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { UiIcon } from './icon';
import { trackPanel } from './overlay';

function useAnchoredPanel() {
  const [open, setOpen] = useState(false);
  const hostRef = useRef(null);
  const panelRef = useRef(null);
  const anchorRef = useRef(null);

  useEffect(() => {
    if (!open) return undefined;
    const p = panelRef.current;
    const a = anchorRef.current;
    if (p && a) return trackPanel(a, p);
    return undefined;
  }, [open]);

  useEffect(() => {
    if (!open) return undefined;
    const onDocDown = e => {
      const t = e.target;
      if (hostRef.current && !hostRef.current.contains(t) && !anchorRef.current?.contains(t)) {
        setOpen(false);
      }
    };
    const onKeyDown = e => {
      if (e.key === 'Escape') {
        e.stopPropagation();
        setOpen(false);
        anchorRef.current?.focus();
      }
    };
    document.addEventListener('pointerdown', onDocDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('pointerdown', onDocDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  const target = e => (e?.currentTarget instanceof HTMLElement ? e.currentTarget : e?.target);
  const show = e => {
    anchorRef.current = target(e);
    setOpen(true);
  };
  const hide = () => setOpen(false);
  const toggle = e => {
    const t = target(e);
    if (open && anchorRef.current === t) hide();
    else show(e);
  };

  return { open, hostRef, panelRef, anchorRef, show, hide, toggle };
}

/** Popup menu. Ref provides toggle(e), show(e), hide(). */
export const UiMenu = forwardRef(function UiMenu({ items = [], model }, ref) {
  const navigate = useNavigate();
  const { open, hostRef, panelRef, anchorRef, show, hide, toggle } = useAnchoredPanel();
  const list = useMemo(() => (model ?? items).filter(i => i.visible !== false), [model, items]);

  useImperativeHandle(ref, () => ({ show, hide, toggle }));

  useEffect(() => {
    if (open) {
      queueMicrotask(() => hostRef.current?.querySelector('button.mi:not(:disabled)')?.focus());
    }
  }, [open, hostRef]);

  const run = (it, e) => {
    hide();
    anchorRef.current?.focus();
    it.command?.({ originalEvent: e, item: it });
    if (it.routerLink) {
      const url = Array.isArray(it.routerLink) ? it.routerLink.join('/') : it.routerLink;
      navigate(url);
    }
  };

  const onKey = e => {
    const btns = [...(hostRef.current?.querySelectorAll('button.mi:not(:disabled)') ?? [])];
    const i = btns.indexOf(document.activeElement);
    if (e.key === 'ArrowDown') btns[(i + 1) % btns.length]?.focus();
    else if (e.key === 'ArrowUp') btns[(i - 1 + btns.length) % btns.length]?.focus();
    else if (e.key === 'Home') btns[0]?.focus();
    else if (e.key === 'End') btns[btns.length - 1]?.focus();
    else if (e.key === 'Tab') return hide();
    else return;
    e.preventDefault();
  };

  return (
    <div ref={hostRef} className="ui-menu-host">
      {open && (
        <div ref={panelRef} className="panel" popover="manual" role="menu" onKeyDown={onKey}>
          {list.map((it, idx) =>
            it.separator ? (
              <hr key={idx} role="separator" />
            ) : it.disabled && !it.command && !it.routerLink ? (
              <div key={idx} className={`mi ${it.styleClass ?? ''}`.trim()}>
                {it.icon && <UiIcon name={it.icon} />}
                {it.label}
              </div>
            ) : (
              <button
                key={idx}
                type="button"
                role="menuitem"
                className={`mi ${it.styleClass ?? ''}`.trim()}
                disabled={it.disabled}
                onClick={e => run(it, e)}
              >
                {it.icon && <UiIcon name={it.icon} />}
                {it.label}
              </button>
            ),
          )}
        </div>
      )}
    </div>
  );
});

/** Floating panel with arbitrary content. Ref provides toggle(e), show(e), hide(). */
export const UiPopover = forwardRef(function UiPopover({ styleClass = '', className = '', children }, ref) {
  const { open, hostRef, panelRef, show, hide, toggle } = useAnchoredPanel();
  useImperativeHandle(ref, () => ({ show, hide, toggle }));

  return (
    <div ref={hostRef} className={`ui-popover-host ${className}`.trim()}>
      {open && (
        <div ref={panelRef} className={`panel ${styleClass}`.trim()} popover="manual" role="dialog">
          {children}
        </div>
      )}
    </div>
  );
});
