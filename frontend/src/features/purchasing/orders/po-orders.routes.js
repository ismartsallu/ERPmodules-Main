export const PO_ORDERS_ROUTES = [
  { path: 'po/orders', loadComponent: () => import('./po-list').then(m => m.PoList) },
  { path: 'po/orders/new', loadComponent: () => import('./po-detail').then(m => m.PoDetail) },
  { path: 'po/orders/:id', loadComponent: () => import('./po-detail').then(m => m.PoDetail) },
  { path: 'po/autocreate', loadComponent: () => import('./po-autocreate').then(m => m.PoAutocreate) },
];

export const PO_ORDERS_MENU = {
  label: 'Purchasing',
  items: [
    { label: 'Purchase Orders', link: '/po/orders', perm: 'PO.VIEW' },
    { label: 'Autocreate', link: '/po/autocreate', perm: 'PO.PO_ENTER' },
  ],
};
