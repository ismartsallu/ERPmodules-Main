export const INV_PLANNING_ROUTES = [
  { path: 'inv/min-max/sources', loadComponent: () => import('./sourcing-rules').then(m => m.SourcingRules) },
  { path: 'inv/min-max/run', loadComponent: () => import('./min-max-run').then(m => m.MinMaxRun) },
  { path: 'inv/min-max/runs', loadComponent: () => import('./min-max-runs').then(m => m.MinMaxRuns) },
  { path: 'inv/min-max/runs/:id', loadComponent: () => import('./min-max-run-detail').then(m => m.MinMaxRunDetail) },
];

export const INV_PLANNING_MENU = {
  label: 'Inventory Planning',
  items: [
    { label: 'Sourcing Rules', link: '/inv/min-max/sources', perm: 'INV.MINMAX' },
    { label: 'Run Min-Max', link: '/inv/min-max/run', perm: 'INV.MINMAX' },
    { label: 'Min-Max Runs', link: '/inv/min-max/runs', perm: 'INV.MINMAX' },
  ],
};
