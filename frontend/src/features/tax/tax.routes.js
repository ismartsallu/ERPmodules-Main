import { TAX_CODES, TAX_RATES, WHT_RATES } from './tax.configs';

const masterData = () => import('@/components/erp/master-data').then(m => m.MasterData);

export const TAX_ROUTES = [
  { path: 'tax/codes', loadComponent: masterData, data: { config: TAX_CODES } },
  { path: 'tax/rates', loadComponent: masterData, data: { config: TAX_RATES } },
  { path: 'tax/wht-rates', loadComponent: masterData, data: { config: WHT_RATES } },
  { path: 'tax/ledger-accounts', loadComponent: () => import('./ledger-accounts').then(m => m.TaxLedgerAccounts) },
  { path: 'tax/calculator', loadComponent: () => import('./calculator').then(m => m.TaxCalculator) },
];

export const TAX_MENU = {
  label: 'Tax',
  items: [
    { label: 'Tax Codes', link: '/tax/codes', perm: 'TAX.VIEW' },
    { label: 'Tax accounts by ledger', link: '/tax/ledger-accounts', perm: 'TAX.VIEW' },
    { label: 'VAT Rates', link: '/tax/rates', perm: 'TAX.VIEW' },
    { label: 'WHT Rates', link: '/tax/wht-rates', perm: 'TAX.VIEW' },
    { label: 'Tax Calculator', link: '/tax/calculator', perm: 'TAX.VIEW' },
  ],
};
