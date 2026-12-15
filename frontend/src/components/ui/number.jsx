import { useMemo, useState } from 'react';

const AR_DIGITS = '٠١٢٣٤٥٦٧٨٩';

/** Parses user text to a number: accepts Arabic-Indic digits, strips grouping/currency/prefix noise. Empty or unparsable -> null. */
export function parseNumber(text) {
  let s = (text ?? '').replace(/[٠-٩]/g, d => String(AR_DIGITS.indexOf(d))).replace(/٫/g, '.').replace(/٬/g, '');
  const neg = /^[^\d.]*-/.test(s) || /^\(.*\)$/.test(s.trim());
  s = s.replace(/[^\d.]/g, '');
  const i = s.indexOf('.');
  if (i >= 0) s = s.slice(0, i + 1) + s.slice(i + 1).replace(/\./g, '');
  if (!s || s === '.') return null;
  const n = parseFloat(s);
  return Number.isFinite(n) ? (neg ? -n : n) : null;
}

/** Display formatting (grouped, fixed fraction digits, prefix/suffix). */
export function formatNumber(v, o = {}) {
  if (v == null || Number.isNaN(v)) return '';
  const mode = o.mode ?? 'decimal';
  const min = o.min ?? (mode === 'currency' ? 2 : 0);
  const max = Math.max(min, o.max ?? (mode === 'currency' ? 2 : 3));
  const f = new Intl.NumberFormat(o.locale ?? 'en-US', {
    minimumFractionDigits: min,
    maximumFractionDigits: max,
    useGrouping: o.grouping ?? true,
    ...(mode === 'currency' ? { style: 'currency', currency: o.currency ?? 'SAR' } : {}),
  });
  return (o.prefix ?? '') + f.format(v) + (o.suffix ?? '');
}

/** Numeric input. Formatted when idle, raw while editing. Model: number | null. */
export function UiNumber({
  value = null,
  onChange,
  inputId = '',
  ariaLabel = '',
  placeholder = '',
  readonly = false,
  disabled = false,
  minFractionDigits,
  maxFractionDigits,
  min,
  max,
  step = 1,
  useGrouping = true,
  mode = 'decimal',
  currency = 'SAR',
  prefix = '',
  suffix = '',
  locale = 'en-US',
  className = '',
  style,
}) {
  const [focused, setFocused] = useState(false);
  const [text, setText] = useState('');

  const maxDigits = useMemo(
    () =>
      Math.max(
        minFractionDigits ?? (mode === 'currency' ? 2 : 0),
        maxFractionDigits ?? (mode === 'currency' ? 2 : 3),
      ),
    [minFractionDigits, maxFractionDigits, mode],
  );

  const opts = useMemo(
    () => ({
      min: minFractionDigits,
      max: maxFractionDigits,
      grouping: useGrouping,
      mode,
      currency,
      prefix,
      suffix,
      locale,
    }),
    [minFractionDigits, maxFractionDigits, useGrouping, mode, currency, prefix, suffix, locale],
  );

  const display = focused ? text : formatNumber(value, opts);

  const clamp = n => {
    let x = n;
    if (min != null && x < min) x = min;
    if (max != null && x > max) x = max;
    return +x.toFixed(maxDigits);
  };

  const commit = n => {
    if (n !== value) onChange?.(n);
  };

  const onFocus = () => {
    setFocused(true);
    setText(value == null ? '' : String(value));
  };

  const onInput = e => {
    const t = e.target.value.replace(/[^\d.\-٠-٩٫]/g, '');
    setText(t);
    const n = parseNumber(t);
    commit(n == null ? null : +n.toFixed(maxDigits));
  };

  const onBlur = () => {
    const n = parseNumber(text);
    commit(n == null ? null : clamp(n));
    setFocused(false);
  };

  const onKeyDown = e => {
    if (e.key !== 'ArrowUp' && e.key !== 'ArrowDown') return;
    e.preventDefault();
    const base = parseNumber(text) ?? 0;
    const n = clamp(base + (e.key === 'ArrowUp' ? 1 : -1) * step);
    setText(String(n));
    commit(n);
  };

  return (
    <span className={`ui-number ${className}`.trim()} style={style}>
      <input
        className="ui-input"
        type="text"
        inputMode="decimal"
        autoComplete="off"
        role="spinbutton"
        id={inputId || undefined}
        value={display}
        placeholder={placeholder}
        disabled={disabled}
        readOnly={readonly}
        aria-label={ariaLabel || undefined}
        aria-valuenow={value ?? undefined}
        aria-valuemin={min ?? undefined}
        aria-valuemax={max ?? undefined}
        onFocus={onFocus}
        onChange={onInput}
        onBlur={onBlur}
        onKeyDown={onKeyDown}
      />
    </span>
  );
}
