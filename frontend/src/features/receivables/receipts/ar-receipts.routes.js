export const AR_RECEIPTS_ROUTES = [
  { path: 'ar/receipts', loadComponent: () => import('./receipt-list').then(m => m.ReceiptList) },
  { path: 'ar/receipts/new', loadComponent: () => import('./receipt-new').then(m => m.ReceiptNew) },
  { path: 'ar/receipts/:id', loadComponent: () => import('./receipt-detail').then(m => m.ReceiptDetail) },
  { path: 'ar/customers/:id/account', loadComponent: () => import('./customer-account').then(m => m.CustomerAccount) },
  { path: 'ar/aging', loadComponent: () => import('./aging').then(m => m.Aging) },
  { path: 'ar/adjustments', loadComponent: () => import('./adjustments').then(m => m.Adjustments) },
];

export const AR_RECEIPTS_MENU = {
  label: 'Receivables cash',
  items: [
    { label: 'Receipts', link: '/ar/receipts', perm: 'AR.VIEW' },
    { label: 'AR aging', link: '/ar/aging', perm: 'AR.VIEW' },
    { label: 'Adjustments', link: '/ar/adjustments', perm: 'AR.VIEW' },
  ],
};
