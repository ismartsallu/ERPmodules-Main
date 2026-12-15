import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiSelect, UiTableWrap, UiTag, fmtNumber, humanize, useToast } from '@/components/ui';
import { ActivityDialog } from './activity-dialog';
import { today } from './coll-util';

/** Collector worklist: customers with overdue balances, biggest first. */
export function CollectorWorklist() {
  const toast = useToast();
  const auth = useAuth();
  const navigate = useNavigate();

  const [collectors, setCollectors] = useState([]);
  const [collector, setCollector] = useState(null);
  const [asOf, setAsOf] = useState(() => today());
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [dlg, setDlg] = useState(false);
  const [target, setTarget] = useState(null);

  const load = useCallback(
    async (col = collector, date = asOf) => {
      const params = { asOf: date };
      if (col) params.collectorUserId = String(col);
      setLoading(true);
      try {
        setRows(await http.get('/api/ar/collections/worklist', { params }));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load the worklist', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [collector, asOf, toast],
  );

  useEffect(() => {
    http
      .get('/api/ar/collections/collectors')
      .then(setCollectors)
      .catch(() => {});
  }, []);

  useEffect(() => {
    load(collector, asOf);
  }, [collector, asOf, load]);

  const log = r => {
    setTarget(r);
    setDlg(true);
  };

  return (
    <>
      <PageHeader title="Collector worklist" subtitle="Customers with overdue balances (functional currency)" />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="wl-col">Collector</label>
          <UiSelect
            inputId="wl-col"
            options={collectors}
            optionLabel="name"
            optionValue="id"
            value={collector}
            onChange={setCollector}
            showClear
            placeholder="All"
            ariaLabel="Collector"
          />
        </div>
        <div className="field">
          <label htmlFor="wl-asof">As of</label>
          <input id="wl-asof" className="ui-input" type="date" value={asOf} onChange={e => setAsOf(e.target.value)} />
        </div>
        <UiButton icon="refresh" label="Refresh" severity="secondary" outlined onClick={() => load(collector, asOf)} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Customer</th>
              <th>Collector</th>
              <th className="num">Overdue</th>
              <th className="num">Oldest (days)</th>
              <th>Last activity</th>
              <th>Next follow-up</th>
              <th>Disputes</th>
              <th>Plan</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="Nothing overdue" message="No customers have overdue balances for this selection." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr key={r.customerId}>
                  <td>
                    <Link to={`/ar/customers/${r.customerId}/collections`}>
                      <b>{r.customerName}</b>
                    </Link>{' '}
                    <span className="block text-muted text-xs">{r.customerNumber}</span>
                  </td>
                  <td>{r.collectorName}</td>
                  <td className="num">{fmtNumber(r.overdue, '1.2-2')}</td>
                  <td className="num">{r.oldestDaysOverdue}</td>
                  <td>
                    {r.lastActivity && (
                      <>
                        {humanize(r.lastActivity.type)}{' '}
                        <span className="text-muted">{r.lastActivity.date.slice(0, 10)}</span>
                      </>
                    )}
                  </td>
                  <td className={r.nextFollowUp && r.nextFollowUp < asOf ? 'text-danger' : undefined}>{r.nextFollowUp}</td>
                  <td>{!!r.openDisputes && <UiTag value={`${r.openDisputes} open`} severity="warn" />}</td>
                  <td>
                    {r.activePlan && <UiTag value={r.activePlan.number} severity="info" />}
                    {!!r.brokenPromises && <UiTag value={`${r.brokenPromises} broken`} severity="danger" />}
                  </td>
                  <td className="num">
                    {auth.can('AR.COLLECTIONS') && (
                      <UiButton label="Log activity" size="small" text onClick={() => log(r)} />
                    )}
                    <UiButton
                      label="Account"
                      size="small"
                      text
                      onClick={() => navigate(`/ar/customers/${r.customerId}/account`)}
                    />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <ActivityDialog
        visible={dlg}
        onVisibleChange={setDlg}
        customerId={target?.customerId ?? null}
        customerName={target?.customerName ?? ''}
        onSaved={() => load(collector, asOf)}
      />
    </>
  );
}
