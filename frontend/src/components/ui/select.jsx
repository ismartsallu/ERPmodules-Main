import { useEffect, useMemo, useRef, useState } from 'react';
import { humanize } from '@/lib/format';
import { UiIcon } from './icon';
import { trackPanel, uid } from './overlay';

const LIMIT = 200;

const same = (a, b) =>
  a === b || (a != null && b != null && typeof a === 'object' && typeof b === 'object' && JSON.stringify(a) === JSON.stringify(b));

/**
 * Dropdown (and multiselect when multiple=true or via UiMultiSelect).
 * Only the first 200 matches are rendered; the rest are reached by typing in the filter box.
 */
export function UiSelect({
  options = [],
  optionLabel,
  optionValue,
  value,
  onChange,
  placeholder = '',
  filter = false,
  showClear = false,
  disabled = false,
  ariaLabel = '',
  inputId = '',
  display = 'comma',
  multiple = false,
  styleClass = '',
  className = '',
  style,
}) {
  const listId = useMemo(() => uid('ui-list'), []);
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState('');
  const [active, setActive] = useState(0);

  const hostRef = useRef(null);
  const anchorRef = useRef(null);
  const triggerRef = useRef(null);
  const panelRef = useRef(null);
  const finRef = useRef(null);
  const typedRef = useRef({ text: '', at: 0 });

  const items = useMemo(
    () =>
      (options ?? []).map(o => {
        const obj = o !== null && typeof o === 'object';
        return {
          label: obj ? String((optionLabel ? o[optionLabel] : o.label) ?? '') : humanize(o),
          value: obj ? (optionValue ? o[optionValue] : !optionLabel && 'value' in o ? o.value : o) : o,
        };
      }),
    [options, optionLabel, optionValue],
  );

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return q ? items.filter(o => o.label.toLowerCase().includes(q)) : items;
  }, [items, query]);

  const visible = useMemo(() => filtered.slice(0, LIMIT), [filtered]);
  const more = filtered.length - visible.length;

  const selected = useMemo(() => {
    if (multiple) {
      const arr = Array.isArray(value) ? value : [];
      return items.filter(o => arr.some(x => same(x, o.value)));
    }
    return value === undefined || (value === null && !items.some(o => o.value === null))
      ? []
      : items.filter(o => same(o.value, value)).slice(0, 1);
  }, [items, value, multiple]);

  const summary = useMemo(
    () => (selected.length > 3 && multiple ? `${selected.length} selected` : selected.map(o => o.label).join(', ')),
    [selected, multiple],
  );

  const optId = i => `${listId}-${i}`;
  const isSel = o => selected.includes(o);

  useEffect(() => {
    if (!open) return undefined;
    const a = anchorRef.current;
    const p = panelRef.current;
    if (a && p) return trackPanel(a, p, { matchWidth: true });
    return undefined;
  }, [open, visible.length]);

  useEffect(() => {
    if (open && filter) finRef.current?.focus();
  }, [open, filter]);

  useEffect(() => {
    if (!open) return undefined;
    const onDocDown = e => {
      if (hostRef.current && !hostRef.current.contains(e.target)) setOpen(false);
    };
    document.addEventListener('pointerdown', onDocDown);
    return () => document.removeEventListener('pointerdown', onDocDown);
  }, [open]);

  const reveal = idx => {
    queueMicrotask(() => hostRef.current?.querySelector(`#${optId(idx)}`)?.scrollIntoView?.({ block: 'nearest' }));
  };

  const show = () => {
    if (disabled) return;
    setQuery('');
    const i = visible.findIndex(o => isSel(o));
    const start = Math.max(i, 0);
    setActive(start);
    setOpen(true);
    reveal(start);
  };

  const close = (refocus = false) => {
    if (!open) return;
    setOpen(false);
    if (refocus) triggerRef.current?.focus();
  };

  const toggle = () => (open ? close() : show());

  const pick = o => {
    if (multiple) {
      const cur = Array.isArray(value) ? value : [];
      const next = isSel(o) ? cur.filter(x => !same(x, o.value)) : [...cur, o.value];
      onChange?.(next);
    } else {
      onChange?.(o.value);
      close(true);
    }
  };

  const clear = () => {
    onChange?.(multiple ? [] : null);
    triggerRef.current?.focus();
  };

  const typeAhead = ch => {
    const now = Date.now();
    const prev = typedRef.current;
    const typed = now - prev.at > 600 ? ch.toLowerCase() : prev.text + ch.toLowerCase();
    typedRef.current = { text: typed, at: now };
    const start = typed.length === 1 ? active + 1 : active;
    for (let j = 0; j < visible.length; j++) {
      const i = (start + j) % visible.length;
      if (visible[i].label.toLowerCase().startsWith(typed)) {
        setActive(i);
        reveal(i);
        return;
      }
    }
  };

  const onKey = e => {
    const n = visible.length;
    const k = e.key;
    if (!open) {
      if (k === 'ArrowDown' || k === 'ArrowUp' || k === 'Enter' || k === ' ') {
        e.preventDefault();
        show();
      }
      return;
    }
    const go = i => {
      e.preventDefault();
      const clamped = Math.min(Math.max(i, 0), n - 1);
      setActive(clamped);
      reveal(clamped);
    };
    if (k === 'ArrowDown') go(active + 1);
    else if (k === 'ArrowUp') go(active - 1);
    else if (k === 'Home' && !filter) go(0);
    else if (k === 'End' && !filter) go(n - 1);
    else if (k === 'Enter' || (k === ' ' && !filter)) {
      e.preventDefault();
      const o = visible[active];
      if (o) pick(o);
    } else if (k === 'Escape') {
      e.preventDefault();
      e.stopPropagation();
      close(true);
    } else if (k === 'Tab') {
      close();
    } else if (!filter && k.length === 1 && !e.ctrlKey && !e.metaKey && !e.altKey) {
      typeAhead(k);
    }
  };

  return (
    <div
      ref={hostRef}
      className={`ui-select ${multiple ? 'ui-multiselect' : ''} ${styleClass} ${className}`.trim()}
      style={style}
      aria-disabled={disabled ? 'true' : undefined}
      onBlur={e => {
        const t = e.relatedTarget;
        if (open && t && hostRef.current && !hostRef.current.contains(t)) close();
      }}
    >
      <div ref={anchorRef} className={`ui-control ${open ? 'is-open' : ''} ${disabled ? 'is-disabled' : ''}`.trim()}>
        <button
          ref={triggerRef}
          type="button"
          className="trigger"
          role="combobox"
          aria-haspopup="listbox"
          id={inputId || undefined}
          disabled={disabled}
          aria-expanded={open}
          aria-controls={open ? listId : undefined}
          aria-label={ariaLabel || undefined}
          aria-activedescendant={open && !filter && visible.length ? optId(active) : undefined}
          onClick={toggle}
          onKeyDown={onKey}
        >
          {selected.length ? (
            multiple && display === 'chip' ? (
              selected.map((s, idx) => (
                <span key={idx} className="chip">
                  {s.label}
                </span>
              ))
            ) : (
              <span className="val">{summary}</span>
            )
          ) : (
            <span className="ph">{placeholder}</span>
          )}
          <UiIcon className="chev" name="chevron-down" />
        </button>
        {showClear && selected.length > 0 && !disabled && (
          <button type="button" className="clear" aria-label="Clear" onClick={clear}>
            <UiIcon name="times" />
          </button>
        )}
      </div>

      {open && (
        <div ref={panelRef} className="panel" popover="manual">
          {filter && (
            <div className="fwrap">
              <UiIcon name="search" />
              <input
                ref={finRef}
                className="finput"
                type="text"
                role="searchbox"
                aria-label="Filter options"
                autoComplete="off"
                aria-controls={listId}
                aria-activedescendant={visible.length ? optId(active) : undefined}
                value={query}
                onChange={e => {
                  setQuery(e.target.value);
                  setActive(0);
                }}
                onKeyDown={onKey}
              />
            </div>
          )}
          <ul
            role="listbox"
            id={listId}
            aria-multiselectable={multiple ? 'true' : undefined}
            aria-label={ariaLabel || placeholder || undefined}
          >
            {visible.length === 0 ? (
              <li className="none">No results</li>
            ) : (
              visible.map((o, i) => (
                <li
                  key={i}
                  role="option"
                  id={optId(i)}
                  className={`${isSel(o) ? 'sel' : ''} ${i === active ? 'act' : ''}`.trim()}
                  aria-selected={isSel(o)}
                  onMouseDown={e => e.preventDefault()}
                  onClick={() => pick(o)}
                  onMouseMove={() => setActive(i)}
                >
                  {multiple && <span className="box">{isSel(o) && <UiIcon name="check" />}</span>}
                  <span className="lbl">{o.label}</span>
                  {!multiple && isSel(o) && <UiIcon name="check" />}
                </li>
              ))
            )}
            {more > 0 && (
              <li className="hint">
                Showing the first {LIMIT} of {filtered.length} — type to filter
              </li>
            )}
          </ul>
        </div>
      )}
    </div>
  );
}

export function UiMultiSelect(props) {
  return <UiSelect {...props} multiple />;
}
