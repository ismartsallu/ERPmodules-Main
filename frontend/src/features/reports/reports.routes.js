export const REPORTS_ROUTES = [
  { path: 'reports', loadComponent: () => import('./catalog').then(m => m.ReportCatalog) },
  { path: 'reports/:code', loadComponent: () => import('./viewer').then(m => m.ReportViewer) },
];

/** perm '' = any signed-in user: the catalog itself only lists reports the user may run. */
export const REPORTS_MENU = {
  label: 'Reports',
  items: [{ label: 'Report Catalog', link: '/reports', perm: '' }],
};
