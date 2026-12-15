const ACRONYMS = new Set(['ID', 'VAT', 'WHT', 'GL', 'AP', 'AR', 'PO', 'HR', 'OU', 'CM', 'GOSI', 'EOSB', 'WPS', 'IBAN', 'SIF', 'CSV', 'UOM', 'FX']);
const word = (w, first) => {
  const up = w.toUpperCase();
  if (ACRONYMS.has(up)) return up;
  const low = w.toLowerCase();
  return first ? low.charAt(0).toUpperCase() + low.slice(1) : low;
};

/**
 * Enum / code value -> readable label: PendingApproval -> "Pending approval", NationalId -> "National ID",
 * GL_JOURNAL -> "GL journal". Anything that is not an identifier is returned as is.
 */
export function humanize(v) {
  if (v == null) return '';
  const s = String(v);
  if (!/^[A-Za-z][A-Za-z0-9_]*$/.test(s)) return s;
  const parts = s.includes('_') ? s.split('_').filter(Boolean) : s.split(/(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])/);
  if (parts.length < 2) return s;
  return parts.map((w, i) => word(w, i === 0)).join(' ');
}

/** ISO timestamp -> "yyyy-MM-dd HH:mm" (Riyadh time, matching the date-only "yyyy-MM-dd" used in tables). */
export function formatDateTime(v) {
  if (!v) return '';
  const d = typeof v === 'string' ? new Date(v) : v;
  if (Number.isNaN(d.getTime())) return String(v);
  return d.toLocaleString('sv-SE', { timeZone: 'Asia/Riyadh', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' });
}

export const label = humanize;
export const dt = formatDateTime;
export const fmtDateTime = formatDateTime;

/** Angular DecimalPipe equivalent: fmtNumber(val, '1.2-2') or fmtNumber(val). */
export function fmtNumber(v, digitsInfo) {
  if (v == null || v === '' || Number.isNaN(Number(v))) return '';
  const n = Number(v);
  if (!digitsInfo) return new Intl.NumberFormat('en-US').format(n);
  const m = String(digitsInfo).match(/^(\d+)\.(\d+)-(\d+)$/);
  if (!m) return new Intl.NumberFormat('en-US').format(n);
  return new Intl.NumberFormat('en-US', {
    minimumIntegerDigits: Number(m[1]),
    minimumFractionDigits: Number(m[2]),
    maximumFractionDigits: Math.max(Number(m[2]), Number(m[3])),
  }).format(n);
}

const MONTHS_SHORT = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

/** Angular DatePipe equivalent for 'short', 'yyyy-MM-dd', 'MMM d, HH:mm'. */
export function fmtDate(v, pattern = 'short') {
  if (!v) return '';
  const d = typeof v === 'string' ? new Date(v) : v;
  if (Number.isNaN(d.getTime())) return String(v);
  if (pattern === 'yyyy-MM-dd') {
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  }
  if (pattern === 'MMM d, HH:mm') {
    return `${MONTHS_SHORT[d.getMonth()]} ${d.getDate()}, ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
  }
  if (pattern === 'short') {
    return d.toLocaleString('en-US', { dateStyle: 'short', timeStyle: 'short' });
  }
  return d.toLocaleString('en-US');
}
