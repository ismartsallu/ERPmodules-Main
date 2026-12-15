export const GL_COA_ROUTES = [
  { path: 'gl/coa', loadComponent: () => import('./coa').then(m => m.Coa) },
];

export const GL_COA_MENU = {
  label: 'General Ledger',
  items: [{ label: 'Chart of Accounts', link: '/gl/coa', perm: 'GL.COA_MANAGE' }],
};
