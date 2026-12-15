import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { AP_INQUIRY_MENU } from '@/features/payables/inquiry/ap-inquiry.routes';
import { AP_INVOICES_MENU } from '@/features/payables/invoices/ap-invoices.routes';
import { AP_PAYMENTS_MENU } from '@/features/payables/payments/ap-payments.routes';
import { AR_COLLECTIONS_MENU } from '@/features/receivables/collections/ar-collections.routes';
import { AR_CUSTOMERS_MENU } from '@/features/receivables/customers/ar-customers.routes';
import { AR_EXTRAS_MENU } from '@/features/receivables/extras/ar-extras.routes';
import { AR_RECEIPTS_MENU } from '@/features/receivables/receipts/ar-receipts.routes';
import { AR_TXN_MENU } from '@/features/receivables/transactions/ar-txn.routes';
import { CM_MENU } from '@/features/cash-management/cm.routes';
import { COMMON_MENU } from '@/features/admin/common/common.routes';
import { useAuth } from '@/lib/auth';
import { CUSTOM_FIELDS_MENU } from '@/features/admin/custom-fields/custom-fields.routes';
import { GL_BUDGET_MENU } from '@/features/gl/budget/gl-budget.routes';
import { GL_COA_MENU } from '@/features/gl/coa/gl-coa.routes';
import { GL_INQUIRY_MENU } from '@/features/gl/inquiry/gl-inquiry.routes';
import { GL_JOURNALS_MENU } from '@/features/gl/journals/gl-journals.routes';
import { HR_SETTLEMENT_MENU } from '@/features/hr/settlement/hr-settlement.routes';
import { HR_TIME_MENU } from '@/features/hr/time/hr-time.routes';
import { HR_MENU } from '@/features/hr/core/hr.routes';
import { INV_ITEM_TOOLS_MENU } from '@/features/inventory/item-tools/inv-item-tools.routes';
import { INV_ITEMS_MENU } from '@/features/inventory/items/inv-items.routes';
import { INV_PHYSICAL_MENU } from '@/features/inventory/physical/inv-physical.routes';
import { INV_PLANNING_MENU } from '@/features/inventory/planning/inv-planning.routes';
import { INV_SETUP_MENU } from '@/features/inventory/setup/inv-setup.routes';
import { INV_INTERNAL_MENU } from '@/features/inventory/transactions/internal.routes';
import { INV_TXN_MENU } from '@/features/inventory/transactions/inv-txn.routes';
import { INV_UOM_MENU } from '@/features/inventory/uom/inv-uom.routes';
import { NotificationBell } from '@/features/admin/notifications/notification-bell';
import { NOTIFICATIONS_MENU } from '@/features/admin/notifications/notifications.routes';
import { OM_MENU } from '@/features/sales/om.routes';
import { PAYROLL_MENU } from '@/features/hr/payroll/payroll.routes';
import { PO_ORDERS_MENU } from '@/features/purchasing/orders/po-orders.routes';
import { PO_RECEIVING_MENU } from '@/features/purchasing/receiving/po-receiving.routes';
import { PO_REQ_MENU } from '@/features/purchasing/requisitions/po-req.routes';
import { PO_RFQ_MENU } from '@/features/purchasing/rfq/po-rfq.routes';
import { PO_SUPPLIERS_MENU } from '@/features/purchasing/suppliers/po-suppliers.routes';
import { REPORTS_MENU } from '@/features/reports/reports.routes';
import { SELF_SERVICE_MENU } from '@/features/self-service/self-service.routes';
import { TAX_MENU } from '@/features/tax/tax.routes';
import { UiButton, UiIcon, UiMenu } from '@/components/ui';
import { WORKFLOW_MENU } from '@/features/admin/workflow/workflow.routes';
import { ZATCA_MENU } from '@/features/zatca/zatca.routes';
import { BrandLogo } from './brand';
import { breadcrumbService, useBreadcrumbDetail } from './breadcrumb';

