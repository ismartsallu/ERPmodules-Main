export const AR_CUSTOMERS_ROUTES = [
  { path: 'ar/customers', loadComponent: () => import('./customer-list').then(m => m.CustomerList) },
  { path: 'ar/customers/new', loadComponent: () => import('./customer-detail').then(m => m.CustomerDetail) },
  { path: 'ar/customers/:id', loadComponent: () => import('./customer-detail').then(m => m.CustomerDetail) },
];

export const AR_CUSTOMERS_MENU = {
  label: 'Receivables',
  items: [{ label: 'Customers', link: '/ar/customers', perm: 'AR.VIEW' }],
};
