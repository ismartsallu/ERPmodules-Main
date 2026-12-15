import { describe, expect, it } from 'vitest';
import { totalQty } from './types';

describe('po-receiving types', () => {
  it('totals only positive quantities', () => {
    expect(totalQty({ 1: 2, 2: null, 3: -1, 4: 3.5 })).toBe(5.5);
  });
});