const SECTIONS = [
  {
    label: 'Finance',
    groups: [
      { label: 'General Ledger', items: [...GL_JOURNALS_MENU.items, ...GL_INQUIRY_MENU.items, ...GL_COA_MENU.items] },
      GL_BUDGET_MENU,
      { label: 'Payables', items: [...AP_INVOICES_MENU.items, ...AP_PAYMENTS_MENU.items, ...AP_INQUIRY_MENU.items] },
      { label: 'Receivables', items: [...AR_CUSTOMERS_MENU.items, AR_TXN_MENU.items[0], ...AR_RECEIPTS_MENU.items, ...AR_TXN_MENU.items.slice(1)] },
      AR_COLLECTIONS_MENU,
      AR_EXTRAS_MENU,
      CM_MENU,
      TAX_MENU,
      ZATCA_MENU,
    ],
  },
  {
    label: 'Supply chain',
    groups: [
      OM_MENU,
      { label: 'Purchasing', items: [...PO_REQ_MENU.items, ...PO_RFQ_MENU.items, ...PO_ORDERS_MENU.items, ...PO_SUPPLIERS_MENU.items] },
      PO_RECEIVING_MENU,
      { label: 'Inventory', items: [...INV_ITEMS_MENU.items, ...INV_ITEM_TOOLS_MENU.items] },
      { label: 'Inventory Transactions', items: [...INV_TXN_MENU.items, ...INV_INTERNAL_MENU.items] },
      { label: 'Inventory Planning', items: [...INV_PHYSICAL_MENU.items, ...INV_PLANNING_MENU.items] },
      { label: 'Inventory Setup', items: [...INV_SETUP_MENU.items, ...INV_UOM_MENU.items] },
    ],
  },
  { label: 'People', groups: [HR_MENU, HR_TIME_MENU, PAYROLL_MENU, HR_SETTLEMENT_MENU] },
  {
    label: 'Workspace',
    groups: [
      SELF_SERVICE_MENU,
      WORKFLOW_MENU,
      REPORTS_MENU,
      NOTIFICATIONS_MENU,
      { label: 'Help', icon: 'play', items: [{ label: 'Walkthrough videos', link: '/walkthroughs', perm: '' }] },
    ],
  },
  {
    label: 'Administration',
    groups: [
      {
        label: 'Organisation',
        items: [
          { label: 'Currencies', link: '/org/currencies', perm: 'ORG.VIEW' },
          { label: 'Exchange Rates', link: '/org/exchange-rates', perm: 'ORG.VIEW' },
          { label: 'Legal Entities', link: '/org/legal-entities', perm: 'ORG.VIEW' },
          { label: 'Fiscal Calendars', link: '/org/calendars', perm: 'ORG.VIEW' },
          { label: 'Ledgers', link: '/org/ledgers', perm: 'ORG.VIEW' },
          { label: 'Accounting Periods', link: '/org/periods', perm: 'ORG.VIEW' },
          { label: 'Operating Units', link: '/org/operating-units', perm: 'ORG.VIEW' },
          { label: 'Locations', link: '/org/locations', perm: 'ORG.VIEW' },
        ],
      },
      {
        label: 'Users & Roles',
        items: [
          { label: 'Users', link: '/admin/users', perm: 'MANAGE_USERS' },
          { label: 'Roles', link: '/admin/roles', perm: 'MANAGE_USERS' },
        ],
      },
      { label: 'Setup', items: [...COMMON_MENU.items, ...CUSTOM_FIELDS_MENU.items] },
      { label: 'My Account', items: [{ label: 'Account Security', link: '/account/security', perm: '' }] },
    ],
  },
];

