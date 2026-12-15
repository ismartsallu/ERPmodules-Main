import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiTableWrap, UiTag, useToast } from '@/components/ui';
import { useInvContext } from './inv-context';
import { ConfirmDialog, OrgBar } from './parts';

const cap = a => a[0].toUpperCase() + a.slice(1);

/** Inventory periods of the selected org: open in sequence, close, reopen the latest closed one. */
export function InvPeriods() {
  const toast = useToast();
  const canManage = useAuth().can('INV.PERIOD_CLOSE');
  const ctx = useInvContext();

  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [act, setAct] = useState('open');
  const [target, setTarget] = useState(null);

  const nextToOpen = rows.find(p => p.status === 'NeverOpened') ?? null;
  const latestClosed = [...rows].reverse().find(p => p.status === 'Closed') ?? null;
  const message = (() => {
    const p = target?.name ?? '';
    return {
      open: `Open ${p} for inventory transactions?`,
      close: `Close ${p}? No transactions can be dated in it afterwards, and the server checks open shipments and move orders.`,
      reopen: `Reopen ${p}? Only the latest closed period can be reopened.`,
    }[act];
  })();

  const load = useCallback(
    async (orgId = ctx.orgId) => {
      if (!orgId) return;
      setLoading(true);
      try {
        setRows(await http.get(`/api/inv/orgs/${orgId}/periods`));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load periods', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [ctx.orgId, toast],
  );

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
  }, [ctx, toast]);

  useEffect(() => {
    if (ctx.orgId) load(ctx.orgId);
  }, [ctx.orgId, load]);

  const ask = (a, p) => {
    setAct(a);
    setTarget(p);
    setConfirmOpen(true);
  };

  const run = async () => {
    if (!target) return;
    setBusy(true);
    try {
      await http.post(`/api/inv/orgs/${ctx.orgId}/periods/${target.periodId}/${act}`, {});
      toast.add({
        severity: 'success',
        summary: `Period ${act === 'open' ? 'opened' : act === 'close' ? 'closed' : 'reopened'}`,
        detail: target.name,
      });
      setConfirmOpen(false);
      await load(ctx.orgId);
    } catch (e) {
      toast.add({ severity: 'error', summary: `Could not ${act} ${target.name}`, detail: errorText(e), life: 8000 });
      setConfirmOpen(false);
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Inventory periods" subtitle={`${rows.length} periods`}>
        {canManage && nextToOpen && <UiButton icon="plus" label={`Open ${nextToOpen.name}`} loading={busy} onClick={() => ask('open', nextToOpen)} />}
      </PageHeader>
      <OrgBar />
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Period</th>
              <th>Year</th>
              <th className="num">No.</th>
              <th>From</th>
              <th>To</th>
              <th>Status</th>
              <th>Closed at</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.map(p => (
              <tr key={p.periodId}>
                <td><b>{p.name}</b></td>
                <td>{p.fiscalYear}</td>
                <td className="num">{p.periodNum}</td>
                <td>{p.startDate}</td>
                <td>{p.endDate}</td>
                <td>
                  <UiTag
                    value={p.status === 'NeverOpened' ? 'Not opened' : p.status}
                    severity={p.status === 'Open' ? 'success' : p.status === 'Closed' ? 'secondary' : 'info'}
                  />
                </td>
                <td>{p.closedAt ? p.closedAt.slice(0, 16).replace('T', ' ') : ''}</td>
                <td className="actions">
                  {canManage && (
                    <>
                      {p.status === 'Open' && <UiButton label="Close" icon="check" size="small" severity="danger" outlined onClick={() => ask('close', p)} />}
                      {p.status === 'Closed' && p.periodId === latestClosed?.periodId && (
                        <UiButton label="Reopen" icon="replay" size="small" outlined onClick={() => ask('reopen', p)} />
                      )}
                      {p.periodId === nextToOpen?.periodId && <UiButton label="Open" icon="plus" size="small" outlined onClick={() => ask('open', p)} />}
                    </>
                  )}
                </td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="No periods" message="The ledger calendar of this organisation has no regular periods." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <ConfirmDialog
        header={`${cap(act)} period`}
        message={message}
        confirmLabel={cap(act)}
        severity={act === 'close' ? 'danger' : 'primary'}
        visible={confirmOpen}
        onVisibleChange={setConfirmOpen}
        busy={busy}
        onConfirmed={run}
      />
    </>
  );
}
