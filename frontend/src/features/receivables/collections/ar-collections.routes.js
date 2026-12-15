export const AR_COLLECTIONS_ROUTES = [
  { path: 'ar/collections/worklist', loadComponent: () => import('./worklist').then(m => m.CollectorWorklist) },
  { path: 'ar/collections/disputes', loadComponent: () => import('./disputes').then(m => m.Disputes) },
  { path: 'ar/collections/dunning-runs', loadComponent: () => import('./dunning-runs').then(m => m.DunningRuns) },
  { path: 'ar/collections/dunning-runs/:id', loadComponent: () => import('./dunning-run-detail').then(m => m.DunningRunDetail) },
  { path: 'ar/collections/dunning-levels', loadComponent: () => import('./dunning-levels').then(m => m.DunningLevels) },
  { path: 'ar/customers/:id/collections', loadComponent: () => import('./customer-collections').then(m => m.CustomerCollections) },
];

export const AR_COLLECTIONS_MENU = {
  label: 'Collections',
  items: [
    { label: 'Collector worklist', link: '/ar/collections/worklist', perm: 'AR.VIEW' },
    { label: 'Disputes', link: '/ar/collections/disputes', perm: 'AR.VIEW' },
    { label: 'Dunning runs', link: '/ar/collections/dunning-runs', perm: 'AR.VIEW' },
    { label: 'Dunning levels', link: '/ar/collections/dunning-levels', perm: 'AR.SETUP' },
  ],
};
