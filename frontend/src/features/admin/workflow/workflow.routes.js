import { LIMITS, RULES } from './workflow.configs';

const masterData = () => import('@/components/erp/master-data').then(m => m.MasterData);

export const WORKFLOW_ROUTES = [
  { path: 'workflow/inbox', loadComponent: () => import('./inbox').then(m => m.Inbox) },
  { path: 'workflow/limits', loadComponent: masterData, data: { config: LIMITS } },
  { path: 'workflow/rules', loadComponent: masterData, data: { config: RULES } },
];

export const WORKFLOW_MENU = {
  label: 'Workflow',
  items: [
    { label: 'My Approvals', link: '/workflow/inbox', perm: 'WF.USE' },
    { label: 'Approval Limits', link: '/workflow/limits', perm: 'WF.ADMIN' },
    { label: 'Approval Rules', link: '/workflow/rules', perm: 'WF.ADMIN' },
  ],
};
