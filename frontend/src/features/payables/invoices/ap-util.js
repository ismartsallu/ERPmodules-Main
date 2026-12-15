export const AP_STATUSES = ['Draft', 'Validated', 'Cancelled'];
export const AP_TYPES = ['Standard', 'Prepayment', 'DebitMemo', 'CreditMemo'];

export const apSeverity = s =>
  s === 'Validated' || s === 'Approved' || s === 'Paid' || s === 'Released'
    ? 'success'
    : s === 'Cancelled' || s === 'Rejected' || s === 'Open'
      ? 'danger'
      : s === 'Pending' || s === 'Required' || s === 'PartiallyPaid'
        ? 'warn'
        : 'secondary';

export const round2 = v => Math.round((v + Number.EPSILON) * 100) / 100;
export const isMemo = type => type === 'DebitMemo' || type === 'CreditMemo';

/** Client-side preview of a line (the server recalculates with the tax engine on save). Memo amounts are shown negative, as the server stores them. */
export function previewLine(type, qty, price, amount, vatPct = 15) {
  const base = qty !== null && price !== null ? round2(qty * price) : round2(amount ?? 0);
  const net = isMemo(type) ? -Math.abs(base) : base;
  return { amount: net, tax: round2((net * vatPct) / 100) };
}

/** Invoice subtotal and VAT. Saved lines keep the server's VAT; PO-matched lines have no entered amount, so qty x price is used. */
export function invoiceTotals(type, lines, dirty) {
  return lines.reduce(
    (t, l) => {
      const p = previewLine(type, l.poLineId ? l.quantity : null, l.poLineId ? (l.unitPrice ?? 0) : null, l.amount);
      return { sub: round2(t.sub + p.amount), tax: round2(t.tax + (l.id && !dirty ? l.taxAmount : p.tax)) };
    },
    { sub: 0, tax: 0 },
  );
}

/** Due date preview: invoice date plus the term's due days (yyyy-MM-dd in, yyyy-MM-dd out, no time zone drift). */
export function addDays(date, days) {
  const d = new Date(date + 'T00:00:00Z');
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
}

/** Payable = validated, no open holds, approved or approval not needed, not fully paid (same rule as the server). */
export const isPayable = i =>
  i.status === 'Validated' && !i.hasOpenHolds && (i.approvalStatus === 'NotRequired' || i.approvalStatus === 'Approved') && i.paymentStatus !== 'Paid';
