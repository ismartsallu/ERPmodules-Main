/** Shell child routes for the security feature. */
export const SECURITY_ROUTES = [
  { path: 'account/security', title: 'Account security', loadComponent: () => import('./mfa').then(m => m.Mfa) },
];
