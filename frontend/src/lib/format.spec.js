import { describe, expect, it } from 'vitest';
import { formatDateTime, humanize } from './format';

describe('format', () => {
  it('turns enum values into words and leaves plain text alone', () => {
    expect(humanize('PendingApproval')).toBe('Pending approval');
    expect(humanize('CompletePartiallyPaid')).toBe('Complete partially paid');
    expect(humanize('NationalId')).toBe('National ID');
    expect(humanize('CostCenter')).toBe('Cost center');
    expect(humanize('GL_JOURNAL')).toBe('GL journal');
    for (const same of ['Posted', 'USD', 'VAT15', 'Article80', 'PPE-HLM-WHT', 'Damaged in transit', 'Note: call back', '']) {
      expect(humanize(same)).toBe(same);
    }
    expect(humanize(null)).toBe('');
  });

  it('formats timestamps as yyyy-MM-dd HH:mm in Riyadh time', () => {
    expect(formatDateTime('2026-11-07T06:05:00Z')).toBe('2026-11-07 09:05');
    expect(formatDateTime(null)).toBe('');
    expect(formatDateTime('not a date')).toBe('not a date');
  });
});
