import { describe, expect, it } from 'vitest';
import { isValidIban, maskAccount } from './iban';

describe('isValidIban', () => {
  it('accepts well-formed Saudi and other IBANs, spaces and lower case included', () => {
    expect(isValidIban('SA0380000000608010167519')).toBe(true);
    expect(isValidIban('sa03 8000 0000 6080 1016 7519')).toBe(true);
    expect(isValidIban('GB82 WEST 1234 5698 7654 32')).toBe(true);
  });

  it('rejects a wrong check digit, a short Saudi IBAN and a bad layout', () => {
    expect(isValidIban('SA0380000000608010167518')).toBe(false);
    expect(isValidIban('SA038000000060801016751')).toBe(false);
    expect(isValidIban('SAXX80000000608010167519')).toBe(false);
    expect(isValidIban('')).toBe(false);
  });
});

describe('maskAccount', () => {
  it('keeps only the last four characters', () => {
    expect(maskAccount('0608010167519')).toBe('•••• 7519');
    expect(maskAccount(null)).toBe('');
  });
});
