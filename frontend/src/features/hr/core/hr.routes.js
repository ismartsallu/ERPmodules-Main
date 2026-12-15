import { DEPARTMENTS, GRADES, JOBS } from './hr.configs';

const masterData = () => import('@/components/erp/master-data').then(m => m.MasterData);

export const HR_ROUTES = [
  { path: 'hr/employees', loadComponent: () => import('./employee-list').then(m => m.EmployeeList) },
  { path: 'hr/employees/new', loadComponent: () => import('./employee-form').then(m => m.EmployeeForm) },
  { path: 'hr/employees/:id', loadComponent: () => import('./employee-detail').then(m => m.EmployeeDetail) },
  { path: 'hr/employees/:id/edit', loadComponent: () => import('./employee-form').then(m => m.EmployeeForm) },
  { path: 'hr/departments', loadComponent: masterData, data: { config: DEPARTMENTS } },
  { path: 'hr/jobs', loadComponent: masterData, data: { config: JOBS } },
  { path: 'hr/grades', loadComponent: masterData, data: { config: GRADES } },
  { path: 'hr/org-chart', loadComponent: () => import('./org-chart').then(m => m.OrgChart) },
  { path: 'hr/checklist-templates', loadComponent: () => import('./checklist-templates').then(m => m.ChecklistTemplates) },
  { path: 'hr/expiring-documents', loadComponent: () => import('./expiring-documents').then(m => m.ExpiringDocuments) },
];

export const HR_MENU = {
  label: 'HR',
  items: [
    { label: 'Employees', link: '/hr/employees', perm: 'HR.VIEW' },
    { label: 'Org Chart', link: '/hr/org-chart', perm: 'HR.VIEW' },
    { label: 'Expiring Documents', link: '/hr/expiring-documents', perm: 'HR.VIEW' },
    { label: 'Departments', link: '/hr/departments', perm: 'HR.VIEW' },
    { label: 'Jobs', link: '/hr/jobs', perm: 'HR.VIEW' },
    { label: 'Grades', link: '/hr/grades', perm: 'HR.VIEW' },
    { label: 'Checklist Templates', link: '/hr/checklist-templates', perm: 'HR.VIEW' },
  ],
};
