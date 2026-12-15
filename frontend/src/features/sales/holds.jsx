import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiSelect, UiTableWrap, UiTag, fmtNumber, humanize, useToast } from '@/components/ui';

const STATUSES = ['Open', 'Released'];
const CODES = ['CREDIT_LIMIT', 'CREDIT_HOLD', 'OVERDUE', 'PRICE', 'MANUAL'];

/** Holds workbench: orders waiting on a credit or manual hold, with release (needs OM.HOLD_RELEASE). */
export function Holds() {
  const auth = useAuth();
  const toast = useToast();

  const [status, setStatus] = useState('Open');
  const [code, setCode] = useState(null);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [open, setOpen] = useState(false);
  const [target, setTarget] = useState(null);
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(
    async (st = status, c = code) => {
      const params = { status: st };
      if (c) params.code = c;
      setLoading(true);
      try {
        setRows(await http.get('/api/om/holds', { params }));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load holds', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [status, code, toast],
  );

  useEffect(() => {
    load('Open', null);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const ask = h => {
    setTarget(h);
    setReason('');
    setError('');
    setOpen(true);
  };

  const release = async () => {
    setBusy(true);
    setError('');
    try {
      await http.post(`/api/om/holds/${target.id}/release`, { reason: reason.trim() });
      setOpen(false);
      toast.add({ severity: 'success', summary: 'Hold released' });
      await load(status, code);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Order Holds" subtitle={`${rows.length} holds`} />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="h-st">Status</label>
          <UiSelect
            inputId="h-st"
            options={STATUSES}
            value={status}
            onChange={v => {
              setStatus(v);
              load(v, code);
            }}
            ariaLabel="Status"
          />
        </div>
        <div className="field">
          <label htmlFor="h-code">Hold type</label>
          <UiSelect
            inputId="h-code"
            options={CODES}
            value={code}
            onChange={v => {
              setCode(v);
              load(status, v);
            }}
            showClear
            placeholder="All types"
            ariaLabel="Hold type"
          />
        </div>
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Order</th>
              <th>Customer</th>
              <th className="num">Total</th>
              <th>Hold</th>
              <th>Reason</th>
              <th>Placed</th>
              <th>Status</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="No holds" message="No holds match the filters." />
                </td>
              </tr>
            ) : (
              rows.map(h => (
                <tr key={h.id}>
                  <td>
                    <Link to={`/om/orders/${h.salesOrderId}`}>
                      <b className="whitespace-nowrap">{h.orderNumber}</b>
                    </Link>
                  </td>
                  <td>{h.customer}</td>
                  <td className="num">
                    {fmtNumber(h.total, '1.2-2')} {h.currency}
                  </td>
                  <td>
                    <UiTag value={h.holdCode} severity={h.holdCode === 'MANUAL' ? 'secondary' : 'warn'} />
                  </td>
                  <td>
                    {humanize(h.reason)}
                    {h.releaseReason && (
                      <>
                        <br />
                        <span className="text-muted">Released: {humanize(h.releaseReason)}</span>
                      </>
                    )}
                  </td>
                  <td>{h.createdAt.slice(0, 10)}</td>
                  <td>
                    <UiTag value={h.status} severity={h.status === 'Open' ? 'danger' : 'success'} />
                  </td>
                  <td className="actions">
                    {h.status === 'Open' && auth.can('OM.HOLD_RELEASE') && (
                      <UiButton label="Release" severity="secondary" outlined onClick={() => ask(h)} />
                    )}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header="Release hold"
        visible={open}
        onVisibleChange={setOpen}
        width="min(32rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setOpen(false)} />
            <UiButton label="Release" loading={busy} disabled={!reason.trim()} onClick={release} />
          </>
        }
      >
        <p>
          Release <b>{target?.holdCode}</b> on order <b>{target?.orderNumber}</b>? Your name and the reason are recorded.
        </p>
        <div className="field">
          <label htmlFor="h-reason">
            Reason<span className="req">*</span>
          </label>
          <input id="h-reason" className="ui-input" value={reason} onChange={e => setReason(e.target.value)} maxLength={500} />
        </div>
        {error && <UiMessage severity="error">{error}</UiMessage>}
      </UiDialog>
    </>
  );
}
