import { INV_ORGS, INV_PICKING_RULES, INV_SHIPPING_NETWORKS, INV_TRANSACTION_REASONS } from './inv-setup.configs';

const masterData = () => import('@/components/erp/master-data').then(m => m.MasterData);

export const INV_SETUP_ROUTES = [
  { path: 'inv/orgs', loadComponent: masterData, data: { config: INV_ORGS } },
  { path: 'inv/sub-inventories', loadComponent: () => import('./sub-inventories').then(m => m.SubInventories) },
  { path: 'inv/org-parameters', loadComponent: () => import('./org-parameters').then(m => m.OrgParameters) },
  { path: 'inv/shipping-networks', loadComponent: masterData, data: { config: INV_SHIPPING_NETWORKS } },
  { path: 'inv/transaction-types', loadComponent: () => import('./transaction-types').then(m => m.TransactionTypes) },
  { path: 'inv/transaction-reasons', loadComponent: masterData, data: { config: INV_TRANSACTION_REASONS } },
  { path: 'inv/picking-rules', loadComponent: masterData, data: { config: INV_PICKING_RULES } },
];

export const INV_SETUP_MENU = {
  label: 'Inventory Setup',
  items: [
    { label: 'Inventory Organisations', link: '/inv/orgs', perm: 'INV.VIEW' },
    { label: 'Sub-inventories & Locators', link: '/inv/sub-inventories', perm: 'INV.VIEW' },
    { label: 'Organisation Parameters', link: '/inv/org-parameters', perm: 'INV.VIEW' },
    { label: 'Shipping Network', link: '/inv/shipping-networks', perm: 'INV.VIEW' },
    { label: 'Transaction Types', link: '/inv/transaction-types', perm: 'INV.VIEW' },
    { label: 'Transaction Reasons', link: '/inv/transaction-reasons', perm: 'INV.VIEW' },
    { label: 'Picking Rules', link: '/inv/picking-rules', perm: 'INV.VIEW' },
  ],
};
