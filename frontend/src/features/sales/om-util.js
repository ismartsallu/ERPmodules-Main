export const orderSeverity = s =>
  s === 'Booked' ? 'info' : s === 'Closed' ? 'success' : s === 'Cancelled' ? 'danger' : s === 'Quote' ? 'warn' : 'secondary';

export const lineSeverity = s =>
  s === 'Cancelled'
    ? 'danger'
    : s === 'Shipped' || s === 'Invoiced' || s === 'Closed'
      ? 'success'
      : s === 'Backordered'
        ? 'warn'
        : s === 'Draft'
          ? 'secondary'
          : 'info';

export const round2 = v => Math.round((v + Number.EPSILON) * 100) / 100;

export const today = () => new Date().toISOString().slice(0, 10);
