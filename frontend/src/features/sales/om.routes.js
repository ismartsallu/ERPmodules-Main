import { ORDER_TYPES_PAGE } from './om.configs';

const masterData = () => import('@/components/erp/master-data').then(m => m.MasterData);

export const OM_ROUTES = [
  { path: 'om/orders', loadComponent: () => import('./order-list').then(m => m.OrderList) },
  { path: 'om/orders/new', loadComponent: () => import('./order-detail').then(m => m.OrderDetail) },
  { path: 'om/orders/:id', loadComponent: () => import('./order-detail').then(m => m.OrderDetail) },
  { path: 'om/returns', loadComponent: () => import('./returns-list').then(m => m.ReturnsList) },
  { path: 'om/returns/new', loadComponent: () => import('./return-new').then(m => m.ReturnNew) },
  { path: 'om/returns/:id', loadComponent: () => import('./return-detail').then(m => m.ReturnDetail) },
  { path: 'om/holds', loadComponent: () => import('./holds').then(m => m.Holds) },
  { path: 'om/price-lists', loadComponent: () => import('./price-lists').then(m => m.PriceLists) },
  { path: 'om/price-lists/:id', loadComponent: () => import('./price-list-detail').then(m => m.PriceListDetail) },
  { path: 'om/discounts', loadComponent: () => import('./discounts').then(m => m.Discounts) },
  { path: 'om/shipping', loadComponent: () => import('./shipping').then(m => m.Shipping) },
  { path: 'om/deliveries/:id', loadComponent: () => import('./delivery-detail').then(m => m.DeliveryDetail) },
  { path: 'om/order-types', loadComponent: masterData, data: { config: ORDER_TYPES_PAGE } },
];

export const OM_MENU = {
  label: 'Order Management',
  items: [
    { label: 'Sales Orders', link: '/om/orders', perm: 'OM.VIEW' },
    { label: 'Returns', link: '/om/returns', perm: 'OM.VIEW' },
    { label: 'Order Holds', link: '/om/holds', perm: 'OM.VIEW' },
    { label: 'Shipping', link: '/om/shipping', perm: 'OM.VIEW' },
    { label: 'Price Lists', link: '/om/price-lists', perm: 'OM.VIEW' },
    { label: 'Discounts', link: '/om/discounts', perm: 'OM.VIEW' },
    { label: 'Order Types', link: '/om/order-types', perm: 'OM.SETUP' },
  ],
};
