import { SEQUENCES_PAGE } from './common.configs';

export const COMMON_ROUTES = [
  { path: 'admin/sequences', loadComponent: () => import('@/components/erp/master-data').then(m => m.MasterData), data: { config: SEQUENCES_PAGE } },
  { path: 'admin/lookups', loadComponent: () => import('./lookups').then(m => m.Lookups) },
];

export const COMMON_MENU = {
  label: 'Setup',
  items: [
    { label: 'Document Sequences', link: '/admin/sequences', perm: 'COMMON.MANAGE' },
    { label: 'Lookups', link: '/admin/lookups', perm: 'COMMON.MANAGE' },
  ],
};
