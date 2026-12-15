import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiSelect, UiTableWrap, UiTag, fmtNumber, label, useToast } from '@/components/ui';

const CODES = ['QTY_ORDERED', 'QTY_RECEIVED', 'PRICE', 'AMOUNT', 'SUPPLIER_HOLD', 'TAX', 'MANUAL'];

/** Holds workbench: every open hold on the invoices the user can see, with release (reason required, recorded with user and time). */
export function HoldsPage() {
  const toast = useToast();
  const auth = useAuth();

  const [ouId, setOuId] = useState(null);
  const [code, setCode] = useState(null);
  const [status, setStatus] = useState('Open');
  const [ous, setOus] = useState([]);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [askOpen, setAskOpen] = useState(false);
  const [target, setTarget] = useState(null);
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);

  const load = async (nextOuId = ouId, nextCode = code, nextStatus = status) => {
    const params = { status: nextStatus };
    if (nextOuId) params.ouId = String(nextOuId);
    if (nextCode) params.code = nextCode;
    setLoading(true);
    try {
      setRows(await http.get('/api/ap/holds', { params }));
      setError('');
    } catch (e) {
      setRows([]);
      setError(errorText(e));
    }
    setLoading(false);
  };

  useEffect(() => {
    http
      .get('/api/org/operating-units')
      .then(v => setOus(v))
      .catch(() => undefined);
  }, []);

  useEffect(() => {
    load(ouId, code, status);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ouId, code, status]);

  const ask = h => {
    setTarget(h);
    setReason('');
    setAskOpen(true);
  };

  const release = async () => {
    setBusy(true);
    try {
      await http.post(`/api/ap/holds/${target.id}/release`, { reason: reason.trim() });
      toast.add({ severity: 'success', summary: 'Hold released' });
      setAskOpen(false);
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not release the hold', detail: errorText(e) });
    }
    setBusy(false);
  };

  return (
    <div className="p-ap-invoices-holds">
      <style>{`.p-ap-invoices-holds .muted { font-size: .8rem; } .p-ap-invoices-holds a.link { cursor: pointer; font-weight: 600; }`}</style>
      <PageHeader title="Invoice holds" subtitle={`${rows.length} holds`} />
      <section className="toolbar" aria-label="Filters">
        <UiSelect
          options={ous}
          optionLabel="code"
          optionValue="id"
          value={ouId}
          onChange={setOuId}
          showClear
          placeholder="All operating units"
          ariaLabel="Operating unit"
        />
        <UiSelect
          options={CODES}
          value={code}
          onChange={setCode}
          showClear
          placeholder="All hold types"
          ariaLabel="Hold type"
        />
        <UiSelect options={['Open', 'all']} value={status} onChange={setStatus} ariaLabel="Hold status" />
      </section>
      {error && <UiMessage severity="error">{error}</UiMessage>}
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Hold</th>
              <th>Reason</th>
              <th>Invoice</th>
              <th>Supplier</th>
              <th className="num">Amount</th>
              <th>Since</th>
              <th>Status</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="No holds" message="No invoice is on hold." />
                </td>
              </tr>
            ) : (
              rows.map(h => (
                <tr key={h.id}>
                  <td>
                    <UiTag value={h.holdCode} severity={h.status === 'Open' ? 'danger' : 'success'} />
                  </td>
                  <td>
                    {label(h.reason)}
                    {h.releaseReason && <div className="muted">Released: {label(h.releaseReason)}</div>}
                  </td>
                  <td>
                    <Link className="link" to={`/ap/invoices/${h.invoiceId}`}>
                      {h.invoiceNumber}
                    </Link>{' '}
                    <span className="muted">{h.supplierInvoiceNumber}</span>
                  </td>
                  <td>{h.supplierName}</td>
                  <td className="num">
                    {h.currency} {fmtNumber(h.amount, '1.2-2')}
                  </td>
                  <td>{h.createdAt.slice(0, 10)}</td>
                  <td>{label(h.status)}</td>
                  <td className="actions">
                    {h.status === 'Open' && auth.can('AP.HOLD_RELEASE') && (
                      <UiButton label="Release" size="small" outlined onClick={() => ask(h)} />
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
        visible={askOpen}
        onVisibleChange={setAskOpen}
        width="min(32rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setAskOpen(false)} />
            <UiButton label="Release" loading={busy} disabled={!reason.trim()} onClick={release} />
          </>
        }
      >
        {target && (
          <p>
            {target.holdCode} on {target.invoiceNumber}: {label(target.reason)}
          </p>
        )}
        <div className="field">
          <label htmlFor="hold-reason">Reason</label>
          <input id="hold-reason" className="ui-input" value={reason} onChange={e => setReason(e.target.value)} maxLength={500} />
        </div>
      </UiDialog>
    </div>
  );
}
