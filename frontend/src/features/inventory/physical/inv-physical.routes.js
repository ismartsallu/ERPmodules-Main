export const INV_PHYSICAL_ROUTES = [
  { path: 'inv/physical', loadComponent: () => import('./physical-list').then(m => m.PhysicalList) },
  { path: 'inv/physical/:id', loadComponent: () => import('./physical-detail').then(m => m.PhysicalDetail) },
];

export const INV_PHYSICAL_MENU = {
  label: 'Physical Inventory',
  items: [{ label: 'Physical Inventories', link: '/inv/physical', perm: 'INV.VIEW' }],
};
