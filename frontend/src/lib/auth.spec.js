import { beforeEach, describe, expect, it } from 'vitest';
import { authService } from './auth';

describe('authService.can', () => {
  beforeEach(() => {
    authService.setMe(null);
  });

  it('is false when signed out', () => {
    expect(authService.can('ORG.VIEW')).toBe(false);
  });

  it('matches a granted permission in any scope', () => {
    authService.setMe({
      id: 1,
      email: 'a@b.c',
      fullName: 'A',
      grants: [{ permissionCode: 'ORG.VIEW', scopeType: 'LegalEntity', scopeId: 5 }],
    });
    expect(authService.can('ORG.VIEW')).toBe(true);
    expect(authService.can('ORG.MANAGE')).toBe(false);
  });

  it('treats ALL_PERMISSIONS as every permission', () => {
    authService.setMe({
      id: 1,
      email: 'a@b.c',
      fullName: 'A',
      grants: [{ permissionCode: 'ALL_PERMISSIONS', scopeType: 'Global', scopeId: null }],
    });
    expect(authService.can('MANAGE_USERS')).toBe(true);
  });
});
