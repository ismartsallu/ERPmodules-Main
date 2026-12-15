const round4 = n => Math.round(n * 10000) / 10000;

export const today = () => new Date().toISOString().slice(0, 10);

/** Sum of lot quantities (4dp, avoids float noise). */
export const lotTotal = lots => round4(lots.reduce((s, l) => s + (l.quantity ?? 0), 0));

/** Returns an error text when the lots grid cannot be submitted, otherwise null. */
export function lotError(lots, qty) {
  if (!lots.length) return 'Add at least one lot.';
  if (lots.some(l => !l.lotNumber.trim() || !l.quantity || l.quantity <= 0)) {
    return 'Each lot needs a number and a positive quantity.';
  }
  const names = lots.map(l => l.lotNumber.trim().toLowerCase());
  if (new Set(names).size !== names.length) return 'Lot numbers must be unique.';
  if (qty !== null && lotTotal(lots) !== round4(qty)) return `Lot quantities (${lotTotal(lots)}) must add up to ${round4(qty)}.`;
  return null;
}

/** Returns an error text when the serial list cannot be submitted, otherwise null. */
export function serialError(serials, qty) {
  if (qty === null || qty <= 0) return null;
  if (qty !== Math.floor(qty)) return 'Serial-controlled items need a whole quantity.';
  if (serials.length !== qty) return `${serials.length} serial(s) entered, ${qty} required.`;
  if (new Set(serials).size !== serials.length) return 'Serial numbers must be unique.';
  return null;
}

/** Expiry tag: red when expired or within 7 days, amber within 30 days. */
export function expirySeverity(days) {
  if (days === null) return 'secondary';
  return days <= 7 ? 'danger' : days <= 30 ? 'warn' : 'secondary';
}

export const moveOrderSeverity = s =>
  s === 'Approved' || s === 'Closed'
    ? 'success'
    : s === 'Rejected' || s === 'Cancelled'
      ? 'danger'
      : s === 'PendingApproval' || s === 'PartiallyTransacted'
        ? 'warn'
        : 'secondary';
