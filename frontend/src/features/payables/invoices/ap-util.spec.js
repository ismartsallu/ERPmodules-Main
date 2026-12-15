import { describe, expect, it } from 'vitest';
import { addDays, invoiceTotals, isPayable, previewLine } from './ap-util';

describe('ap-util', () => {
  it('previews amount and VAT, negative for memos', () => {
    expect(previewLine('Standard', 10, 100, null)).toEqual({ amount: 1000, tax: 150 });
    expect(previewLine('Standard', null, null, 200)).toEqual({ amount: 200, tax: 30 });
    expect(previewLine('DebitMemo', 4, 10, null)).toEqual({ amount: -40, tax: -6 });
  });
  it('adds days to a date across month ends', () => {
    expect(addDays('2026-01-20', 30)).toBe('2026-02-19');
    expect(addDays('2026-01-20', 60)).toBe('2026-03-21');
  });
  it('is payable only when validated, free of holds, approved and unpaid', () => {
    const ok = { status: 'Validated', hasOpenHolds: false, approvalStatus: 'NotRequired', paymentStatus: 'Unpaid' };
    expect(isPayable(ok)).toBe(true);
    expect(isPayable({ ...ok, hasOpenHolds: true })).toBe(false);
    expect(isPayable({ ...ok, approvalStatus: 'Required' })).toBe(false);
    expect(isPayable({ ...ok, paymentStatus: 'Paid' })).toBe(false);
  });
  it('totals saved PO-matched lines from qty x price and keeps the server VAT', () => {
    const po = { id: 1, poLineId: 7, quantity: 6, unitPrice: 990, amount: null, taxAmount: 891 };
    expect(invoiceTotals('Standard', [po], false)).toEqual({ sub: 5940, tax: 891 });
    expect(invoiceTotals('Standard', [{ ...po, id: undefined, poLineId: null, amount: 100, taxAmount: 0 }], true)).toEqual({ sub: 100, tax: 15 });
  });
});
