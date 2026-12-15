import { Suspense, lazy } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { AP_INQUIRY_ROUTES } from '@/features/payables/inquiry/ap-inquiry.routes';
import { AP_INVOICES_ROUTES } from '@/features/payables/invoices/ap-invoices.routes';
import { AP_PAYMENTS_ROUTES } from '@/features/payables/payments/ap-payments.routes';
import { AR_COLLECTIONS_ROUTES } from '@/features/receivables/collections/ar-collections.routes';
import { AR_CUSTOMERS_ROUTES } from '@/features/receivables/customers/ar-customers.routes';
import { AR_EXTRAS_ROUTES } from '@/features/receivables/extras/ar-extras.routes';
import { AR_RECEIPTS_ROUTES } from '@/features/receivables/receipts/ar-receipts.routes';
import { AR_TXN_ROUTES } from '@/features/receivables/transactions/ar-txn.routes';
import { CM_ROUTES } from '@/features/cash-management/cm.routes';
import { COMMON_ROUTES } from '@/features/admin/common/common.routes';
import { AuthGuard } from '@/lib/auth';
import { CUSTOM_FIELDS_ROUTES } from '@/features/admin/custom-fields/custom-fields.routes';
import { FILES_ROUTES } from '@/features/admin/files/files.routes';
import { GL_BUDGET_ROUTES } from '@/features/gl/budget/gl-budget.routes';
import { GL_COA_ROUTES } from '@/features/gl/coa/gl-coa.routes';
import { GL_INQUIRY_ROUTES } from '@/features/gl/inquiry/gl-inquiry.routes';
import { GL_JOURNALS_ROUTES } from '@/features/gl/journals/gl-journals.routes';
import { HR_SETTLEMENT_ROUTES } from '@/features/hr/settlement/hr-settlement.routes';
import { HR_TIME_ROUTES } from '@/features/hr/time/hr-time.routes';
import { HR_ROUTES } from '@/features/hr/core/hr.routes';
import { INV_ITEM_TOOLS_ROUTES } from '@/features/inventory/item-tools/inv-item-tools.routes';
import { INV_ITEMS_ROUTES } from '@/features/inventory/items/inv-items.routes';
import { INV_PHYSICAL_ROUTES } from '@/features/inventory/physical/inv-physical.routes';
import { INV_PLANNING_ROUTES } from '@/features/inventory/planning/inv-planning.routes';
import { INV_SETUP_ROUTES } from '@/features/inventory/setup/inv-setup.routes';
import { INV_INTERNAL_ROUTES } from '@/features/inventory/transactions/internal.routes';
import { INV_TXN_ROUTES } from '@/features/inventory/transactions/inv-txn.routes';
import { INV_UOM_ROUTES } from '@/features/inventory/uom/inv-uom.routes';
import { Home } from '@/components/layouts/home';
import { Shell } from '@/components/layouts/shell';
import { NOTIFICATIONS_ROUTES } from '@/features/admin/notifications/notifications.routes';
import { OM_ROUTES } from '@/features/sales/om.routes';
import { ORG_PAGES, ROLES_PAGE } from '@/features/org/org.configs';
import { PAYROLL_ROUTES } from '@/features/hr/payroll/payroll.routes';
import { PO_ORDERS_ROUTES } from '@/features/purchasing/orders/po-orders.routes';
import { PO_RECEIVING_ROUTES } from '@/features/purchasing/receiving/po-receiving.routes';
import { PO_REQ_ROUTES } from '@/features/purchasing/requisitions/po-req.routes';
import { PO_RFQ_ROUTES } from '@/features/purchasing/rfq/po-rfq.routes';
import { PO_SUPPLIERS_ROUTES } from '@/features/purchasing/suppliers/po-suppliers.routes';
import { REPORTS_ROUTES } from '@/features/reports/reports.routes';
import { SECURITY_ROUTES } from '@/features/auth/security/security.routes';
import { SELF_SERVICE_ROUTES } from '@/features/self-service/self-service.routes';
import { TAX_ROUTES } from '@/features/tax/tax.routes';
import { UiSpinner } from '@/components/ui';
import { WORKFLOW_ROUTES } from '@/features/admin/workflow/workflow.routes';
import { ZATCA_ROUTES } from '@/features/zatca/zatca.routes';

const masterData = () => import('@/components/erp/master-data').then(m => m.MasterData);

