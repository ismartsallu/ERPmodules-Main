import { errorText } from '@/lib/errors';
import { HttpError, http } from '@/lib/api-client';

export const runSeverity = (s) =>
  s === 'Paid'
    ? 'success'
    : s === 'Posted'
      ? 'info'
      : s === 'Approved'
        ? 'primary'
        : s === 'Cancelled'
          ? 'danger'
          : s === 'Calculated'
            ? 'warn'
            : 'secondary';

export const resultSeverity = (s) => (s === 'Error' ? 'danger' : s === 'Warning' ? 'warn' : 'success');

export const today = () => new Date().toISOString().slice(0, 10);

export const KINDS = ['Earning', 'Deduction'];

export const CATEGORIES = [
  'Basic',
  'Housing',
  'Transport',
  'OtherAllowance',
  'Overtime',
  'ShiftDifferential',
  'LeaveSalary',
  'Bonus',
  'Commission',
  'Gosi',
  'Loan',
  'Absence',
  'UnpaidLeave',
  'OtherDeduction',
];

export const loadEmployees = () => http.get('/api/payroll/employees');

/** GL accounts of the chart used by the ledger of the legal entity (or the first chart when none is given). */
export async function loadAccounts(legalEntityId) {
  try {
    const ledgers = await http.get('/api/org/ledgers');
    const coaId = (ledgers.find((l) => l.legalEntityId === legalEntityId && l.coaId) ?? ledgers.find((l) => l.coaId))?.coaId;
    if (!coaId) return [];
    const rows = await http.get('/api/gl/combinations', { params: { coaId } });
    return rows.map((r) => ({ label: r.code, value: r.id }));
  } catch {
    return [];
  }
}

/** Saves a downloaded blob through a temporary link. */
export function saveBlob(blob, fileName) {
  const url = URL.createObjectURL(blob);
  const link = Object.assign(document.createElement('a'), { href: url, download: fileName });
  link.click();
  URL.revokeObjectURL(url);
}

/** Error text for requests made with responseType 'blob'. */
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
