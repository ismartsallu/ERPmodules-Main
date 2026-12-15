import { useRef, useState } from 'react';
import { UiIcon } from './icon';

/** Free-text tags. Enter or comma adds, Backspace on empty input removes the last. Model: string[]. */
export function UiChips({
  value,
  onChange,
  inputId = '',
  placeholder = '',
  ariaLabel = '',
  allowDuplicate = false,
  disabled = false,
  className = '',
  style,
}) {
  const [draft, setDraft] = useState('');
  const boxRef = useRef(null);
  const list = value ?? [];

  const remove = i => onChange?.(list.filter((_, k) => k !== i));

  const add = () => {
    const t = draft.trim().replace(/,$/, '');
    setDraft('');
    if (!t || (!allowDuplicate && list.includes(t))) return;
    onChange?.([...list, t]);
  };

  const onKey = e => {
    if (e.key === 'Enter' || e.key === ',') {
      e.preventDefault();
      add();
    } else if (e.key === 'Backspace' && !draft && list.length) {
      remove(list.length - 1);
    }
  };

  return (
    <div className={`ui-chips ${className}`.trim()} style={style}>
      <div className={`ui-control ${disabled ? 'is-disabled' : ''}`.trim()} onClick={() => boxRef.current?.focus()}>
        {list.map((c, i) => (
          <span key={`${c}-${i}`} className="chip">
            {c}
            {!disabled && (
              <button
                type="button"
                aria-label={`Remove ${c}`}
                onClick={e => {
                  e.stopPropagation();
                  remove(i);
                }}
              >
                <UiIcon name="times" />
              </button>
            )}
          </span>
        ))}
        <input
          ref={boxRef}
          className="ui-chips-input"
          id={inputId || undefined}
          placeholder={list.length ? '' : placeholder}
          disabled={disabled}
          aria-label={ariaLabel || undefined}
          value={draft}
          onChange={e => setDraft(e.target.value)}
          onKeyDown={onKey}
          onBlur={add}
        />
      </div>
    </div>
  );
}
