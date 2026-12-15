export const PO_RFQ_ROUTES = [
  { path: 'po/rfqs', loadComponent: () => import('./rfq-list').then(m => m.RfqList) },
  { path: 'po/rfqs/new', loadComponent: () => import('./rfq-new').then(m => m.RfqNew) },
  { path: 'po/rfqs/:id', loadComponent: () => import('./rfq-detail').then(m => m.RfqDetail) },
];

export const PO_RFQ_MENU = {
  label: 'Purchasing',
  items: [{ label: 'RFQs & Quotes', link: '/po/rfqs', perm: 'PO.VIEW' }],
};
