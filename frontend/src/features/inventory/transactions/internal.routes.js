export const INV_INTERNAL_ROUTES = [
  { path: 'inv/internal-shipments', loadComponent: () => import('./internal-shipments').then(m => m.InternalShipments) },
];

export const INV_INTERNAL_MENU = {
  label: 'Inventory Transactions',
  items: [{ label: 'Internal Shipments', link: '/inv/internal-shipments', perm: 'INV.TRANSACT' }],
};
