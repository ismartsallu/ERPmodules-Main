import { describe, expect, it } from 'vitest';
import { distError, poActions, previewLine, progressPct } from './po-util';

describe('po-util', () => {
  it('previews amount and VAT', () => {
    expect(previewLine(10, 100)).toEqual({ amount: 1000, tax: 150 });
    expect(previewLine(null, 5)).toEqual({ amount: 0, tax: 0 });
  });
  it('checks that distributions add up to the line', () => {
    const d = q => ({ quantity: q, destinationType: null, destinationOrgId: null, subInventoryId: null, chargeAccountId: null, requisitionLineId: null });
    expect(distError([d(4), d(6)], 10)).toBeNull();
    expect(distError([d(4), d(5)], 10)).toContain('total');
    expect(distError([d(0)], 10)).toContain('quantity');
  });
  it('caps progress and gates actions by status', () => {
    expect(progressPct(12, 10)).toBe(100);
    expect(progressPct(0, 0)).toBe(0);
    expect(poActions('Approved', 0).amend).toBe(true);
    expect(poActions('Draft', 1).amendment).toBe(true);
    expect(poActions('PendingApproval', 0).edit).toBe(false);
  });
});
