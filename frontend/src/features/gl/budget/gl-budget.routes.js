import { CONTROLS } from './gl-budget.configs';

const masterData = () => import('@/components/erp/master-data').then(m => m.MasterData);

export const GL_BUDGET_ROUTES = [
  { path: 'gl/budgets/versions', loadComponent: () => import('./versions').then(m => m.BudgetVersions) },
  { path: 'gl/budgets/entry', loadComponent: () => import('./entry-grid').then(m => m.BudgetEntryGrid) },
  { path: 'gl/budgets/upload', loadComponent: () => import('./upload').then(m => m.BudgetUpload) },
  { path: 'gl/budgets/controls', loadComponent: masterData, data: { config: CONTROLS } },
  { path: 'gl/budgets/funds', loadComponent: () => import('./funds').then(m => m.FundsAvailable) },
  { path: 'gl/budgets/transfers', loadComponent: () => import('./transfers').then(m => m.BudgetTransfers) },
];

export const GL_BUDGET_MENU = {
  label: 'Budgets',
  items: [
    { label: 'Budget Versions', link: '/gl/budgets/versions', perm: 'GL.VIEW' },
    { label: 'Budget Entry', link: '/gl/budgets/entry', perm: 'GL.BUDGET_MANAGE' },
    { label: 'Budget Upload', link: '/gl/budgets/upload', perm: 'GL.BUDGET_MANAGE' },
    { label: 'Budget Controls', link: '/gl/budgets/controls', perm: 'GL.VIEW' },
    { label: 'Funds Available', link: '/gl/budgets/funds', perm: 'GL.VIEW' },
    { label: 'Budget Transfers', link: '/gl/budgets/transfers', perm: 'GL.VIEW' },
  ],
};
