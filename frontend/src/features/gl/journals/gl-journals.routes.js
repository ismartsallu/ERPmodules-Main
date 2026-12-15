export const GL_JOURNALS_ROUTES = [
  { path: 'gl/journals', loadComponent: () => import('./journal-list').then(m => m.JournalList) },
  { path: 'gl/journals/new', loadComponent: () => import('./journal-form').then(m => m.JournalForm) },
  { path: 'gl/journals/upload', loadComponent: () => import('./journal-upload').then(m => m.JournalUpload) },
  { path: 'gl/journals/:id', loadComponent: () => import('./journal-form').then(m => m.JournalForm) },
  { path: 'gl/recurring', loadComponent: () => import('./recurring').then(m => m.Recurring) },
];

export const GL_JOURNALS_MENU = {
  label: 'General Ledger',
  items: [
    { label: 'Journals', link: '/gl/journals', perm: 'GL.VIEW' },
    { label: 'New Journal', link: '/gl/journals/new', perm: 'GL.JOURNAL_ENTER' },
    { label: 'Upload Journals', link: '/gl/journals/upload', perm: 'GL.JOURNAL_ENTER' },
    { label: 'Recurring Journals', link: '/gl/recurring', perm: 'GL.JOURNAL_ENTER' },
  ],
};
