import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { useInvContext } from '@/features/inventory/transactions/inv-context';
import { OrgBar } from '@/features/inventory/transactions/parts';
import { EmptyState, PageHeader, UiButton, UiTableWrap, UiTag, useToast } from '@/components/ui';

/** History of min-max runs for the selected org. */
export function MinMaxRuns() {
  const navigate = useNavigate();
  const toast = useToast();
  const ctx = useInvContext();

  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
  }, [ctx, toast]);

  useEffect(() => {
    if (!ctx.orgId) return;
    let active = true;
    setLoading(true);
    http
      .get('/api/inv/min-max/runs', { params: { orgId: ctx.orgId } })
      .then(r => active && setRows(r))
      .catch(e => {
        if (!active) return;
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load runs', detail: errorText(e) });
      })
      .finally(() => active && setLoading(false));
    return () => {
      active = false;
    };
  }, [ctx.orgId, toast]);

  return (
    <>
      <style>{'tr.clickable { cursor: pointer }'}</style>
      <PageHeader title="Min-max runs" subtitle={`${rows.length} runs`}>
        <UiButton icon="play" label="New run" onClick={() => navigate('/inv/min-max/run')} />
      </PageHeader>
      <OrgBar />
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Date</th>
              <th>Level</th>
              <th>Net demand</th>
              <th>Supply</th>
              <th className="num">Items</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(r => (
              <tr key={r.id} className="clickable" tabIndex={0} onClick={() => navigate('/inv/min-max/runs/' + r.id)} onKeyDown={e => e.key === 'Enter' && navigate('/inv/min-max/runs/' + r.id)}>
                <td><b>{r.number}</b></td>
                <td>{r.runDate}</td>
                <td>{r.level}</td>
                <td>{r.netDemand ? 'Yes' : 'No'}</td>
                <td><UiTag value={r.createSupply ? 'Created' : 'Report only'} severity={r.createSupply ? 'success' : 'secondary'} /></td>
                <td className="num">{r.lineCount}</td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={6}>
                  <EmptyState title="No runs" message="No min-max run has been made for this organisation." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
    </>
  );
}
