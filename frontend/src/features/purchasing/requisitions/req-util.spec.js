import { describe, expect, it } from 'vitest';
import { lineAmount, reqSeverity } from './req-util';

describe('req-util', () => {
  it('computes line amounts to 2 decimals', () => {
    expect(lineAmount(3, 2.5)).toBe(7.5);
    expect(lineAmount(null, 5)).toBe(0);
  });
  it('maps statuses to severities', () => {
    expect(reqSeverity('Approved')).toBe('success');
    expect(reqSeverity('PendingApproval')).toBe('warn');
    expect(reqSeverity('Rejected')).toBe('danger');
    expect(reqSeverity('Draft')).toBe('secondary');
  });
});
