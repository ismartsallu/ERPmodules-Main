import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { useInvContext } from '@/features/inventory/transactions/inv-context';
import { OrgBar } from '@/features/inventory/transactions/parts';
import { PageHeader, UiButton, UiCheckbox, UiSelect, useToast } from '@/components/ui';
import { MinMaxResults } from './min-max-results';

const LEVELS = [
  { label: 'Organization', value: 'Organization' },
  { label: 'Sub-inventory', value: 'SubInventory' },
];

/** Run min-max planning for an org or one sub-inventory, optionally creating the supply documents. */
export function MinMaxRun() {
  const toast = useToast();
  const ctx = useInvContext();

  const [level, setLevel] = useState('Organization');
  const [sub, setSub] = useState(null);
  const [net, setNet] = useState(true);
  const [supply, setSupply] = useState(false);
  const [subs, setSubs] = useState([]);
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState(null);

  useEffect(() => {
    ctx.ensure().catch(e => toast.add({ severity: 'error', summary: 'Could not load organisations', detail: errorText(e) }));
  }, [ctx, toast]);

  useEffect(() => {
    setSub(null);
    setResult(null);
    setSubs([]);
    if (!ctx.orgId) return;
    ctx
      .subInventories(ctx.orgId)
      .then(s => setSubs(s.filter(x => x.isActive)))
      .catch(() => {});
  }, [ctx.orgId, ctx]);

  const run = async () => {
    setBusy(true);
    try {
      const r = await http.post('/api/inv/min-max/runs', {
        orgId: ctx.orgId,
        level,
        subInventoryId: level === 'SubInventory' ? sub : null,
        netDemand: net,
        createSupply: supply,
      });
      setResult(r);
      toast.add({ severity: 'success', summary: 'Min-max run complete', detail: r.number });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Run failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Run min-max planning" subtitle="Suggest replenishment for items below their minimum" />
      <OrgBar />
      <section className="toolbar" aria-label="Run options">
        <div className="field">
          <label htmlFor="mm-level">Level</label>
          <UiSelect inputId="mm-level" options={LEVELS} optionLabel="label" optionValue="value" value={level} onChange={setLevel} ariaLabel="Planning level" />
        </div>
        {level === 'SubInventory' && (
          <div className="field">
            <label htmlFor="mm-sub">Sub-inventory</label>
            <UiSelect inputId="mm-sub" options={subs} optionLabel="code" optionValue="id" value={sub} onChange={setSub} placeholder="Select" ariaLabel="Sub-inventory" />
          </div>
        )}
        <div className="field check">
          <UiCheckbox inputId="mm-net" binary checked={net} onChange={setNet} label="Net open demand" />
        </div>
        <div className="field check">
          <UiCheckbox inputId="mm-supply" binary checked={supply} onChange={setSupply} label="Create supply (draft requisition / move order)" />
        </div>
        <UiButton
          icon="play"
          label={supply ? 'Run and create supply' : 'Run report only'}
          loading={busy}
          disabled={!ctx.orgId || (level === 'SubInventory' && !sub)}
          onClick={run}
        />
      </section>
      {result && (
        <>
          <h3 className="card-title">
            Run {result.number}: {result.lines.length} item(s) below minimum
          </h3>
          <MinMaxResults lines={result.lines} />
        </>
      )}
    </>
  );
}
