import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, StatCard, UiButton, UiSelect, fmtNumber, useToast } from '@/components/ui';

/** Supplier performance (PO-004): on-time delivery %, rejection %, average lead time. */
export function SupplierPerformance() {
  const toast = useToast();
  const [suppliers, setSuppliers] = useState([]);
  const [perf, setPerf] = useState(null);
  const [loading, setLoading] = useState(false);
  const [supplierId, setSupplierId] = useState(null);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');

  useEffect(() => {
    http.get('/api/po/suppliers', { params: { take: 200 } }).then(r => setSuppliers(r.rows ?? [])).catch(() => {});
  }, []);

  const load = async () => {
    if (!supplierId) return;
    const params = {};
    if (from) params.from = from;
    if (to) params.to = to;
    setLoading(true);
    try {
      setPerf(await http.get(`/api/po/suppliers/${supplierId}/performance`, { params }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load performance', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  };

  return (
    <>
      <PageHeader title="Supplier performance" subtitle="On-time delivery, rejection rate and lead time from receipts" />
      <div className="toolbar">
        <div className="field">
          <label htmlFor="sp-sup">Supplier</label>
          <UiSelect
            inputId="sp-sup"
            options={suppliers}
            optionLabel="name"
            optionValue="id"
            filter
            value={supplierId}
            onChange={setSupplierId}
            placeholder="Select supplier"
            ariaLabel="Supplier"
          />
        </div>
        <div className="field">
          <label htmlFor="sp-from">From</label>
          <input id="sp-from" className="ui-input" type="date" value={from} onChange={e => setFrom(e.target.value)} aria-label="From date" />
        </div>
        <div className="field">
          <label htmlFor="sp-to">To</label>
          <input id="sp-to" className="ui-input" type="date" value={to} onChange={e => setTo(e.target.value)} aria-label="To date" />
        </div>
        <UiButton label="Show" icon="search" disabled={!supplierId} loading={loading} onClick={load} />
      </div>
      {perf ? (
        <div className="kpis">
          <StatCard label="On-time delivery" value={perf.onTimePercent === null ? 'n/a' : `${fmtNumber(perf.onTimePercent, '1.0-1')} %`} />
          <StatCard label="Rejection rate" value={perf.rejectionPercent === null ? 'n/a' : `${fmtNumber(perf.rejectionPercent, '1.0-1')} %`} />
          <StatCard label="Average lead time" value={perf.avgLeadTimeDays === null ? 'n/a' : `${fmtNumber(perf.avgLeadTimeDays, '1.0-1')} days`} />
          <StatCard label="Received / rejected" value={`${fmtNumber(perf.receivedQuantity, '1.0-4')} / ${fmtNumber(perf.rejectedQuantity, '1.0-4')}`} />
        </div>
      ) : (
        <EmptyState title="No supplier selected" message="Pick a supplier to see its delivery performance." />
      )}
    </>
  );
}
