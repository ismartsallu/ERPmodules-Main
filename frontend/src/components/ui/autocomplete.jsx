import { useEffect, useMemo, useRef, useState } from 'react';
import { UiIcon } from './icon';
import { trackPanel, uid } from './overlay';

/**
 * Type-ahead input. The page supplies `suggestions` in response to `completeMethod(query)`.
 */
export function UiAutocomplete({
  value,
  onChange,
  onSelect,
  suggestions = [],
  completeMethod,
  field,
  optionLabel,
  forceSelection = false,
  dropdown = false,
  multiple = false,
  placeholder = '',
  inputId = '',
  ariaLabel = '',
  minLength = 1,
  delay = 250,
  disabled = false,
  styleClass = '',
  className = '',
  style,
}) {
  const listId = useMemo(() => uid('ui-ac'), []);
  const labelOf = o => {
    if (o === null || o === undefined) return '';
    if (typeof o !== 'object') return String(o);
    const k = field ?? optionLabel;
    return String((k ? o[k] : o.label) ?? '');
  };

  const [text, setText] = useState(() => (multiple ? '' : labelOf(value)));
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);

  const hostRef = useRef(null);
  const anchorRef = useRef(null);
  const panelRef = useRef(null);
  const boxRef = useRef(null);
  const timerRef = useRef(null);

  const list = Array.isArray(value) ? value : [];
  const shown = open && (suggestions?.length ?? 0) > 0;

  // Sync external value changes when not multiple
  useEffect(() => {
    if (!multiple) setText(labelOf(value));
  }, [value, multiple, field, optionLabel]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (!shown) return undefined;
    const a = anchorRef.current;
    const p = panelRef.current;
    if (a && p) return trackPanel(a, p, { matchWidth: true });
    return undefined;
  }, [shown, suggestions?.length]);

  useEffect(() => {
    const onDocDown = e => {
      if (open && hostRef.current && !hostRef.current.contains(e.target)) setOpen(false);
    };
    document.addEventListener('pointerdown', onDocDown);
    return () => document.removeEventListener('pointerdown', onDocDown);
  }, [open]);

  useEffect(() => () => clearTimeout(timerRef.current), []);

  const onInput = t => {
    setText(t);
    if (!multiple && !forceSelection) onChange?.(t === '' ? null : t);
    clearTimeout(timerRef.current);
    if (t.trim().length < minLength) {
      setOpen(false);
      return;
    }
    timerRef.current = setTimeout(() => {
      setActive(0);
      setOpen(true);
      completeMethod?.(t.trim());
    }, delay);
  };

  const dd = () => {
    clearTimeout(timerRef.current);
    setOpen(true);
    completeMethod?.('');
  };

  const pick = s => {
    clearTimeout(timerRef.current);
    if (multiple) {
      if (!list.some(x => labelOf(x) === labelOf(s))) onChange?.([...list, s]);
      setText('');
    } else {
      onChange?.(s);
      setText(labelOf(s));
    }
    setOpen(false);
    onSelect?.(s);
  };

  const removeAt = i => onChange?.(list.filter((_, k) => k !== i));

  const onKey = e => {
    const n = suggestions?.length ?? 0;
    if (e.key === 'ArrowDown') {
      e.preventDefault();
      if (!shown) dd();
      else if (n > 0) setActive((active + 1) % n);
    } else if (e.key === 'ArrowUp' && shown) {
      e.preventDefault();
      if (n > 0) setActive((active - 1 + n) % n);
    } else if (e.key === 'Enter' && shown) {
      e.preventDefault();
      if (suggestions[active] !== undefined) pick(suggestions[active]);
    } else if (e.key === 'Escape' && open) {
      e.stopPropagation();
      setOpen(false);
    } else if (e.key === 'Backspace' && multiple && !text && list.length) {
      removeAt(list.length - 1);
    } else if (e.key === 'Tab') {
      setOpen(false);
    }
  };

  const onBlur = () => {
    if (forceSelection && !multiple && text !== labelOf(value)) {
      setText('');
      onChange?.(null);
    }
  };

  return (
    <div ref={hostRef} className={`ui-autocomplete ${styleClass} ${className}`.trim()} style={style}>
      <div
        ref={anchorRef}
        className={`ui-control ${disabled ? 'is-disabled' : ''}`.trim()}
        onClick={() => boxRef.current?.focus()}
      >
        {multiple &&
          list.map((v, i) => (
            <span key={i} className="chip">
              {labelOf(v)}
              {!disabled && (
                <button
                  type="button"
                  aria-label={`Remove ${labelOf(v)}`}
                  onClick={e => {
                    e.stopPropagation();
                    removeAt(i);
                  }}
                >
                  <UiIcon name="times" />
                </button>
              )}
            </span>
          ))}
        <input
          ref={boxRef}
          type="text"
          role="combobox"
          aria-autocomplete="list"
          autoComplete="off"
          id={inputId || undefined}
          placeholder={multiple && list.length ? '' : placeholder}
          disabled={disabled}
          aria-label={ariaLabel || undefined}
          aria-expanded={shown}
          aria-controls={shown ? listId : undefined}
          aria-activedescendant={shown ? `${listId}-${active}` : undefined}
          value={text}
          onChange={e => onInput(e.target.value)}
          onKeyDown={onKey}
          onBlur={onBlur}
        />
        {dropdown && !disabled && (
          <button type="button" className="dd" tabIndex={-1} aria-label="Show suggestions" onClick={dd}>
            <UiIcon name="chevron-down" />
          </button>
        )}
      </div>
      {shown && (
        <div ref={panelRef} className="panel" popover="manual">
          <ul role="listbox" id={listId} aria-label={ariaLabel || placeholder || 'Suggestions'}>
            {suggestions.map((s, i) => (
              <li
                key={i}
                role="option"
                id={`${listId}-${i}`}
                className={i === active ? 'act' : undefined}
                aria-selected={i === active}
                onMouseDown={e => e.preventDefault()}
                onClick={() => pick(s)}
                onMouseMove={() => setActive(i)}
              >
                {labelOf(s)}
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}
