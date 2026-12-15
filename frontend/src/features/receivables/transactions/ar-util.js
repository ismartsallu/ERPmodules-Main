export const AR_CLASSES = [
  { label: 'Invoice', value: 'Invoice' },
  { label: 'Credit memo', value: 'CreditMemo' },
  { label: 'Debit memo', value: 'DebitMemo' },
];
export const AR_STATUSES = ['Draft', 'Complete', 'Cancelled'];
export const AR_DUE_STATUSES = ['Open', 'PartiallyPaid', 'Closed'];
export const ZATCA_KINDS = [
  { label: 'Standard (B2B)', value: 'Standard' },
  { label: 'Simplified (B2C)', value: 'Simplified' },
];

export const classLabel = c => AR_CLASSES.find(x => x.value === c)?.label ?? c;

export const arSeverity = s =>
  s === 'Complete' || s === 'Closed' || s === 'Cleared' || s === 'Reported'
    ? 'success'
    : s === 'Cancelled' || s === 'Rejected' || s === 'Failed'
      ? 'danger'
      : s === 'PartiallyPaid' || s === 'Pending'
        ? 'warn'
        : 'secondary';

export const round2 = v => Math.round((v + Number.EPSILON) * 100) / 100;

/** Client-side preview of a line; the server recalculates with the tax engine on save. Credit memo amounts are shown negative, as stored. */
export function previewLine(cls, qty, price, taxCode, defaultTax) {
  const net = round2((qty ?? 0) * (price ?? 0)) * (cls === 'CreditMemo' ? -1 : 1);
  const code = (taxCode || defaultTax || 'VAT15').toUpperCase();
  return { amount: net, tax: round2((net * (code === 'VAT15' ? 15 : 0)) / 100) };
}

/** Due date preview: transaction date plus the term's due days (no time zone drift). */
export function addDays(date, days) {
  const d = new Date(date + 'T00:00:00Z');
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
}

/** KSA VAT: 15 digits, starting and ending with 3. Same rule as the server. */
export const isKsaVat = v => !!v && /^3[0-9]{13}3$/.test(v.trim());
