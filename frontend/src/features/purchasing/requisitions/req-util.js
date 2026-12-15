export const REQ_STATUSES = ['Draft', 'PendingApproval', 'Approved', 'Rejected', 'Cancelled'];

export const reqSeverity = s =>
  s === 'Approved' ? 'success' : s === 'Rejected' || s === 'Cancelled' ? 'danger' : s === 'PendingApproval' ? 'warn' : 'secondary';

/** Line amount as the server computes it (2 decimals). */
export const lineAmount = (qty, price) => Math.round((qty ?? 0) * (price ?? 0) * 100) / 100;
