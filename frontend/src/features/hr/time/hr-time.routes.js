export const HR_TIME_ROUTES = [
  { path: 'hr/time/shifts', loadComponent: () => import('./shifts').then((m) => m.Shifts) },
  { path: 'hr/time/holidays', loadComponent: () => import('./holidays').then((m) => m.Holidays) },
  { path: 'hr/time/attendance', loadComponent: () => import('./attendance').then((m) => m.Attendance) },
  { path: 'hr/time/punches', loadComponent: () => import('./punches').then((m) => m.Punches) },
  { path: 'hr/time/overtime', loadComponent: () => import('./overtime').then((m) => m.Overtime) },
  { path: 'hr/leave/types', loadComponent: () => import('./leave-types').then((m) => m.LeaveTypes) },
  { path: 'hr/leave/requests', loadComponent: () => import('./leave-requests').then((m) => m.LeaveRequests) },
  { path: 'hr/leave/balances', loadComponent: () => import('./leave-balances').then((m) => m.LeaveBalances) },
  { path: 'hr/leave/calendar', loadComponent: () => import('./leave-calendar').then((m) => m.LeaveCalendar) },
];

export const HR_TIME_MENU = {
  label: 'Time & Leave',
  items: [
    { label: 'Attendance', link: '/hr/time/attendance', perm: 'HR.TIME' },
    { label: 'Punches & import', link: '/hr/time/punches', perm: 'HR.TIME' },
    { label: 'Overtime approval', link: '/hr/time/overtime', perm: 'HR.VIEW' },
    { label: 'Shifts', link: '/hr/time/shifts', perm: 'HR.VIEW' },
    { label: 'Public holidays', link: '/hr/time/holidays', perm: 'HR.VIEW' },
    { label: 'Leave requests', link: '/hr/leave/requests', perm: 'HR.LEAVE_ADMIN' },
    { label: 'Leave balances', link: '/hr/leave/balances', perm: 'HR.LEAVE_ADMIN' },
    { label: 'Leave calendar', link: '/hr/leave/calendar', perm: 'HR.VIEW' },
    { label: 'Leave types', link: '/hr/leave/types', perm: 'HR.VIEW' },
  ],
};
