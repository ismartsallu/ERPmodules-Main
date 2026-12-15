export const SELF_SERVICE_ROUTES = [
  { path: 'self-service', loadComponent: () => import('./ss-dashboard').then(m => m.SsDashboard) },
  { path: 'self-service/profile', loadComponent: () => import('./ss-profile').then(m => m.SsProfile) },
  { path: 'self-service/payslips', loadComponent: () => import('./ss-payslips').then(m => m.SsPayslips) },
  { path: 'self-service/leave', loadComponent: () => import('./ss-leave').then(m => m.SsLeave) },
  { path: 'self-service/attendance', loadComponent: () => import('./ss-attendance').then(m => m.SsAttendance) },
  { path: 'self-service/tasks', loadComponent: () => import('./ss-tasks').then(m => m.SsTasks) },
];

export const SELF_SERVICE_MENU = {
  label: 'My Portal',
  items: [
    { label: 'Dashboard', link: '/self-service', perm: 'HR.SELF_SERVICE' },
    { label: 'My Profile', link: '/self-service/profile', perm: 'HR.SELF_SERVICE' },
    { label: 'My Payslips', link: '/self-service/payslips', perm: 'HR.SELF_SERVICE' },
    { label: 'My Leave', link: '/self-service/leave', perm: 'HR.SELF_SERVICE' },
    { label: 'My Attendance', link: '/self-service/attendance', perm: 'HR.SELF_SERVICE' },
    { label: 'My Tasks', link: '/self-service/tasks', perm: 'HR.SELF_SERVICE' },
  ],
};
