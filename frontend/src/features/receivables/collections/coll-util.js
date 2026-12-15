import { http } from '@/lib/api-client';

export { blobErrorText, saveBlob, today, searchCustomers, loadOus } from '@/features/receivables/receipts/ar-util';

export const loadOpenItems = customerId =>
  http.get(`/api/ar/customers/${customerId}/account`).then(a => a.openItems);

export const ACTIVITY_TYPES = ['Call', 'Email', 'Meeting', 'Note'];

export const disputeSeverity = s => (s === 'Resolved' ? 'success' : s === 'Rejected' ? 'danger' : 'warn');
export const letterSeverity = s => (s === 'Sent' ? 'success' : s === 'Skipped' ? 'secondary' : s === 'Printed' ? 'info' : 'warn');
export const runSeverity = s => (s === 'Sent' ? 'success' : s === 'Cancelled' ? 'secondary' : 'warn');
export const planSeverity = s => (s === 'Completed' ? 'success' : s === 'Broken' ? 'danger' : s === 'Cancelled' ? 'secondary' : 'info');
export const instSeverity = s => (s === 'Paid' ? 'success' : s === 'Missed' ? 'danger' : 'secondary');
