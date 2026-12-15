export const INV_ITEMS_ROUTES = [
  { path: 'inv/items', loadComponent: () => import('./item-list').then(m => m.ItemList) },
  { path: 'inv/items/new', loadComponent: () => import('./item-detail').then(m => m.ItemDetail) },
  { path: 'inv/items/:id', loadComponent: () => import('./item-detail').then(m => m.ItemDetail) },
  { path: 'inv/item-code-structure', loadComponent: () => import('./code-structure').then(m => m.CodeStructure) },
];

export const INV_ITEMS_MENU = {
  label: 'Items',
  items: [
    { label: 'Item Master', link: '/inv/items', perm: 'INV.VIEW' },
    { label: 'Item Code Structure', link: '/inv/item-code-structure', perm: 'INV.VIEW' },
  ],
};
