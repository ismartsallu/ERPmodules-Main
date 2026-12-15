import { describe, expect, it } from 'vitest';
import { CM_MENU, CM_ROUTES } from './cm.routes';

describe('CM routes', () => {
  it('declares every Cash Management page with a lazy component and a menu entry', async () => {
    expect(CM_ROUTES.map(r => r.path)).toEqual([
      'cm/banks',
      'cm/bank-accounts',
      'cm/statements',
      'cm/statements/:id',
      'cm/transfers',
      'cm/cash-position',
    ]);
    for (const r of CM_ROUTES) {
      expect(r.loadComponent).toBeDefined();
      expect(await r.loadComponent()).toBeTruthy();
    }
    expect(CM_MENU.items.map(i => i.link)).toContain('/cm/transfers');
  });
});
