export const PO_REQ_ROUTES = [
  { path: 'po/requisitions', loadComponent: () => import('./requisitions').then(m => m.Requisitions) },
  { path: 'po/requisitions/new', loadComponent: () => import('./requisition-form').then(m => m.RequisitionForm) },
  { path: 'po/requisitions/:id', loadComponent: () => import('./requisition-form').then(m => m.RequisitionForm) },
];

export const PO_REQ_MENU = {
  label: 'Purchasing',
  items: [{ label: 'Requisitions', link: '/po/requisitions', perm: 'PO.VIEW' }],
};
