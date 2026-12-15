export const AP_INQUIRY_ROUTES = [
  { path: 'ap/periods', loadComponent: () => import('./ap-periods').then(m => m.ApPeriods) },
  { path: 'ap/aging', loadComponent: () => import('./ap-aging').then(m => m.ApAging) },
  { path: 'ap/supplier-statement', loadComponent: () => import('./ap-supplier-statement').then(m => m.ApSupplierStatement) },
  { path: 'ap/revaluation', loadComponent: () => import('./ap-revaluation').then(m => m.ApRevaluation) },
];

export const AP_INQUIRY_MENU = {
  label: 'Payables',
  items: [
    { label: 'AP Periods', link: '/ap/periods', perm: 'AP.VIEW' },
    { label: 'AP Aging', link: '/ap/aging', perm: 'AP.VIEW' },
    { label: 'Supplier Statement', link: '/ap/supplier-statement', perm: 'AP.VIEW' },
    { label: 'FX Revaluation', link: '/ap/revaluation', perm: 'AP.PERIOD_CLOSE' },
  ],
};
