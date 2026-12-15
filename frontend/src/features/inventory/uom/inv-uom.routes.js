import { CATEGORY_SETS, ITEM_STATUSES, UOM_CLASSES, UOM_CONVERSIONS, UOMS } from './inv-uom.configs';

const masterData = () => import('@/components/erp/master-data').then(m => m.MasterData);

export const INV_UOM_ROUTES = [
  { path: 'inv/uom-classes', loadComponent: masterData, data: { config: UOM_CLASSES } },
  { path: 'inv/uoms', loadComponent: masterData, data: { config: UOMS } },
  { path: 'inv/uom-conversions', loadComponent: masterData, data: { config: UOM_CONVERSIONS } },
  { path: 'inv/uom-calculator', loadComponent: () => import('./uom-calculator').then(m => m.UomCalculator) },
  { path: 'inv/category-sets', loadComponent: masterData, data: { config: CATEGORY_SETS } },
  { path: 'inv/categories', loadComponent: () => import('./categories').then(m => m.Categories) },
  { path: 'inv/item-statuses', loadComponent: masterData, data: { config: ITEM_STATUSES } },
];

export const INV_UOM_MENU = {
  label: 'Units & Categories',
  items: [
    { label: 'Units of Measure', link: '/inv/uoms', perm: 'INV.VIEW' },
    { label: 'UOM Classes', link: '/inv/uom-classes', perm: 'INV.VIEW' },
    { label: 'UOM Conversions', link: '/inv/uom-conversions', perm: 'INV.VIEW' },
    { label: 'UOM Calculator', link: '/inv/uom-calculator', perm: 'INV.VIEW' },
    { label: 'Category Sets', link: '/inv/category-sets', perm: 'INV.VIEW' },
    { label: 'Categories', link: '/inv/categories', perm: 'INV.VIEW' },
    { label: 'Item Statuses', link: '/inv/item-statuses', perm: 'INV.VIEW' },
  ],
};
