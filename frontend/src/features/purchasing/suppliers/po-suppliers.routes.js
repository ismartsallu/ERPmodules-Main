/** Order matters: 'po/suppliers/new' must come before 'po/suppliers/:id'. */
export const PO_SUPPLIERS_ROUTES = [
  { path: 'po/suppliers', loadComponent: () => import('./supplier-list').then(m => m.SupplierList) },
  { path: 'po/suppliers/new', loadComponent: () => import('./supplier-detail').then(m => m.SupplierDetail) },
  { path: 'po/suppliers/:id', loadComponent: () => import('./supplier-detail').then(m => m.SupplierDetail) },
  { path: 'po/payment-terms', loadComponent: () => import('./payment-terms').then(m => m.PaymentTermsPage) },
];

export const PO_SUPPLIERS_MENU = {
  label: 'Suppliers',
  items: [
    { label: 'Suppliers', link: '/po/suppliers', perm: 'PO.VIEW' },
    { label: 'Payment Terms', link: '/po/payment-terms', perm: 'PO.VIEW' },
  ],
};
