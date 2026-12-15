import { http } from '@/lib/api-client';

/** Aging buckets in API order (Current, 1-30, 31-60, 61-90, 90+) with the CSS variable each one is drawn in. */
export const AGING_BUCKETS = [
  { label: 'Current', color: 'var(--ui-success)' },
  { label: '1-30', color: 'var(--ui-info)' },
  { label: '31-60', color: 'var(--ui-warn)' },
  { label: '61-90', color: 'var(--ui-red-400)' },
  { label: '90+', color: 'var(--ui-danger)' },
];

export function todayIso() {
  return new Date().toISOString().slice(0, 10);
}

export function ledgerOptions() {
  return http.get('/api/org/ledgers');
}

export function ouOptions() {
  return http.get('/api/org/operating-units');
}

/** Type-ahead supplier search (PO supplier master; the list endpoint returns { total, rows }). */
export async function searchSuppliers(q) {
  const r = await http.get('/api/po/suppliers', { params: { q, take: '15' } });
  return r.rows.map(s => ({ ...s, label: `${s.number} ${s.name}` }));
}