export const GROUP_ICONS = {
  'General Ledger': 'book',
  Budget: 'wallet',
  Budgeting: 'wallet',
  Tax: 'percentage',
  Workflow: 'check-square',
  Reports: 'chart-bar',
  Notifications: 'bell',
  Organisation: 'sitemap',
  'Users & Roles': 'users',
  Setup: 'cog',
  'My Account': 'user',
  Inventory: 'box',
  'Inventory Transactions': 'arrow-right',
  Purchasing: 'file-edit',
  Receiving: 'inbox',
  Payables: 'wallet',
  Receivables: 'chart-bar',
  'E-invoicing': 'file-pdf',
  'Order Management': 'tags',
  Collections: 'clock',
  'Receivables tools': 'calculator',
  'Cash Management': 'building',
  'Inventory Setup': 'warehouse',
  'Inventory Planning': 'calculator',
  HR: 'users',
  'Time & Leave': 'calendar',
  'End of Service': 'flag',
  Payroll: 'wallet',
  'My Portal': 'user',
};

/** The menu with only the pages the user may open (sidebar and dashboard apps). */
export function visibleMenu(auth) {
  return SECTIONS.map(s => ({
    ...s,
    groups: s.groups.map(g => ({ ...g, items: g.items.filter(i => !i.perm || auth.can(i.perm)) })).filter(g => g.items.length),
  })).filter(s => s.groups.length);
}

export const store = {
  get: k => {
    try {
      return localStorage.getItem(k);
    } catch {
      return null;
    }
  },
  set: (k, v) => {
    try {
      localStorage.setItem(k, v);
    } catch {
      /* storage blocked */
    }
  },
};

