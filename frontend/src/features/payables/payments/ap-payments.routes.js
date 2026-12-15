export const AP_PAYMENTS_ROUTES = [
  { path: 'ap/payables', loadComponent: () => import('./payables').then(m => m.Payables) },
  { path: 'ap/payments', loadComponent: () => import('./payment-list').then(m => m.PaymentList) },
  { path: 'ap/payments/new', loadComponent: () => import('./payment-new').then(m => m.PaymentNew) },
  { path: 'ap/payments/:id', loadComponent: () => import('./payment-detail').then(m => m.PaymentDetail) },
  { path: 'ap/payment-batches', loadComponent: () => import('./batch-list').then(m => m.BatchList) },
  { path: 'ap/payment-batches/:id', loadComponent: () => import('./batch-detail').then(m => m.BatchDetail) },
];

export const AP_PAYMENTS_MENU = {
  label: 'Payables',
  items: [
    { label: 'Payables to pay', link: '/ap/payables', perm: 'AP.VIEW' },
    { label: 'New payment', link: '/ap/payments/new', perm: 'AP.PAY' },
    { label: 'Payment batches', link: '/ap/payment-batches', perm: 'AP.VIEW' },
    { label: 'Payments', link: '/ap/payments', perm: 'AP.VIEW' },
  ],
};
