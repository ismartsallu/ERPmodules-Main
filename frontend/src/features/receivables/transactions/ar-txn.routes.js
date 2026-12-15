export const AR_TXN_ROUTES = [
  { path: 'ar/transactions', loadComponent: () => import('./txn-list').then(m => m.TxnList) },
  { path: 'ar/transactions/new', loadComponent: () => import('./txn-detail').then(m => m.TxnDetail) },
  { path: 'ar/transactions/:id', loadComponent: () => import('./txn-detail').then(m => m.TxnDetail) },
  { path: 'ar/setup', loadComponent: () => import('./ar-setup').then(m => m.ArSetupPage) },
  { path: 'ar/periods', loadComponent: () => import('./ar-periods').then(m => m.ArPeriods) },
];

export const AR_TXN_MENU = {
  label: 'Receivables',
  items: [
    { label: 'Invoices & memos', link: '/ar/transactions', perm: 'AR.VIEW' },
    { label: 'AR periods', link: '/ar/periods', perm: 'AR.VIEW' },
    { label: 'AR setup', link: '/ar/setup', perm: 'AR.SETUP' },
  ],
};
