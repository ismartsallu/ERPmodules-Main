import { useCallback, useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiTableWrap, UiTag, fmtNumber, humanize, useToast } from '@/components/ui';
import { blobErrorText, letterSeverity, runSeverity, saveBlob } from './coll-util';

/** One dunning run: letters with status, PDF preview, send (after confirmation) and cancel for drafts. */
export function DunningRunDetail() {
  const toast = useToast();
  const auth = useAuth();
  const { id: idParam } = useParams();
  const id = Number(idParam);

  const [d, setD] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [confirm, setConfirm] = useState(false);

  const apply = useCallback(v => {
    setD(v);
    breadcrumbService.setDetail(v.run.number);
  }, []);

  const load = useCallback(async () => {
    try {
      apply(await http.get(`/api/ar/dunning-runs/${id}`));
    } catch (e) {
      setError(errorText(e));
    }
  }, [id, apply]);

  useEffect(() => {
    load();
  }, [load]);

  const pending = d?.letters.filter(l => l.status === 'Pending').length ?? 0;

  const pdf = async l => {
    try {
      saveBlob(
        await http.get(`/api/ar/dunning-runs/letters/${l.id}/pdf`, { responseType: 'blob' }),
        `Dunning-${l.customerNumber}.pdf`,
      );
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not create the PDF', detail: await blobErrorText(e) });
    }
  };

  const send = async () => {
    setBusy(true);
    try {
      const r = await http.post(`/api/ar/dunning-runs/${id}/send`, {});
      apply(r.detail);
      setConfirm(false);
      toast.add({
        severity: r.result.sent ? 'success' : 'warn',
        summary: `${r.result.sent} sent, ${r.result.skipped} skipped`,
      });
    } catch (e) {
      setConfirm(false);
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const cancel = async () => {
    try {
      apply(await http.post(`/api/ar/dunning-runs/${id}/cancel`, {}));
    } catch (e) {
      setError(errorText(e));
    }
  };

  if (!d) {
    return error ? <UiMessage severity="error">{error}</UiMessage> : null;
  }

  return (
    <>
      <PageHeader
        title={`Dunning run ${d.run.number}`}
        subtitle={`As of ${d.run.asOfDate} · minimum ${fmtNumber(d.run.minimumAmount, '1.2-2')}`}
      >
        <UiTag value={d.run.status} severity={runSeverity(d.run.status)} />
        {d.run.status === 'Draft' && auth.can('AR.COLLECTIONS') && (
          <>
            <UiButton label="Cancel run" severity="danger" outlined onClick={cancel} />
            <UiButton icon="send" label="Send letters" onClick={() => setConfirm(true)} />
          </>
        )}
      </PageHeader>
      {error && <UiMessage severity="error">{error}</UiMessage>}
      <UiTableWrap>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Customer</th>
              <th>Level</th>
              <th>Email</th>
              <th className="num">Overdue</th>
              <th>Items</th>
              <th>Status</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {d.letters.length === 0 ? (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No letters" message="No customer has overdue items for this run." />
                </td>
              </tr>
            ) : (
              d.letters.map(l => (
                <tr key={l.id}>
                  <td>
                    <b>{l.customerName}</b> <span className="text-muted">{l.customerNumber}</span>
                  </td>
                  <td>{l.levelName}</td>
                  <td>{l.email}</td>
                  <td className="num">{fmtNumber(l.overdueAmount, '1.2-2')}</td>
                  <td>
                    {l.items.map(i => (
                      <div key={i.transactionId}>
                        {i.number}{' '}
                        <span className="text-muted">
                          {i.daysOverdue} days · {i.currency} {fmtNumber(i.amountDue, '1.2-2')}
                        </span>
                      </div>
                    ))}
                  </td>
                  <td>
                    <UiTag value={l.status} severity={letterSeverity(l.status)} />
                    {l.skipReason && <div className="text-muted">{humanize(l.skipReason)}</div>}
                  </td>
                  <td className="num">
                    <UiButton icon="file-pdf" label="Preview PDF" size="small" text onClick={() => pdf(l)} />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiDialog
        header="Send dunning letters"
        visible={confirm}
        onVisibleChange={setConfirm}
        width="min(30rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setConfirm(false)} />
            <UiButton label="Send now" loading={busy} onClick={send} />
          </>
        }
      >
        <p>Email {pending} pending letter(s) with the PDF attached? Skipped letters are not sent. This cannot be undone.</p>
      </UiDialog>
    </>
  );
}
