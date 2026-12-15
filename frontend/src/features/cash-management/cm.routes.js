export const CM_ROUTES = [
  { path: 'cm/banks', loadComponent: () => import('./banks').then(m => m.Banks) },
  { path: 'cm/bank-accounts', loadComponent: () => import('./bank-accounts').then(m => m.BankAccounts) },
  { path: 'cm/statements', loadComponent: () => import('./statements').then(m => m.Statements) },
  { path: 'cm/statements/:id', loadComponent: () => import('./statement-detail').then(m => m.StatementWorkbench) },
  { path: 'cm/transfers', loadComponent: () => import('./transfers').then(m => m.BankTransfers) },
  { path: 'cm/cash-position', loadComponent: () => import('./cash-position').then(m => m.CashPositionPage) },
];

export const CM_MENU = {
  label: 'Cash Management',
  items: [
    { label: 'Banks', link: '/cm/banks', perm: 'CM.VIEW' },
    { label: 'Bank Accounts', link: '/cm/bank-accounts', perm: 'CM.VIEW' },
    { label: 'Statements', link: '/cm/statements', perm: 'CM.VIEW' },
    { label: 'Bank Transfers', link: '/cm/transfers', perm: 'CM.RECONCILE' },
    { label: 'Cash Position', link: '/cm/cash-position', perm: 'CM.VIEW' },
  ],
};
