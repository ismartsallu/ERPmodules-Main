export const GL_INQUIRY_ROUTES = [
  { path: 'gl/trial-balance', loadComponent: () => import('./trial-balance').then(m => m.TrialBalance) },
  { path: 'gl/account-inquiry', loadComponent: () => import('./account-inquiry').then(m => m.AccountInquiry) },
  { path: 'gl/segment-rollup', loadComponent: () => import('./segment-rollup').then(m => m.SegmentRollup) },
];

export const GL_INQUIRY_MENU = {
  label: 'General Ledger',
  items: [
    { label: 'Trial Balance', link: '/gl/trial-balance', perm: 'GL.VIEW' },
    { label: 'Account Inquiry', link: '/gl/account-inquiry', perm: 'GL.VIEW' },
    { label: 'Segment Rollup', link: '/gl/segment-rollup', perm: 'GL.VIEW' },
  ],
};
