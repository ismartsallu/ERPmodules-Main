import { describe, expect, it } from 'vitest';
import { expirySeverity, lotError, serialError } from './txn-util';

describe('txn-util', () => {
  it('validates lot quantities against the transaction quantity', () => {
    const lots = [
      { lotNumber: 'A', expiryDate: null, quantity: 0.1 },
      { lotNumber: 'B', expiryDate: null, quantity: 0.2 },
    ];
    expect(lotError(lots, 0.3)).toBeNull();
    expect(lotError(lots, 1)).toContain('add up');
    expect(lotError([{ ...lots[0] }, { ...lots[0] }], 0.2)).toContain('unique');
    expect(lotError([], 1)).toContain('at least one');
  });
  it('validates serial counts', () => {
    expect(serialError(['a', 'b'], 2)).toBeNull();
    expect(serialError(['a'], 2)).toContain('required');
    expect(serialError(['a', 'a'], 2)).toContain('unique');
    expect(serialError([], 1.5)).toContain('whole');
  });
  it('maps expiry to severity', () => {
    expect(expirySeverity(-2)).toBe('danger');
    expect(expirySeverity(20)).toBe('warn');
    expect(expirySeverity(90)).toBe('secondary');
    expect(expirySeverity(null)).toBe('secondary');
  });
});
