import { useCallback, useEffect, useState } from 'react';
import { ledgerOptions } from '@/features/payables/inquiry/ap-shared';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { HttpError, http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiSelect, UiTableWrap, UiTag, label, useToast } from '@/components/ui';

const cap = a => a[0].toUpperCase() + a.slice(1);

/** AR periods of a ledger: open, close (blocked by draft transactions, listed) and reopen. */
export function ArPeriods() {
  const toast = useToast();
  const auth = useAuth();
  const canManage = auth.can('AR.PERIOD_CLOSE');

  const [ledgers, setLedgers] = useState([]);
  const [ledgerId, setLedgerId] = useState(null);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [act, setAct] = useState('open');
  const [target, setTarget] = useState(null);
  const [blockedOpen, setBlockedOpen] = useState(false);
  const [blockedTitle, setBlockedTitle] = useState('');
  const [blocking, setBlocking] = useState([]);
  const [message, setMessage] = useState('');

  const load = useCallback(
    async targetLedgerId => {
      const lid = targetLedgerId ?? ledgerId;
      if (!lid) return;
      setLoading(true);
      try {
        setRows(await http.get('/api/ar/periods', { params: { ledgerId: lid } }));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load periods', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [ledgerId, toast],
  );

  useEffect(() => {
    ledgerOptions()
      .then(l => {
        setLedgers(l);
        if (l.length) {
          setLedgerId(l[0].id);
          load(l[0].id);
        }
      })
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load ledgers', detail: errorText(e) }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const ask = (a, p) => {
    setAct(a);
    setTarget(p);
    setMessage(
      a === 'close'
        ? `Close ${p.name} for accounts receivable? Draft transactions dated in ${p.name} must be completed or cancelled; the server lists anything that blocks the close.`
        : `${p.arStatus === 'Closed' ? 'Reopen' : 'Open'} ${p.name} for accounts receivable?`,
    );
    setConfirmOpen(true);
  };

  const run = async () => {
    if (!target || !ledgerId) return;
    setBusy(true);
    try {
      await http.post(`/api/ar/periods/${ledgerId}/${target.periodId}/${act}`, {});
      toast.add({ severity: 'success', summary: act === 'open' ? 'AR period opened' : 'AR period closed', detail: target.name });
      setConfirmOpen(false);
      await load(ledgerId);
    } catch (e) {
      setConfirmOpen(false);
      const body = e instanceof HttpError ? e.error : null;
      if (act === 'close' && Array.isArray(body?.blocking)) {
        setBlockedTitle(body.title ?? '');
        setBlocking(body.blocking);
        setBlockedOpen(true);
      } else {
        toast.add({ severity: 'error', summary: `Could not ${act} ${target.name}`, detail: errorText(e), life: 8000 });
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="AR periods" subtitle={`${rows.length} periods`} />
      <section className="toolbar" aria-label="Ledger">
        <div className="field">
          <label htmlFor="ar-period-ledger">Ledger</label>
          <UiSelect
            inputId="ar-period-ledger"
            options={ledgers}
            optionLabel="name"
            optionValue="id"
            value={ledgerId}
            onChange={v => {
              setLedgerId(v);
              load(v);
            }}
            ariaLabel="Ledger"
          />
        </div>
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Period</th>
              <th>Year</th>
              <th className="num">No.</th>
              <th>From</th>
              <th>To</th>
              <th>GL status</th>
              <th>AR status</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="No periods" message="Choose a ledger whose calendar has regular periods." />
                </td>
              </tr>
            ) : (
              rows.map(p => (
                <tr key={p.periodId}>
                  <td>
                    <b>{p.name}</b>
                  </td>
                  <td>{p.fiscalYear}</td>
                  <td className="num">{p.periodNum}</td>
                  <td>{p.startDate}</td>
                  <td>{p.endDate}</td>
                  <td>
                    <UiTag
                      value={p.glStatus === 'NeverOpened' ? 'Not opened' : p.glStatus}
                      severity={p.glStatus === 'Open' ? 'success' : 'secondary'}
                    />
                  </td>
                  <td>
                    <UiTag
                      value={p.arStatus === 'NeverOpened' ? 'Not opened' : p.arStatus}
                      severity={p.arStatus === 'Open' ? 'success' : p.arStatus === 'Closed' ? 'secondary' : 'info'}
                    />
                  </td>
                  <td className="actions">
                    {canManage &&
                      (p.arStatus === 'Open' ? (
                        <UiButton
                          label="Close"
                          icon="check"
                          size="small"
                          severity="danger"
                          outlined
                          onClick={() => ask('close', p)}
                        />
                      ) : (
                        p.glStatus !== 'PermanentlyClosed' && (
                          <UiButton
                            label={p.arStatus === 'Closed' ? 'Reopen' : 'Open'}
                            icon="plus"
                            size="small"
                            outlined
                            onClick={() => ask('open', p)}
                          />
                        )
                      ))}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={`${cap(act)} AR period`}
        visible={confirmOpen}
        onVisibleChange={setConfirmOpen}
        width="min(480px, 95vw)"
      >
        <p>{message}</p>
        <div className="dialog-actions">
          <UiButton label="Cancel" outlined onClick={() => setConfirmOpen(false)} />
          <UiButton
            label={cap(act)}
            severity={act === 'close' ? 'danger' : 'primary'}
            loading={busy}
            onClick={run}
          />
        </div>
      </UiDialog>

      <UiDialog
        header="Period cannot be closed"
        visible={blockedOpen}
        onVisibleChange={setBlockedOpen}
        width="min(720px, 95vw)"
      >
        <p>{blockedTitle}</p>
        <UiTableWrap maxHeight="none">
          <table className="ui-table">
            <thead>
              <tr>
                <th>Type</th>
                <th>Number</th>
                <th>Status</th>
                <th>GL date</th>
                <th>Reason</th>
              </tr>
            </thead>
            <tbody>
              {blocking.map(d => (
                <tr key={d.type + d.id}>
                  <td>{label(d.type)}</td>
                  <td>{d.number}</td>
                  <td>{label(d.status)}</td>
                  <td>{d.glDate}</td>
                  <td>{label(d.reason)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </UiTableWrap>
        <div className="dialog-actions">
          <UiButton label="Close" outlined onClick={() => setBlockedOpen(false)} />
        </div>
      </UiDialog>
    </>
  );
}
