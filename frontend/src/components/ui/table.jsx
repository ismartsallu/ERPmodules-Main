import { useCallback, useMemo, useState } from 'react';
import { UiIcon } from './icon';

/** Rotating ring. */
export function UiSpinner({ size = '1.5rem', className = '', style }) {
  return (
    <span
      className={`ui-spinner ${className}`.trim()}
      role="status"
      aria-label="Loading"
      style={{ width: size, height: size, ...style }}
    />
  );
}

/** Scroll container for a `.ui-table` with a loading overlay. */
export function UiTableWrap({ loading = false, maxHeight = null, className = '', children }) {
  return (
    <div className={`ui-table-wrap-host ${className}`.trim()}>
      <div
        className="ui-table-wrap"
        style={maxHeight ? { maxHeight } : undefined}
        aria-busy={loading ? 'true' : undefined}
      >
        {children}
      </div>
      {loading && (
        <div className="veil">
          <UiSpinner />
        </div>
      )}
    </div>
  );
}

/** Pure client-side sort. Strings compare numerically-aware (A2 < A10), null/undefined last. `field` may be a path ('a.b'). */
export function sortRows(rows, field, dir = 1) {
  if (!field || !dir) return [...rows];
  const get = r => field.split('.').reduce((o, k) => o?.[k], r);
  return [...rows].sort((a, b) => {
    const x = get(a), y = get(b);
    if (x == null && y == null) return 0;
    if (x == null) return 1;
    if (y == null) return -1;
    const c =
      typeof x === 'number' && typeof y === 'number'
        ? x - y
        : typeof x === 'boolean'
          ? Number(x) - Number(y)
          : String(x).localeCompare(String(y), undefined, { numeric: true, sensitivity: 'base' });
    return c * dir;
  });
}

/** React hook for table sorting. Click cycles asc -> desc -> none. */
export function useTableSort(initialField = null, initialDir = 1) {
  const [state, setState] = useState({
    field: initialField,
    dir: initialField ? initialDir : 0,
  });

  const toggle = useCallback(field => {
    setState(s => {
      if (s.field !== field) return { field, dir: 1 };
      if (s.dir === 1) return { field, dir: -1 };
      return { field: null, dir: 0 };
    });
  }, []);

  const dirOf = useCallback(field => (state.field === field ? state.dir : 0), [state.field, state.dir]);
  const apply = useCallback(rows => sortRows(rows, state.field, state.dir), [state.field, state.dir]);

  return useMemo(
    () => ({ field: state.field, dir: state.dir, toggle, dirOf, apply }),
    [state.field, state.dir, toggle, dirOf, apply],
  );
}

/** Sortable table header: <UiSortable field="code" sort={sort}>Code</UiSortable> */
export function UiSortable({ field, sort, className = '', children, ...rest }) {
  const dir = sort.dirOf(field);
  const toggle = () => sort.toggle(field);
  return (
    <th
      tabIndex={0}
      className={`ui-sortable ${className}`.trim()}
      aria-sort={dir === 1 ? 'ascending' : dir === -1 ? 'descending' : 'none'}
      onClick={toggle}
      onKeyDown={e => {
        if (e.key === 'Enter') toggle();
        else if (e.key === ' ') {
          e.preventDefault();
          toggle();
        }
      }}
      {...rest}
    >
      {children}
      <UiIcon name={dir === 1 ? 'sort-up' : dir === -1 ? 'sort-down' : 'sort'} className={dir !== 0 ? 'on' : ''} />
    </th>
  );
}

/** Slice helper for client-side paging. */
export function paginate(rows, page, pageSize) {
  return rows.slice(page * pageSize, page * pageSize + pageSize);
}

/** Paginator. `page` is 0-based. */
export function UiPaginator({
  total = 0,
  page = 0,
  pageSize = 20,
  pageSizes = [10, 20, 50, 100],
  onPageChange,
  onPageSizeChange,
}) {
  const pages = Math.max(1, Math.ceil(total / Math.max(1, pageSize)));
  const from = total ? page * pageSize + 1 : 0;
  const to = Math.min(total, (page + 1) * pageSize);

  const go = p => onPageChange?.(Math.min(Math.max(0, p), pages - 1));
  const setSize = v => {
    onPageSizeChange?.(+v);
    onPageChange?.(0);
  };

  return (
    <div className="ui-paginator-host">
      <span className="size">
        <span>Rows</span>
        <select className="ui-input" aria-label="Rows per page" value={pageSize} onChange={e => setSize(e.target.value)}>
          {pageSizes.map(s => (
            <option key={s} value={s}>
              {s}
            </option>
          ))}
        </select>
      </span>
      <span className="range" aria-live="polite">
        {from}–{to} of {total}
      </span>
      <span className="nav" role="group" aria-label="Pagination">
        <button type="button" aria-label="First page" disabled={page <= 0} onClick={() => go(0)}>
          <UiIcon name="angle-double-left" />
        </button>
        <button type="button" aria-label="Previous page" disabled={page <= 0} onClick={() => go(page - 1)}>
          <UiIcon name="chevron-left" />
        </button>
        <span className="pg">
          {page + 1} / {pages}
        </span>
        <button type="button" aria-label="Next page" disabled={page >= pages - 1} onClick={() => go(page + 1)}>
          <UiIcon name="chevron-right" />
        </button>
        <button type="button" aria-label="Last page" disabled={page >= pages - 1} onClick={() => go(pages - 1)}>
          <UiIcon className="last" name="angle-double-left" />
        </button>
      </span>
    </div>
  );
}
