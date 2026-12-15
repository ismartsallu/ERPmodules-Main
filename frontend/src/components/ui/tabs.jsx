import React, { createContext, useContext, useMemo, useState } from 'react';
import { UiIcon } from './icon';
import { uid } from './overlay';

const TabsCtx = createContext(null);

function collectTabs(children) {
  const out = [];
  React.Children.forEach(children, child => {
    if (!React.isValidElement(child)) return;
    if (child.type === React.Fragment) {
      out.push(...collectTabs(child.props.children));
    } else if (child.type === UiTab) {
      out.push(child);
    }
  });
  return out;
}

/** One tab; its content renders only while active. */
export function UiTab({ value, children }) {
  const ctx = useContext(TabsCtx);
  const meta = ctx?.metaByValue.get(value);
  const active = ctx?.current === value;
  return (
    <div
      className="ui-tab-panel"
      role="tabpanel"
      hidden={!active}
      id={meta?.panelId}
      aria-labelledby={meta?.tabId}
    >
      {active ? children : null}
    </div>
  );
}

/** Tab strip + panels. `value` is the active tab's value (controlled or uncontrolled). */
export function UiTabs({ value: controlledValue, onValueChange, children }) {
  const tabEls = collectTabs(children);
  const [internalValue, setInternalValue] = useState(() => tabEls.find(t => !t.props.disabled)?.props.value);
  const value = controlledValue !== undefined ? controlledValue : internalValue;

  const setValue = v => {
    if (controlledValue === undefined) setInternalValue(v);
    onValueChange?.(v);
  };

  const tabs = useMemo(
    () =>
      tabEls.map(t => ({
        value: t.props.value,
        label: t.props.label ?? '',
        icon: t.props.icon ?? '',
        disabled: !!t.props.disabled,
        tabId: uid('ui-tab'),
        panelId: uid('ui-panel'),
      })),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [tabEls.map(t => `${t.props.value}|${t.props.label}|${t.props.icon}|${!!t.props.disabled}`).join(';;')],
  );

  const current = useMemo(() => {
    if (tabs.some(t => t.value === value)) return value;
    return tabs.find(t => !t.disabled)?.value;
  }, [tabs, value]);

  const metaByValue = useMemo(() => {
    const m = new Map();
    for (const t of tabs) m.set(t.value, t);
    return m;
  }, [tabs]);

  const onKey = e => {
    const on = tabs.filter(t => !t.disabled);
    if (!on.length) return;
    const i = on.findIndex(t => t.value === current);
    const dir = getComputedStyle(e.currentTarget).direction === 'rtl' ? -1 : 1;
    const next =
      e.key === 'ArrowRight' || e.key === 'ArrowLeft'
        ? on[(i + (e.key === 'ArrowRight' ? 1 : -1) * dir + on.length) % on.length]
        : e.key === 'Home'
          ? on[0]
          : e.key === 'End'
            ? on[on.length - 1]
            : null;
    if (!next) return;
    e.preventDefault();
    setValue(next.value);
    queueMicrotask(() => document.getElementById(next.tabId)?.focus());
  };

  return (
    <TabsCtx.Provider value={{ current, metaByValue }}>
      <div className="ui-tabs-host">
        <div className="list" role="tablist" onKeyDown={onKey}>
          {tabs.map(t => {
            const active = t.value === current;
            return (
              <button
                key={String(t.value)}
                type="button"
                role="tab"
                id={t.tabId}
                aria-selected={active}
                aria-controls={t.panelId}
                tabIndex={active ? 0 : -1}
                disabled={t.disabled}
                onClick={() => setValue(t.value)}
              >
                {t.icon && <UiIcon name={t.icon} />}
                {t.label}
              </button>
            );
          })}
        </div>
        {children}
      </div>
    </TabsCtx.Provider>
  );
}
