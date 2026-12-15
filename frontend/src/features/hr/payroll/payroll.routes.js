export const PAYROLL_ROUTES = [
  { path: 'payroll/runs', loadComponent: () => import('./payroll-runs').then((m) => m.PayrollRuns) },
  { path: 'payroll/runs/:id', loadComponent: () => import('./payroll-run-detail').then((m) => m.PayrollRunDetail) },
  { path: 'payroll/runs/:id/results/:resultId', loadComponent: () => import('./payroll-result').then((m) => m.PayrollResultPage) },
  { path: 'payroll/periods', loadComponent: () => import('./payroll-periods').then((m) => m.PayrollPeriods) },
  { path: 'payroll/entries', loadComponent: () => import('./payroll-entries').then((m) => m.PayrollEntries) },
  { path: 'payroll/loans', loadComponent: () => import('./payroll-loans').then((m) => m.PayrollLoans) },
  { path: 'payroll/salaries', loadComponent: () => import('./payroll-salaries').then((m) => m.PayrollSalaries) },
  { path: 'payroll/salaries/:id', loadComponent: () => import('./payroll-employee-salary').then((m) => m.PayrollEmployeeSalary) },
  { path: 'payroll/components', loadComponent: () => import('./payroll-components').then((m) => m.PayrollComponents) },
  { path: 'payroll/setup', loadComponent: () => import('./payroll-setup').then((m) => m.PayrollSetupPage) },
];

export const PAYROLL_MENU = {
  label: 'Payroll',
  items: [
    { label: 'Payroll Runs', link: '/payroll/runs', perm: 'PAY.VIEW' },
    { label: 'Payroll Periods', link: '/payroll/periods', perm: 'PAY.VIEW' },
    { label: 'One-off Entries', link: '/payroll/entries', perm: 'PAY.VIEW' },
    { label: 'Employee Loans', link: '/payroll/loans', perm: 'PAY.VIEW' },
    { label: 'Employee Salaries', link: '/payroll/salaries', perm: 'HR.SALARY_VIEW' },
    { label: 'Salary Components', link: '/payroll/components', perm: 'PAY.VIEW' },
    { label: 'Payroll Setup', link: '/payroll/setup', perm: 'PAY.SETUP' },
  ],
};
