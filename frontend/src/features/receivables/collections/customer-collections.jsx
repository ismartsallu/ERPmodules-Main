import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiButton, UiSelect, UiTag, fmtNumber, humanize, useToast } from '@/components/ui';
import { ActivityDialog } from './activity-dialog';
import { disputeSeverity, instSeverity, letterSeverity, planSeverity } from './coll-util';
import { DisputeOpenDialog, DisputeResolveDialog } from './dispute-dialogs';
import { PlanDialog } from './plan-dialog';

/** Everything the collector needs for one customer: activities timeline, disputes, payment plans / promises and dunning history. */
export function CustomerCollections() {
  const toast = useToast();
  const { id: idParam } = useParams();
  const id = Number(idParam);
  const navigate = useNavigate();
  const auth = useAuth();

  const [name, setName] = useState('');
  const [acts, setActs] = useState([]);
  const [disputes, setDisputes] = useState([]);
  const [plans, setPlans] = useState([]);
  const [history, setHistory] = useState([]);
  const [collectors, setCollectors] = useState([]);
  const [collector, setCollector] = useState(null);
  const [actDlg, setActDlg] = useState(false);
  const [disDlg, setDisDlg] = useState(false);
  const [resDlg, setResDlg] = useState(false);
  const [planDlg, setPlanDlg] = useState(false);
  const [target, setTarget] = useState(null);

  const reload = useCallback(async () => {
    try {
      const [a, d, p, h] = await Promise.all([
        http.get('/api/ar/collections/activities', { params: { customerId: String(id) } }),
        http.get('/api/ar/disputes', { params: { customerId: String(id), pageSize: '100' } }),
        http.get('/api/ar/payment-plans', { params: { customerId: String(id) } }),
        http.get(`/api/ar/customers/${id}/dunning-history`),
      ]);
      setActs(a);
      setDisputes(d.rows);
      setPlans(p);
      setHistory(h);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load collections data', detail: errorText(e) });
    }
  }, [id, toast]);

  useEffect(() => {
    let active = true;
    http
      .get('/api/ar/collections/collectors')
      .then(v => {
        if (active) setCollectors(v);
      })
      .catch(() => {});
    http
      .get(`/api/ar/customers/${id}`)
      .then(c => {
        if (!active) return;
        setName(c.customer.name);
        setCollector(c.customer.collectorUserId);
        breadcrumbService.setDetail(c.customer.name);
      })
      .catch(() => {});
    reload();
    return () => {
      active = false;
    };
  }, [id, reload]);

  const resolve = d => {
    setTarget(d);
    setResDlg(true);
  };

  const done = async a => {
    try {
      await http.post(`/api/ar/collections/activities/${a.id}/done`, {});
      await reload();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Action failed', detail: errorText(e) });
    }
  };

  const cancelPlan = async p => {
    try {
      await http.post(`/api/ar/payment-plans/${p.id}/cancel`, {});
      await reload();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Action failed', detail: errorText(e) });
    }
  };

  const setCollectorVal = async val => {
    setCollector(val);
    try {
      await http.put(`/api/ar/customers/${id}/collector`, { collectorUserId: val });
      toast.add({ severity: 'success', summary: 'Collector updated' });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not set the collector', detail: errorText(e) });
    }
  };

  return (
    <>
      <PageHeader title={name || 'Customer'} subtitle="Collections">
        <UiButton label="Account" severity="secondary" outlined onClick={() => navigate(`/ar/customers/${id}/account`)} />
        {auth.can('AR.COLLECTIONS') && <UiButton icon="plus" label="Log activity" onClick={() => setActDlg(true)} />}
      </PageHeader>
      {auth.can('AR.COLLECTIONS') && (
        <section className="toolbar" aria-label="Collector">
          <div className="field">
            <label htmlFor="cc-col">Collector</label>
            <UiSelect
              inputId="cc-col"
              options={collectors}
              optionLabel="name"
              optionValue="id"
              value={collector}
              onChange={setCollectorVal}
              showClear
              placeholder="Unassigned"
              ariaLabel="Collector"
            />
          </div>
        </section>
      )}

      <div className="surface-card">
        <h2 className="form-section">Activities</h2>
        {acts.length === 0 ? (
          <p className="text-muted">No activities logged.</p>
        ) : (
          acts.map(a => (
            <div key={a.id} className="mb-3">
              <b>{humanize(a.type)}</b>{' '}
              <span className="text-muted">
                {a.createdAt.slice(0, 10)}
                {a.collectorName ? ' · ' + a.collectorName : ''}
                {a.contactName ? ' · ' + a.contactName : ''}
              </span>{' '}
              {a.outcome && <UiTag value={a.outcome} severity="info" />}
              <div>{a.notes}</div>
              {a.followUpDate && (
                <div className="text-muted">
                  Follow-up {a.followUpDate}{' '}
                  {a.followUpDone ? (
                    '(done)'
                  ) : auth.can('AR.COLLECTIONS') ? (
                    <UiButton label="Mark done" size="small" text onClick={() => done(a)} />
                  ) : null}
                </div>
              )}
            </div>
          ))
        )}
      </div>

      <div className="surface-card">
        <h2 className="form-section">Disputes</h2>
        {auth.can('AR.COLLECTIONS') && (
          <UiButton icon="plus" label="Open dispute" severity="secondary" outlined onClick={() => setDisDlg(true)} />
        )}
        <div className="ui-table-wrap">
          <table className="ui-table">
            <thead>
              <tr>
                <th>Invoice</th>
                <th>Category</th>
                <th>Reason</th>
                <th>Status</th>
                <th className="num">Disputed</th>
                <th>Resolution</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {disputes.length === 0 ? (
                <tr>
                  <td colSpan={7} className="text-muted">
                    No disputes.
                  </td>
                </tr>
              ) : (
                disputes.map(d => (
                  <tr key={d.id}>
                    <td>
                      <b>{d.transactionNumber}</b>
                    </td>
                    <td>{humanize(d.category)}</td>
                    <td>{humanize(d.reason)}</td>
                    <td>
                      <UiTag value={d.status} severity={disputeSeverity(d.status)} />
                    </td>
                    <td className="num">
                      {d.currency} {fmtNumber(d.amount, '1.2-2')}
                    </td>
                    <td>{d.resolution}</td>
                    <td className="num">
                      {d.status === 'Open' && auth.can('AR.COLLECTIONS') && (
                        <UiButton label="Resolve" size="small" text onClick={() => resolve(d)} />
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      <div className="surface-card">
        <h2 className="form-section">Payment plans and promises to pay</h2>
        {auth.can('AR.COLLECTIONS') && (
          <UiButton icon="plus" label="New plan / promise" severity="secondary" outlined onClick={() => setPlanDlg(true)} />
        )}
        {plans.length === 0 ? (
          <p className="text-muted">No payment plans.</p>
        ) : (
          plans.map(p => (
            <div key={p.id} className="mt-3">
              <b>{p.number}</b>{' '}
              <span className="text-muted">
                {p.isPromise ? 'Promise to pay' : 'Payment plan'} · {p.currency} {fmtNumber(p.totalAmount, '1.2-2')}
              </span>{' '}
              <UiTag value={p.status} severity={planSeverity(p.status)} />{' '}
              {p.status === 'Active' && auth.can('AR.COLLECTIONS') && (
                <UiButton label="Cancel" size="small" severity="danger" text onClick={() => cancelPlan(p)} />
              )}
              {p.notes && <div className="text-muted">{p.notes}</div>}
              <div className="ui-table-wrap">
                <table className="ui-table">
                  <thead>
                    <tr>
                      <th>#</th>
                      <th>Due</th>
                      <th className="num">Amount</th>
                      <th className="num">Received</th>
                      <th>Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {p.installments.map(i => (
                      <tr key={i.id}>
                        <td>{i.sequence}</td>
                        <td>{i.dueDate}</td>
                        <td className="num">{fmtNumber(i.amount, '1.2-2')}</td>
                        <td className="num">{fmtNumber(i.amountReceived, '1.2-2')}</td>
                        <td>
                          <UiTag value={i.status} severity={instSeverity(i.status)} />
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          ))
        )}
      </div>

      <div className="surface-card">
        <h2 className="form-section">Dunning history</h2>
        <div className="ui-table-wrap">
          <table className="ui-table">
            <thead>
              <tr>
                <th>Run</th>
                <th>As of</th>
                <th>Level</th>
                <th className="num">Overdue</th>
                <th>Status</th>
                <th>Sent</th>
              </tr>
            </thead>
            <tbody>
              {history.length === 0 ? (
                <tr>
                  <td colSpan={6} className="text-muted">
                    No dunning letters yet.
                  </td>
                </tr>
              ) : (
                history.map(h => (
                  <tr key={h.id}>
                    <td>{h.runNumber}</td>
                    <td>{h.asOfDate}</td>
                    <td>{h.levelName}</td>
                    <td className="num">{fmtNumber(h.overdueAmount, '1.2-2')}</td>
                    <td>
                      <UiTag value={h.status} severity={letterSeverity(h.status)} />
                      {h.skipReason && <span className="text-muted"> {humanize(h.skipReason)}</span>}
                    </td>
                    <td>{h.sentAt?.slice(0, 10)}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      <ActivityDialog visible={actDlg} onVisibleChange={setActDlg} customerId={id} customerName={name} onSaved={reload} />
      <DisputeOpenDialog visible={disDlg} onVisibleChange={setDisDlg} fixedCustomer={id} onSaved={reload} />
      <DisputeResolveDialog visible={resDlg} onVisibleChange={setResDlg} dispute={target} onSaved={reload} />
      <PlanDialog visible={planDlg} onVisibleChange={setPlanDlg} customerId={id} onSaved={reload} />
    </>
  );
}
