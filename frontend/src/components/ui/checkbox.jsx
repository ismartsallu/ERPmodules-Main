/**
 * Checkbox.
 * Boolean mode: <UiCheckbox inputId="a" checked={flag} onChange={setFlag} label="..." />
 * Array mode:   <UiCheckbox values={picked} value="x" onChange={setPicked} label="X" />
 */
export function UiCheckbox({
  inputId = '',
  checked,
  values,
  value,
  binary = false,
  label = '',
  ariaLabel = '',
  disabled = false,
  onChange,
  onBlur,
  className = '',
}) {
  const multi = value !== undefined && !binary && Array.isArray(values);
  const isChecked = multi ? values.includes(value) : !!(checked ?? value);

  const toggle = on => {
    if (multi) {
      onChange?.(on ? [...values, value] : values.filter(v => v !== value));
    } else {
      onChange?.(on);
    }
  };

  return (
    <span className={`ui-checkbox ${className}`.trim()}>
      <label>
        <input
          type="checkbox"
          id={inputId || undefined}
          checked={isChecked}
          disabled={disabled}
          aria-label={ariaLabel || undefined}
          onChange={e => toggle(e.target.checked)}
          onBlur={onBlur}
        />
        {label ? <span>{label}</span> : null}
      </label>
    </span>
  );
}

/** Toggle switch (boolean model). */
export function UiSwitch({
  inputId = '',
  checked = false,
  label = '',
  ariaLabel = '',
  disabled = false,
  onChange,
  onBlur,
  className = '',
}) {
  return (
    <span className={`ui-switch ${className}`.trim()}>
      <label>
        <input
          type="checkbox"
          role="switch"
          id={inputId || undefined}
          checked={!!checked}
          disabled={disabled}
          aria-label={ariaLabel || undefined}
          onChange={e => onChange?.(e.target.checked)}
          onBlur={onBlur}
        />
        {label ? <span>{label}</span> : null}
      </label>
    </span>
  );
}
