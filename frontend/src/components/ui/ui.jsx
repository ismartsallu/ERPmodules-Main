import { UiIcon } from './icon';

/** Page title row. */
export function PageHeader({ title, subtitle = '', children }) {
  return (
    <header className="page-head">
      <div className="page-head-text">
        <h2>{title}</h2>
        {subtitle ? <p className="page-sub">{subtitle}</p> : null}
      </div>
      <div className="page-actions">{children}</div>
    </header>
  );
}

/** KPI tile. */
export function StatCard({ label, value = '–', icon = 'chart-bar', hint = '' }) {
  return (
    <div className="stat-card">
      <span className="stat-icon" aria-hidden="true">
        <UiIcon name={icon} />
      </span>
      <div>
        <div className="stat-label">{label}</div>
        <div className="stat-value">{value}</div>
        {hint ? <div className="stat-hint">{hint}</div> : null}
      </div>
    </div>
  );
}

/** Empty state block. */
export function EmptyState({ title = 'Nothing here yet', message = '', icon = 'inbox', children }) {
  return (
    <div className="empty-state">
      <UiIcon name={icon} />
      <strong>{title}</strong>
      {message ? <span>{message}</span> : null}
      {children}
    </div>
  );
}

export const UiEmptyState = EmptyState;