export function Shell() {
  const auth = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const crumbDetail = useBreadcrumbDetail();

  const [navOpen, setNavOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(() => store.get('erp.rail') === '1');
  const [dark, setDark] = useState(() => document.documentElement.classList.contains('app-dark'));
  const [rtl, setRtl] = useState(() => document.documentElement.dir === 'rtl');
  const [openGroups, setOpenGroups] = useState({});
  const [paletteOpen, setPaletteOpen] = useState(false);
  const [query, setQuery] = useState('');
  const [idx, setIdx] = useState(0);

  const pinRef = useRef(null);
  const userMenuRef = useRef(null);
  const lastFocusRef = useRef(null);

  const url = location.pathname;

  useEffect(() => {
    breadcrumbService.setDetail(null);
  }, [url]);

  const menu = useMemo(() => visibleMenu(auth), [auth]);
  const groups = useMemo(() => menu.flatMap(s => s.groups), [menu]);

  const activeLink = useMemo(() => {
    let best = null;
    for (const g of groups) {
      for (const i of g.items) {
        if ((url === i.link || url.startsWith(i.link + '/')) && (!best || i.link.length > best.link.length)) {
          best = { ...i, group: g.label };
        }
      }
    }
    return best;
  }, [groups, url]);

  const titleOf = u => (u.split('/').filter(Boolean).pop() ?? '').replace(/-/g, ' ').replace(/^\w/, c => c.toUpperCase());

  const crumbs = useMemo(() => {
    const home = { label: 'Dashboard', link: '/' };
    if (url === '/') return [];
    if (!activeLink) return [home, { label: titleOf(url) }];
    const out = [home, { label: activeLink.group }, { label: activeLink.label, link: activeLink.link }];
    if (url !== activeLink.link) out.push({ label: crumbDetail ?? (url.endsWith('/new') ? 'New' : 'Details') });
    return out;
  }, [url, activeLink, crumbDetail]);

  const initials = useMemo(
    () =>
      (auth.me?.fullName ?? '?')
        .split(/\s+/)
        .filter(Boolean)
        .slice(0, 2)
        .map(w => w[0].toUpperCase())
        .join(''),
    [auth.me?.fullName],
  );

  const iconOf = g => g.icon ?? GROUP_ICONS[g.label] ?? 'folder';
  const hasActive = g => g.items.some(i => i.link === activeLink?.link);
  const isOpen = g => (!collapsed || navOpen ? (openGroups[g.label] ?? hasActive(g)) : false);

  const toggleGroup = g => {
    if (collapsed && !navOpen) {
      setCollapsed(false);
      store.set('erp.rail', '0');
      setOpenGroups(o => ({ ...o, [g.label]: true }));
      return;
    }
    setOpenGroups(o => ({ ...o, [g.label]: !isOpen(g) }));
  };

  const toggleRail = () => {
    const next = !collapsed;
    setCollapsed(next);
    store.set('erp.rail', next ? '1' : '0');
  };

  const toggleTheme = () => {
    const next = !dark;
    setDark(next);
    document.documentElement.classList.toggle('app-dark', next);
    store.set('erp.theme', next ? 'dark' : 'light');
  };

  const toggleDir = () => {
    const next = !rtl;
    setRtl(next);
    document.documentElement.dir = next ? 'rtl' : 'ltr';
    document.documentElement.lang = next ? 'ar' : 'en';
  };

  const userMenu = useMemo(
    () => [
      { label: 'Account Security', icon: 'shield', routerLink: '/account/security' },
      { label: dark ? 'Light mode' : 'Dark mode', icon: dark ? 'sun' : 'moon', command: () => toggleTheme() },
      { separator: true },
      { label: 'Sign out', icon: 'sign-out', command: () => auth.logout() },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [dark, auth],
  );

  const results = useMemo(() => {
    const q = query.trim().toLowerCase();
    const all = [
      ...groups.flatMap(g => g.items.map(i => ({ label: i.label, group: g.label, icon: iconOf(g), link: i.link }))),
      { label: dark ? 'Switch to light mode' : 'Switch to dark mode', group: 'Action', icon: 'moon', run: () => toggleTheme() },
      { label: rtl ? 'Switch to English' : 'Switch to Arabic (RTL)', group: 'Action', icon: 'globe', run: () => toggleDir() },
      { label: 'Sign out', group: 'Action', icon: 'sign-out', run: () => auth.logout() },
    ];
    return (q ? all.filter(e => (e.label + ' ' + e.group).toLowerCase().includes(q)) : all).slice(0, 30);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [query, groups, dark, rtl]);

  const openPalette = () => {
    lastFocusRef.current = document.activeElement;
    setQuery('');
    setIdx(0);
    setPaletteOpen(true);
    setTimeout(() => pinRef.current?.focus());
  };

  const closePalette = () => {
    setPaletteOpen(false);
    setTimeout(() => lastFocusRef.current?.focus?.());
  };

  const choose = e => {
    setPaletteOpen(false);
    if (e.link) navigate(e.link);
    else e.run?.();
  };

  const onPaletteKey = e => {
    const n = results.length;
    if (e.key === 'ArrowDown') {
      e.preventDefault();
      const next = (idx + 1) % Math.max(n, 1);
      setIdx(next);
      setTimeout(() => document.getElementById('pal-' + next)?.scrollIntoView({ block: 'nearest' }));
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      const next = (idx - 1 + n) % Math.max(n, 1);
      setIdx(next);
      setTimeout(() => document.getElementById('pal-' + next)?.scrollIntoView({ block: 'nearest' }));
    } else if (e.key === 'Enter') {
      const r = results[idx];
      if (r) choose(r);
    } else if (e.key === 'Escape') {
      closePalette();
    } else if (e.key === 'Tab') {
      e.preventDefault();
    }
  };

  useEffect(() => {
    const onKey = e => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        paletteOpen ? closePalette() : openPalette();
      }
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [paletteOpen]);

  return (
    <>
      <a className="skip-link" href="#main">
        Skip to content
      </a>
      <div className={`flex min-h-screen ${collapsed ? 'rail' : ''}`.trim()}>
        {navOpen && (
          <div
            className="fixed inset-0 z-[25] bg-black/50 backdrop-blur-sm min-[901px]:hidden"
            onClick={() => setNavOpen(false)}
          ></div>
        )}
        <aside className={`sidenav ${navOpen ? 'open' : ''}`.trim()}>
          <Link
            className="nav-brand flex h-16 shrink-0 items-center gap-3 border-b border-[var(--nav-line)] px-5 text-[var(--nav-strong)] hover:no-underline"
            to="/"
            aria-label="ERP Modules home"
            onClick={() => setNavOpen(false)}
          >
            <BrandLogo size={24} tone="dark" />
          </Link>
          <nav className="nav-scroll" aria-label="Main">
            <Link
              className={`nav-group-btn ${url === '/' ? 'active' : ''}`.trim()}
              to="/"
              title="Dashboard"
              onClick={() => setNavOpen(false)}
            >
              <UiIcon name="home" />
              <span className="nav-label">Dashboard</span>
            </Link>
            {menu.map(s => (
              <div key={s.label}>
                <div className="nav-section">{s.label}</div>
                {s.groups.map(g => (
                  <div key={g.label}>
                    <button
                      type="button"
                      className={`nav-group-btn ${hasActive(g) ? 'has-active' : ''} ${collapsed && !navOpen && hasActive(g) ? 'active' : ''}`.trim()}
                      aria-expanded={isOpen(g)}
                      title={g.label}
                      onClick={() => toggleGroup(g)}
                    >
                      <UiIcon name={iconOf(g)} />
                      <span className="nav-label">{g.label}</span>
                      <UiIcon className="chev" name="chevron-down" />
                    </button>
                    {isOpen(g) && (
                      <div className="nav-items">
                        {g.items.map(i => {
                          const isActive = activeLink?.link === i.link;
                          return (
                            <Link
                              key={i.link}
                              className={`nav-item ${isActive ? 'active' : ''}`.trim()}
                              to={i.link}
                              aria-current={isActive ? 'page' : undefined}
                              onClick={() => setNavOpen(false)}
                            >
                              {i.label}
                            </Link>
                          );
                        })}
                      </div>
                    )}
                  </div>
                ))}
              </div>
            ))}
          </nav>
          <div className="shrink-0 border-t border-[var(--nav-line)] p-3">
            <button
              type="button"
              className="nav-user flex w-full cursor-pointer items-center gap-3 rounded-xl border-0 bg-transparent p-2 text-start hover:bg-[var(--nav-hover)]"
              aria-label="User menu"
              aria-haspopup="menu"
              onClick={e => userMenuRef.current?.toggle(e)}
            >
              <span className="grid size-9 shrink-0 place-items-center rounded-full bg-gradient-to-br from-[#2a8af0] to-[#0b2a6b] text-xs font-semibold text-white">
                {initials}
              </span>
              <span className="nav-user-text min-w-0 flex-1">
                <span className="block truncate text-[13px] font-semibold text-[var(--nav-strong)]">{auth.me?.fullName}</span>
                <span className="block truncate text-[11.5px] text-[var(--nav-muted)]">{auth.me?.email}</span>
              </span>
              <UiIcon className="nav-user-text text-[var(--nav-muted)]" name="ellipsis-v" />
            </button>
            <UiMenu ref={userMenuRef} items={userMenu} />
          </div>
        </aside>

        <div className="flex min-w-0 flex-1 flex-col">
          <header className="topbar">
            <span className="min-[901px]:hidden">
              <UiButton icon="bars" text severity="secondary" ariaLabel="Open menu" onClick={() => setNavOpen(!navOpen)} />
            </span>
            <span className="max-[900px]:hidden">
              <UiButton
                icon="angle-double-left"
                text
                severity="secondary"
                ariaLabel={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
                onClick={toggleRail}
              />
            </span>
            <nav className="crumbs" aria-label="Breadcrumb">
              <ol>
                {crumbs.map((c, index) => {
                  const first = index === 0;
                  const last = index === crumbs.length - 1;
                  return (
                    <li key={index} aria-current={last ? 'page' : undefined}>
                      {!first && <UiIcon className="sep" name="chevron-right" />}
                      {last ? (
                        <span>{c.label}</span>
                      ) : c.link ? (
                        <Link to={c.link}>
                          {first && <UiIcon name="home" />}
                          {c.label}
                        </Link>
                      ) : (
                        <span className="px-1.5">{c.label}</span>
                      )}
                    </li>
                  );
                })}
              </ol>
            </nav>
            <span className="flex-1"></span>
            <button
              type="button"
              className="flex h-9 min-w-56 cursor-pointer items-center gap-2 rounded-lg border border-transparent bg-field px-3 text-[13px] text-muted transition-colors hover:border-line-strong max-[900px]:min-w-0"
              onClick={openPalette}
              aria-label="Search and commands (Ctrl+K)"
            >
              <UiIcon name="search" />
              <span className="flex-1 text-start max-[900px]:hidden">Search…</span>
              <kbd className="max-[900px]:hidden">Ctrl K</kbd>
            </button>
            <UiButton
              label={rtl ? 'EN' : 'ع'}
              text
              severity="secondary"
              size="small"
              ariaLabel={rtl ? 'Switch to English' : 'Switch to Arabic (RTL)'}
              onClick={toggleDir}
            />
            <UiButton
              icon={dark ? 'sun' : 'moon'}
              text
              severity="secondary"
              ariaLabel={dark ? 'Switch to light mode' : 'Switch to dark mode'}
              onClick={toggleTheme}
            />
            {!auth.mfaPending && <NotificationBell />}
          </header>
          <main className="content" id="main" tabIndex={-1}>
            <Outlet />
          </main>
        </div>
      </div>

      {paletteOpen && (
        <div
          className="fixed inset-0 z-[1100] flex items-start justify-center bg-black/50 pt-[12vh] backdrop-blur-sm"
          onClick={closePalette}
        >
          <div
            className="w-[min(580px,94vw)] overflow-hidden rounded-2xl border border-line bg-surface shadow-2xl"
            role="dialog"
            aria-modal="true"
            aria-label="Command palette"
            onClick={e => e.stopPropagation()}
          >
            <div className="flex items-center gap-3 border-b border-line px-4 py-3 text-muted">
              <UiIcon name="search" />
              <input
                ref={pinRef}
                type="text"
                role="combobox"
                aria-expanded="true"
                aria-controls="pal-list"
                aria-label="Search pages and actions"
                placeholder="Search pages and actions…"
                className="flex-1 border-0 bg-transparent text-[15px] text-fg outline-none focus-visible:outline-none"
                aria-activedescendant={`pal-${idx}`}
                value={query}
                onChange={e => {
                  setQuery(e.target.value);
                  setIdx(0);
                }}
                onKeyDown={onPaletteKey}
              />
              <kbd>Esc</kbd>
            </div>
            <ul id="pal-list" role="listbox" aria-label="Results" className="m-0 max-h-[360px] list-none overflow-y-auto p-2">
              {results.length === 0 ? (
                <li className="py-6 text-center text-muted">No matches</li>
              ) : (
                results.map((e, n) => (
                  <li
                    key={e.label + e.group}
                    role="option"
                    id={`pal-${n}`}
                    aria-selected={n === idx}
                    onMouseEnter={() => setIdx(n)}
                    onClick={() => choose(e)}
                    className={`flex cursor-pointer items-center gap-3 rounded-lg px-3 py-2.5 ${n === idx ? 'bg-primary-soft' : ''}`.trim()}
                  >
                    <UiIcon name={e.icon} className={n === idx ? 'text-primary' : 'text-muted'} />
                    <span className="flex-1">{e.label}</span>
                    <small className="text-muted">{e.group}</small>
                  </li>
                ))
              )}
            </ul>
          </div>
        </div>
      )}
    </>
  );
}
