export const AR_EXTRAS_ROUTES = [
  { path: 'ar/dashboard', loadComponent: () => import('./ar-dashboard').then(m => m.ArDashboard) },
  { path: 'ar/recurring', loadComponent: () => import('./recurring-list').then(m => m.RecurringList) },
  { path: 'ar/recurring/new', loadComponent: () => import('./recurring-detail').then(m => m.RecurringDetail) },
  { path: 'ar/recurring/:id', loadComponent: () => import('./recurring-detail').then(m => m.RecurringDetail) },
  { path: 'ar/revaluation', loadComponent: () => import('./ar-revaluation').then(m => m.ArRevaluationPage) },
  { path: 'ar/reconciliation', loadComponent: () => import('./ar-reconciliation').then(m => m.ArReconciliationPage) },
  { path: 'ar/period-close', loadComponent: () => import('./ar-period-close').then(m => m.ArPeriodClose) },
];

export const AR_EXTRAS_MENU = {
  label: 'Receivables tools',
  items: [
    { label: 'AR dashboard', link: '/ar/dashboard', perm: 'AR.VIEW' },
    { label: 'Recurring invoices', link: '/ar/recurring', perm: 'AR.VIEW' },
    { label: 'FX revaluation', link: '/ar/revaluation', perm: 'AR.VIEW' },
    { label: 'AR to GL reconciliation', link: '/ar/reconciliation', perm: 'AR.VIEW' },
    { label: 'Period close checks', link: '/ar/period-close', perm: 'AR.VIEW' },
  ],
};
