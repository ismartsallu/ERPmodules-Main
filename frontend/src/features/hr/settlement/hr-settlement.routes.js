export const HR_SETTLEMENT_ROUTES = [
  { path: 'hr/settlements', loadComponent: () => import('./settlement-list').then(m => m.SettlementList) },
  { path: 'hr/settlements/new', loadComponent: () => import('./settlement-new').then(m => m.SettlementNew) },
  { path: 'hr/settlements/eosb-preview', loadComponent: () => import('./eosb-preview').then(m => m.EosbPreviewPage) },
  { path: 'hr/settlements/provision', loadComponent: () => import('./eosb-provision').then(m => m.EosbProvisionPage) },
  { path: 'hr/settlements/:id', loadComponent: () => import('./settlement-detail').then(m => m.SettlementDetailPage) },
  { path: 'payroll/wps', loadComponent: () => import('./wps').then(m => m.WpsPage) },
];

export const HR_SETTLEMENT_MENU = {
  label: 'End of Service',
  items: [
    { label: 'Final Settlements', link: '/hr/settlements', perm: 'HR.SALARY_VIEW' },
    { label: 'EOSB Calculator', link: '/hr/settlements/eosb-preview', perm: 'HR.SALARY_VIEW' },
    { label: 'EOSB Provision', link: '/hr/settlements/provision', perm: 'HR.SALARY_VIEW' },
    { label: 'WPS Salary File', link: '/payroll/wps', perm: 'PAY.APPROVE' },
  ],
};
