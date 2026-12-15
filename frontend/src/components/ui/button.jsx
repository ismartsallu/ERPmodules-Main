import { UiIcon } from './icon';
import { UiSpinner } from './table';

export function UiButton({
  label = '',
  icon = '',
  iconPos = 'left',
  severity = 'primary',
  outlined = false,
  text = false,
  rounded = false,
  size,
  loading = false,
  disabled = false,
  type = 'button',
  ariaLabel = '',
  styleClass = '',
  className = '',
  badge = '',
  onClick,
  style,
  ...rest
}) {
  const iconKey = icon.trim().replace(/^(pi\s+)?pi-/, '');
  const block = /\bw-full\b/.test(styleClass) || /\bw-full\b/.test(className);
  const cls = [
    'ui-btn',
    severity && severity !== 'primary' ? severity : '',
    outlined ? 'outlined' : '',
    text ? 'text' : '',
    rounded ? 'rounded' : '',
    size === 'small' ? 'sm' : size === 'large' ? 'lg' : '',
    !label ? 'icon-only' : '',
    iconPos === 'right' ? 'right' : '',
    styleClass,
  ]
    .filter(Boolean)
    .join(' ');

  return (
    <span className={`ui-button-host ${block ? 'ui-block' : ''} ${className}`.trim()} style={style}>
      <button
        className={cls}
        type={type}
        disabled={disabled || loading}
        aria-busy={loading ? 'true' : undefined}
        aria-label={ariaLabel || undefined}
        onClick={onClick}
        {...rest}
      >
        {loading ? <UiSpinner size="1em" /> : iconKey ? <UiIcon name={iconKey} /> : null}
        {label ? <span>{label}</span> : null}
        {badge !== '' && badge != null ? (
          <span className={`badge ${badge === '.' ? 'dot' : ''}`.trim()} aria-hidden="true">
            {badge === '.' ? '' : badge}
          </span>
        ) : null}
      </button>
    </span>
  );
}
