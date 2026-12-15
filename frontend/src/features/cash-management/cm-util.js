import { errorText } from '@/lib/errors';
import { HttpError } from '@/lib/api-client';

/** Query for the statement list: one account, else every account of the legal entity (the API refuses an unfiltered list). Null = nothing to ask for yet. */
export function statementQuery(bankAccountId, legalEntityId) {
  return bankAccountId ? { bankAccountId } : legalEntityId ? { legalEntityId } : null;
}

const round2 = n => Math.round(n * 100) / 100;

/** Status chip severity for a statement line. */
export const lineStatusSeverity = s => (s === 'Reconciled' ? 'success' : s === 'External' ? 'info' : 'warn');

/** Statement header chip: open statements are amber, fully reconciled green. */
export const statementStatusSeverity = s => (s === 'Reconciled' ? 'success' : 'warn');

/** Expected closing = opening + sum of signed line amounts; difference = closing - expected. */
// shortcut: rounds to 2 decimals, 3-decimal currencies need their precision passed in, upgrade when such a currency is enabled
export function balancePreview(opening, closing, amounts) {
  const movement = round2(amounts.reduce((s, a) => s + a, 0));
  const expected = round2(opening + movement);
  const difference = round2(closing - expected);
  return { movement, expected, difference, balanced: difference === 0 };
}

/** Rate is needed when either account is in a currency other than the ledger (functional) currency. */
export const transferRateVisible = (fromCcy, toCcy, functional) => fromCcy !== functional || toCcy !== functional;

/** Cash position difference chip: no statement yet = grey, balanced = green, otherwise amber. */
export const cashDifferenceSeverity = d => (d === null ? 'secondary' : d === 0 ? 'success' : 'warn');

/** Human text for a ProblemDetails body (detail first), falling back to the shared errorText. */
export function problemDetail(e) {
  return e instanceof HttpError && typeof e.error?.detail === 'string' ? e.error.detail : errorText(e);
}

/** Row-level upload errors from a 400 `{ errors: [{row, column, message}] }`, or [] when there are none. */
export function rowErrors(e) {
  return e instanceof HttpError && Array.isArray(e.error?.errors) ? e.error.errors : [];
}
