export const INV_ITEM_TOOLS_ROUTES = [
  { path: 'inv/item-import', loadComponent: () => import('./item-import').then(m => m.ItemImport) },
  { path: 'inv/cross-references', loadComponent: () => import('./cross-references').then(m => m.CrossReferences) },
  { path: 'inv/labels', loadComponent: () => import('./barcode-labels').then(m => m.BarcodeLabels) },
];

export const INV_ITEM_TOOLS_MENU = {
  label: 'Item Tools',
  items: [
    { label: 'Item Import', link: '/inv/item-import', perm: 'INV.VIEW' },
    { label: 'Cross References', link: '/inv/cross-references', perm: 'INV.VIEW' },
    { label: 'Barcode Labels', link: '/inv/labels', perm: 'INV.VIEW' },
  ],
};
