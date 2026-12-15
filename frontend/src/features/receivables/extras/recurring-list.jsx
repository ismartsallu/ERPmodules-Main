import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiSelect, UiTableWrap, UiTag, fmtNumber, label, useToast } from '@/components/ui';

export const recurringSeverity = s => (s === 'Active' ? 'success' : s === 'Paused' ? 'warn' : 'secondary');
const today = () => new Date().toISOString().slice(0, 10);

const STATUSES = ['Active', 'Paused', 'Ended'];

/** Recurring / contract billing templates: list, preview what is due and generate invoices. */
export function RecurringList() {
  const toast = useToast();
  const auth = useAuth();
  const navigate = useNavigate();

  const [status, setStatus] = useState(null);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [previewOpen, setPreviewOpen] = useState(false);
  const [preview, setPreview] = useState([]);
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState(false);
  const [asOf, setAsOf] = useState(today);

  const load = useCallback(
    async nextStatus => {
      setLoading(true);
      try {
        setRows(await http.get('/api/ar/recurring', { params: nextStatus ? { status: nextStatus } : {} }));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load templates', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [toast],
  );

  useEffect(() => {
    load(status);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const loadPreview = async nextAsOf => {
    try {
      setPreview(await http.get('/api/ar/recurring/preview', { params: { asOf: nextAsOf } }));
    } catch (e) {
      setPreview([]);
      toast.add({ severity: 'error', summary: 'Could not load the preview', detail: errorText(e) });
    }
  };

  const openPreview = () => {
    setResult(null);
    setPreviewOpen(true);
    loadPreview(asOf);
  };

  const generate = async () => {
    setBusy(true);
    try {
      const g = await http.post('/api/ar/recurring/generate', { asOf });
      setResult(g);
      toast.add({
        severity: g.failed ? 'warn' : 'success',
        summary: `${g.created} invoice(s) generated`,
        detail: g.failed ? `${g.failed} template(s) failed` : undefined,
      });
      await Promise.all([load(status), loadPreview(asOf)]);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Generation failed', detail: errorText(e), life: 8000 });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="p-ar-extras-recurring-list">
      <style>{`.p-ar-extras-recurring-list tr.clickable { cursor: pointer; }`}</style>
      <PageHeader title="Recurring invoices" subtitle={`${rows.length} templates`}>
        {auth.can('AR.TXN_ENTER') && (
          <>
            <UiButton label="Preview and generate" icon="play" outlined onClick={openPreview} />
            <UiButton icon="plus" label="New template" onClick={() => navigate('/ar/recurring/new')} />
          </>
        )}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="rc-status">Status</label>
          <UiSelect
            inputId="rc-status"
            options={STATUSES}
            value={status}
            onChange={v => {
              setStatus(v);
              load(v);
            }}
            showClear
            placeholder="All"
            ariaLabel="Status"
          />
        </div>
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Template</th>
              <th>Customer</th>
              <th>Contract</th>
              <th>Frequency</th>
              <th>Next run</th>
              <th className="num">Generated</th>
              <th className="num">Net per run</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <EmptyState
                    title="No recurring templates"
                    message="Create a template to bill a contract automatically every period."
                  />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr
                  key={r.id}
                  className="clickable"
                  tabIndex={0}
                  onClick={() => navigate('/ar/recurring/' + r.id)}
                  onKeyDown={e => {
                    if (e.key === 'Enter') navigate('/ar/recurring/' + r.id);
                  }}
                >
                  <td>
                    <b>{r.name}</b>
                  </td>
                  <td>{r.customerName}</td>
                  <td>{r.contractReference ?? ''}</td>
                  <td>{label(r.frequency)}</td>
                  <td>{r.status === 'Ended' ? '' : r.nextRunDate}</td>
                  <td className="num">
                    {r.generatedCount}
                    {r.maxOccurrences ? ' / ' + r.maxOccurrences : ''}
                  </td>
                  <td className="num">
                    {r.currency} {fmtNumber(r.net, '1.2-2')}
                  </td>
                  <td>
                    <UiTag value={r.status} severity={recurringSeverity(r.status)} />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header="Invoices due for generation"
        visible={previewOpen}
        onVisibleChange={setPreviewOpen}
        width="min(760px, 95vw)"
      >
        <div className="toolbar">
          <div className="field">
            <label htmlFor="rc-asof">As of</label>
            <input
              id="rc-asof"
              className="ui-input"
              type="date"
              value={asOf}
              onChange={e => {
                const v = e.target.value;
                setAsOf(v);
                loadPreview(v);
              }}
            />
          </div>
        </div>
        <UiTableWrap maxHeight="none">
          <table className="ui-table">
            <thead>
              <tr>
                <th>Template</th>
                <th>Customer</th>
                <th>Run date</th>
                <th>Period</th>
                <th className="num">Net</th>
              </tr>
            </thead>
            <tbody>
              {preview.length === 0 ? (
                <tr>
                  <td colSpan={5} className="text-muted">
                    Nothing is due on this date.
                  </td>
                </tr>
              ) : (
                preview.map(p => (
                  <tr key={p.templateId + p.runDate}>
                    <td>{p.name}</td>
                    <td>{p.customerName}</td>
                    <td>{p.runDate}</td>
                    <td>{p.period}</td>
                    <td className="num">
                      {p.currency} {fmtNumber(p.net, '1.2-2')}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </UiTableWrap>
        {result && (
          <>
            <p>
              {result.created} invoice(s) created, {result.failed} template(s) failed.
            </p>
            {result.results.map(r =>
              r.error ? (
                <p key={r.templateId} className="text-muted">
                  {r.name}: {r.error}
                </p>
              ) : null,
            )}
          </>
        )}
        <div className="dialog-actions">
          <UiButton label="Close" outlined onClick={() => setPreviewOpen(false)} />
          <UiButton label="Generate invoices" loading={busy} disabled={!preview.length} onClick={generate} />
        </div>
      </UiDialog>
    </div>
  );
}
