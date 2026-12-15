import { useCallback, useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { JournalRef } from '@/features/gl/journals/journal-ref';
import { useInvContext } from '@/features/inventory/transactions/inv-context';
import { today } from '@/features/inventory/transactions/txn-util';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { saveBlob } from './types';

const sev = type =>
  type === 'Reject' || type === 'ReturnToVendor' ? 'danger' : type === 'Correct' ? 'warn' : type === 'Deliver' ? 'success' : 'secondary';

/** One GRN: header, the transaction tree (Receive -> Accept / Reject / Deliver -> returns and corrections), print and return / correct dialogs. */
export function ReceiptDetail() {
  const { id: routeId } = useParams();
  const id = Number(routeId);
  const toast = useToast();
  const auth = useAuth();
  const ctx = useInvContext();

  const [d, setD] = useState(null);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [visible, setVisible] = useState(false);
  const [mode, setMode] = useState('return-to-vendor');
  const [cur, setCur] = useState(null);
  const [qty, setQty] = useState(null);
  const [reasonId, setReasonId] = useState(null);
  const [comments, setComments] = useState('');
  const [reasons, setReasons] = useState([]);

  const problem = (() => {
    if (!qty) return 'Enter a quantity.';
    if (mode === 'return-to-vendor' && qty < 0) return 'Return quantity must be positive.';
    if (mode === 'return-to-vendor' && !reasonId && !comments.trim()) return 'A reason or comment is required.';
    return null;
  })();

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const res = await http.get(`/api/po/receipts/${id}`);
      setD(res);
      breadcrumbService.setDetail(res.receipt.number);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load receipt', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [id, toast]);

  useEffect(() => {
    ctx.reasons().then(r => setReasons(r.filter(x => x.isActive))).catch(() => {});
    load();
  }, [ctx, load]);

  const print = async () => {
    try {
      saveBlob(await http.get(`/api/po/receipts/${id}/pdf`, { responseType: 'blob' }), `${d?.receipt.number ?? 'grn'}.pdf`);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not print', detail: errorText(e) });
    }
  };

  const open = (m, t) => {
    setMode(m);
    setCur(t);
    setQty(null);
    setReasonId(null);
    setComments('');
    setVisible(true);
  };

  const run = async () => {
    if (!cur || problem) return;
    setBusy(true);
    try {
      await http.post(`/api/po/receiving/${mode}`, {
        transactionId: cur.id,
        quantity: qty,
        reasonId,
        comments: comments.trim() || null,
        date: today(),
      });
      toast.add({ severity: 'success', summary: mode === 'correct' ? 'Correction posted' : 'Return posted' });
      setVisible(false);
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Action failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      {d && (
        <>
          <PageHeader
            title={`GRN ${d.receipt.number}`}
            subtitle={`${d.receipt.supplierName} - ${d.receipt.receiptDate}${d.receipt.packingSlip ? ` - packing slip ${d.receipt.packingSlip}` : ''}`}
          >
            <UiButton label="Print GRN" icon="print" severity="secondary" onClick={print} />
          </PageHeader>
          <UiTableWrap loading={loading}>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>#</th>
                  <th>Type</th>
                  <th>PO line</th>
                  <th>Description</th>
                  <th>Date</th>
                  <th className="num">Quantity</th>
                  <th>Comments</th>
                  <th>Links</th>
                  <th className="actions"></th>
                </tr>
              </thead>
              <tbody>
                {d.transactions.map(t => (
                  <tr key={t.id}>
                    <td style={{ paddingLeft: `${t.parentId ? 1.5 : 0.5}rem` }}>{t.id}</td>
                    <td><UiTag value={t.type} severity={sev(t.type)} /></td>
                    <td>
                      {t.poNumber}-{t.lineNumber}
                    </td>
                    <td>
                      {t.description} ({t.uom})
                    </td>
                    <td>{t.transactionDate}</td>
                    <td className="num">{fmtNumber(t.quantity, '1.0-4')}</td>
                    <td>{t.comments ?? ''}</td>
                    <td>
                      {t.materialTransactionId && `Material #${t.materialTransactionId} `}
                      {t.glJournalId && (
                        <>
                          Journal <JournalRef id={t.glJournalId} />
                        </>
                      )}
                    </td>
                    <td className="actions">
                      {auth.can('PO.RECEIVE') && (t.type === 'Receive' || t.type === 'Deliver') && (
                        <>
                          <UiButton label="Return" size="small" severity="secondary" onClick={() => open('return-to-vendor', t)} />
                          <UiButton label="Correct" size="small" severity="secondary" outlined onClick={() => open('correct', t)} />
                        </>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </UiTableWrap>
        </>
      )}

      <UiDialog
        header={`${mode === 'correct' ? 'Correct' : 'Return to vendor'} - transaction ${cur?.id ?? ''}`}
        visible={visible}
        onVisibleChange={setVisible}
        width="min(520px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setVisible(false)} />
            <UiButton label="Confirm" icon="check" loading={busy} disabled={!!problem} onClick={run} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="rd-qty">{mode === 'correct' ? 'Quantity (+ / -)' : 'Quantity'}</label>
            <UiNumber inputId="rd-qty" value={qty} onChange={setQty} maxFractionDigits={4} ariaLabel="Quantity" />
          </div>
          <div className="field">
            <label htmlFor="rd-reason">Reason</label>
            <UiSelect
              inputId="rd-reason"
              options={reasons}
              optionLabel="name"
              optionValue="id"
              showClear
              value={reasonId}
              onChange={setReasonId}
              placeholder="Reason code"
              ariaLabel="Reason"
            />
          </div>
          <div className="field">
            <label htmlFor="rd-note">Comments</label>
            <input id="rd-note" className="ui-input" value={comments} onChange={e => setComments(e.target.value)} maxLength={500} aria-label="Comments" />
          </div>
        </div>
        {problem && <UiMessage severity="warn">{problem}</UiMessage>}
      </UiDialog>
    </>
  );
}
