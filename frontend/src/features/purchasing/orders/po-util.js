export const PO_STATUSES = ['Draft', 'PendingApproval', 'Approved', 'Rejected', 'Cancelled', 'Closed', 'FinallyClosed'];
export const PO_TYPES = ['Standard', 'Blanket', 'Contract'];

export const poSeverity = s =>
  s === 'Approved'
    ? 'success'
    : s === 'Rejected' || s === 'Cancelled'
      ? 'danger'
      : s === 'PendingApproval'
        ? 'warn'
        : s === 'Closed' || s === 'FinallyClosed'
          ? 'contrast'
          : 'secondary';

export const round2 = v => Math.round((v + Number.EPSILON) * 100) / 100;

/** Client-side preview of a line (the server recalculates with the tax engine on save). */
export function previewLine(qty, price, vatPct = 15) {
  const amount = round2((qty ?? 0) * (price ?? 0));
  return { amount, tax: round2((amount * vatPct) / 100) };
}

/** Null when the distributions add up to the line quantity, otherwise the reason they do not. */
export function distError(rows, lineQty) {
  if (!rows.length) return null;
  if (rows.some(r => !r.quantity || r.quantity <= 0)) return 'Every distribution needs a quantity.';
  const sum = rows.reduce((s, r) => s + (r.quantity ?? 0), 0);
  return Math.abs(sum - (lineQty ?? 0)) > 1e-9 ? `Distributions total ${sum} but the line quantity is ${lineQty ?? 0}.` : null;
}

/** Received percentage of a line, capped for the progress display. */
export const progressPct = (done, qty) => (qty > 0 ? Math.min(100, Math.round((done / qty) * 100)) : 0);

/** Which workbench actions a status allows (permissions are checked separately). */
export function poActions(status, revision) {
  const draft = status === 'Draft' || status === 'Rejected';
  return {
    edit: draft,
    submit: draft,
    amend: status === 'Approved',
    cancel: draft || status === 'Approved',
    close: status === 'Approved',
    finalClose: status === 'Closed',
    send: status === 'Approved',
    amendment: draft && revision > 0,
  };
}
