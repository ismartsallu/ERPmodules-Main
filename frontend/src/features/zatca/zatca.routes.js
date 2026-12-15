export const ZATCA_ROUTES = [
  { path: 'zatca/setup', loadComponent: () => import('./zatca-setup').then(m => m.ZatcaSetupPage) },
  { path: 'zatca/documents', loadComponent: () => import('./zatca-documents').then(m => m.ZatcaDocumentsPage) },
];

export const ZATCA_MENU = {
  label: 'E-invoicing',
  items: [
    { label: 'E-invoice documents', link: '/zatca/documents', perm: 'ZATCA.VIEW' },
    { label: 'ZATCA setup', link: '/zatca/setup', perm: 'ZATCA.VIEW' },
  ],
};
