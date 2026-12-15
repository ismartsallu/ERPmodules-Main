import { describe, expect, it } from 'vitest';
import { calcPortion, paymentSeverity, r2 } from './pay-util';

describe('pay-util', () => {
  const inv = { amount: 1150, whtAmount: 50, discountAmount: 20, discountDate: '2026-01-15' };

  it('withholds and discounts proportionally to the portion paid', () => {
    expect(calcPortion(inv, 575, '2026-01-10')).toEqual({ wht: 25, disc: 10, cash: 540 });
  });

  it('gives no discount after the discount date', () => {
    expect(calcPortion(inv, 1150, '2026-01-16')).toEqual({ wht: 50, disc: 0, cash: 1100 });
  });

  it('rounds to two decimals and maps statuses', () => {
    expect(r2(1.005 + 1.005)).toBe(2.01);
    expect(paymentSeverity('Voided')).toBe('danger');
  });
});
