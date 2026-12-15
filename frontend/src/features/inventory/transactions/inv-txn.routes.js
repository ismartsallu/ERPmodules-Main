export const INV_TXN_ROUTES = [
  { path: 'inv/transactions', loadComponent: () => import('./transactions').then(m => m.InvTransactions) },
  { path: 'inv/receive-shipments', loadComponent: () => import('./receive-shipments').then(m => m.ReceiveShipments) },
  { path: 'inv/on-hand', loadComponent: () => import('./on-hand').then(m => m.OnHand) },
  { path: 'inv/lots', loadComponent: () => import('./lots').then(m => m.Lots) },
  { path: 'inv/material-transactions', loadComponent: () => import('./material-transactions').then(m => m.MaterialTransactions) },
  { path: 'inv/reservations', loadComponent: () => import('./reservations').then(m => m.Reservations) },
  { path: 'inv/move-orders', loadComponent: () => import('./move-orders').then(m => m.MoveOrders) },
  { path: 'inv/move-orders/:id', loadComponent: () => import('./move-order-detail').then(m => m.MoveOrderDetail) },
  { path: 'inv/periods', loadComponent: () => import('./periods').then(m => m.InvPeriods) },
  { path: 'inv/costs', loadComponent: () => import('./costs').then(m => m.Costs) },
];

export const INV_TXN_MENU = {
  label: 'Inventory Transactions',
  items: [
    { label: 'Transactions', link: '/inv/transactions', perm: 'INV.TRANSACT' },
    { label: 'Receive Shipments', link: '/inv/receive-shipments', perm: 'INV.TRANSACT' },
    { label: 'On-hand', link: '/inv/on-hand', perm: 'INV.VIEW' },
    { label: 'Lots & Serials', link: '/inv/lots', perm: 'INV.VIEW' },
    { label: 'Material Transactions', link: '/inv/material-transactions', perm: 'INV.VIEW' },
    { label: 'Reservations', link: '/inv/reservations', perm: 'INV.VIEW' },
    { label: 'Move Orders', link: '/inv/move-orders', perm: 'INV.VIEW' },
    { label: 'Inventory Periods', link: '/inv/periods', perm: 'INV.VIEW' },
    { label: 'Item Cost', link: '/inv/costs', perm: 'INV.VIEW' },
  ],
};
