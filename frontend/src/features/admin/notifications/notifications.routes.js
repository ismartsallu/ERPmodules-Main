export const NOTIFICATIONS_ROUTES = [
  { path: 'notifications', loadComponent: () => import('./notifications-page').then(m => m.NotificationsPage) },
];

/** perm '' = every signed-in user; the shell's can() filter must treat '' as allowed (or skip the check for this group). */
export const NOTIFICATIONS_MENU = {
  label: 'Notifications',
  items: [{ label: 'Notifications', link: '/notifications', perm: '' }],
};
