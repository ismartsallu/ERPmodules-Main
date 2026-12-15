export const PO_RECEIVING_ROUTES = [
  { path: 'po/receive', loadComponent: () => import('./receive').then(m => m.PoReceive) },
  { path: 'po/receiving-area', loadComponent: () => import('./receiving-area').then(m => m.ReceivingArea) },
  { path: 'po/receipts', loadComponent: () => import('./receipts').then(m => m.Receipts) },
  { path: 'po/receipts/:id', loadComponent: () => import('./receipt-detail').then(m => m.ReceiptDetail) },
  { path: 'po/supplier-performance', loadComponent: () => import('./supplier-performance').then(m => m.SupplierPerformance) },
];

export const PO_RECEIVING_MENU = {
  label: 'Receiving',
  items: [
    { label: 'Receive', link: '/po/receive', perm: 'PO.RECEIVE' },
    { label: 'Receiving Area', link: '/po/receiving-area', perm: 'PO.RECEIVE' },
    { label: 'Receipts', link: '/po/receipts', perm: 'PO.VIEW' },
    { label: 'Supplier Performance', link: '/po/supplier-performance', perm: 'PO.VIEW' },
  ],
};
