import { errorText } from '@/lib/errors';
import { HttpError, http } from '@/lib/api-client';

export const r2 = v => Math.round((v + Number.EPSILON) * 100) / 100;

/** Client preview of the server's rule: WHT and discount are proportional to the portion paid; discount only on or before the discount date. */
export function calcPortion(row, portion, paymentDate) {
  const wht = row.amount ? r2((row.whtAmount * portion) / row.amount) : 0;
  const disc =
    row.amount && row.discountAmount && row.discountDate && paymentDate <= row.discountDate
      ? r2((row.discountAmount * portion) / row.amount)
      : 0;
  return { wht, disc, cash: r2(portion - wht - disc) };
}

export const paymentSeverity = s => (s === 'Cleared' ? 'success' : s === 'Voided' ? 'danger' : 'info');
export const batchSeverity = s => (s === 'Confirmed' ? 'success' : s === 'Cancelled' ? 'secondary' : 'warn');
export const METHODS = ['BankTransfer', 'Cheque', 'Cash'];
export const today = () => new Date().toISOString().slice(0, 10);

export const loadOus = () => http.get('/api/org/operating-units');
export const loadBanks = ouId => http.get('/api/ap/payment-bank-accounts', { params: { ouId: String(ouId) } });

export async function searchSuppliers(q) {
  const r = await http.get('/api/po/suppliers', { params: { q, status: 'Active', take: '15' } });
  return r.rows.map(s => ({ ...s, label: `${s.number} - ${s.name}` }));
}

/** Saves a downloaded blob through a temporary link. */
export function saveBlob(blob, fileName) {
  const url = URL.createObjectURL(blob);
  const link = Object.assign(document.createElement('a'), { href: url, download: fileName });
  link.click();
  URL.revokeObjectURL(url);
}

/** Error text for requests made with responseType 'blob', where the ProblemDetails body arrives as a Blob. */
export async function blobErrorText(e) {
  if (e instanceof HttpError && e.error instanceof Blob) {
    try {
      const p = JSON.parse(await e.error.text());
      if (p?.title) return p.title;
    } catch {
      /* not JSON */
    }
  }
  return errorText(e);
}