export const routes = [
  { path: 'login', loadComponent: () => import('@/features/auth/login/login').then(m => m.Login) },
  { path: 'walkthroughs', loadComponent: () => import('@/features/walkthroughs/player').then(m => m.Walkthroughs) },
  {
    path: '',
    component: Shell,
    canActivate: [AuthGuard],
    children: [
      { path: '', component: Home },
      { path: 'org/periods', loadComponent: () => import('@/features/org/periods').then(m => m.Periods) },
      ...Object.entries(ORG_PAGES).map(([path, config]) => ({ path: `org/${path}`, loadComponent: masterData, data: { config } })),
      { path: 'admin/users', loadComponent: () => import('@/features/admin/platform/users').then(m => m.Users) },
      { path: 'admin/roles', loadComponent: masterData, data: { config: ROLES_PAGE } },
      ...WORKFLOW_ROUTES,
      ...COMMON_ROUTES,
      ...CUSTOM_FIELDS_ROUTES,
      ...FILES_ROUTES,
      ...NOTIFICATIONS_ROUTES,
      ...REPORTS_ROUTES,
      ...SECURITY_ROUTES,
      ...GL_COA_ROUTES,
      ...GL_JOURNALS_ROUTES,
      ...GL_INQUIRY_ROUTES,
      ...GL_BUDGET_ROUTES,
      ...TAX_ROUTES,
      ...INV_SETUP_ROUTES,
      ...INV_UOM_ROUTES,
      ...INV_ITEM_TOOLS_ROUTES,
      ...INV_ITEMS_ROUTES,
      ...INV_TXN_ROUTES,
      ...PO_RFQ_ROUTES,
      ...AR_CUSTOMERS_ROUTES,
      ...AR_TXN_ROUTES,
      ...AR_RECEIPTS_ROUTES,
      ...ZATCA_ROUTES,
      ...OM_ROUTES,
      ...AR_COLLECTIONS_ROUTES,
      ...AR_EXTRAS_ROUTES,
      ...INV_INTERNAL_ROUTES,
      ...INV_PHYSICAL_ROUTES,
      ...INV_PLANNING_ROUTES,
      ...PO_SUPPLIERS_ROUTES,
      ...PO_REQ_ROUTES,
      ...PO_ORDERS_ROUTES,
      ...PO_RECEIVING_ROUTES,
      ...AP_INVOICES_ROUTES,
      ...AP_PAYMENTS_ROUTES,
      ...AP_INQUIRY_ROUTES,
      ...CM_ROUTES,
      ...HR_ROUTES,
      ...PAYROLL_ROUTES,
      ...HR_TIME_ROUTES,
      ...HR_SETTLEMENT_ROUTES,
      ...SELF_SERVICE_ROUTES,
    ],
  },
  { path: '**', redirectTo: '' },
];

const lazyCache = new WeakMap();
function getLazy(loader) {
  let Comp = lazyCache.get(loader);
  if (!Comp) {
    Comp = lazy(async () => ({ default: await loader() }));
    lazyCache.set(loader, Comp);
  }
  return Comp;
}

function LazyRoute({ loader, data, routeKey }) {
  const Comp = getLazy(loader);
  return (
    <Suspense fallback={<div className="grid place-items-center p-12"><UiSpinner /></div>}>
      <Comp key={routeKey} {...(data ?? {})} />
    </Suspense>
  );
}

const shellRoute = routes.find(r => r.path === '');
const LoginLazy = getLazy(routes[0].loadComponent);
const WalkthroughsLazy = getLazy(routes[1].loadComponent);

export function AppRoutes() {
  return (
    <Routes>
      <Route
        path="/login"
        element={
          <Suspense fallback={<div className="grid place-items-center p-12"><UiSpinner /></div>}>
            <LoginLazy />
          </Suspense>
        }
      />
      <Route
        path="/walkthroughs"
        element={
          <Suspense fallback={<div className="grid place-items-center p-12"><UiSpinner /></div>}>
            <WalkthroughsLazy />
          </Suspense>
        }
      />
      <Route
        path="/"
        element={
          <AuthGuard>
            <Shell />
          </AuthGuard>
        }
      >
        {shellRoute.children.map((r, i) =>
          r.path === '' ? (
            <Route key="index" index element={<Home />} />
          ) : (
            <Route
              key={`${r.path}-${i}`}
              path={r.path}
              element={<LazyRoute loader={r.loadComponent} data={r.data} routeKey={r.path} />}
            />
          ),
        )}
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
