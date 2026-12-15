export const AP_INVOICES_ROUTES = [
  { path: 'ap/invoices', loadComponent: () => import('./invoice-list').then(m => m.InvoiceList) },
  { path: 'ap/invoices/new', loadComponent: () => import('./invoice-detail').then(m => m.InvoiceDetail) },
  { path: 'ap/invoices/:id', loadComponent: () => import('./invoice-detail').then(m => m.InvoiceDetail) },
  { path: 'ap/receipt-import', loadComponent: () => import('./receipt-import').then(m => m.ReceiptImportPage) },
  { path: 'ap/holds', loadComponent: () => import('./holds-page').then(m => m.HoldsPage) },
  { path: 'ap/setup', loadComponent: () => import('./ap-setup').then(m => m.ApSetupPage) },
];

export const AP_INVOICES_MENU = {
  label: 'Payables',
  items: [
    { label: 'Invoices', link: '/ap/invoices', perm: 'AP.VIEW' },
    { label: 'Invoice holds', link: '/ap/holds', perm: 'AP.VIEW' },
    { label: 'Receipt invoice import', link: '/ap/receipt-import', perm: 'AP.INVOICE_ENTER' },
    { label: 'AP setup', link: '/ap/setup', perm: 'AP.SETUP' },
  ],
};
