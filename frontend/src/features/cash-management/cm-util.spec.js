import { describe, expect, it } from 'vitest';
import { balancePreview, cashDifferenceSeverity, lineStatusSeverity, statementQuery, transferRateVisible } from './cm-util';

describe('cm-util', () => {
  it('previews statement balance from signed line amounts', () => {
    const ok = balancePreview(100, 150, [80, -30]);
    expect(ok.movement).toBe(50);
    expect(ok.expected).toBe(150);
    expect(ok.balanced).toBe(true);
    const off = balancePreview(100, 160, [80, -30]);
    expect(off.difference).toBe(10);
    expect(off.balanced).toBe(false);
    expect(balancePreview(0, 0.3, [0.1, 0.2]).balanced).toBe(true);
  });

  it('shows the transfer rate when either account differs from the ledger currency', () => {
    expect(transferRateVisible('SAR', 'SAR', 'SAR')).toBe(false);
    expect(transferRateVisible('USD', 'USD', 'SAR')).toBe(true);
    expect(transferRateVisible('SAR', 'EUR', 'SAR')).toBe(true);
  });

  it('maps line status and cash difference to chip severities', () => {
    expect(lineStatusSeverity('Reconciled')).toBe('success');
    expect(lineStatusSeverity('External')).toBe('info');
    expect(lineStatusSeverity('Unreconciled')).toBe('warn');
    expect(cashDifferenceSeverity(null)).toBe('secondary');
    expect(cashDifferenceSeverity(0)).toBe('success');
    expect(cashDifferenceSeverity(-5)).toBe('warn');
  });

  it('lists statements by account, else by legal entity, never unfiltered', () => {
    expect(statementQuery(5, 1)).toEqual({ bankAccountId: 5 });
    expect(statementQuery(null, 1)).toEqual({ legalEntityId: 1 });
    expect(statementQuery(null, null)).toBeNull();
  });
});
