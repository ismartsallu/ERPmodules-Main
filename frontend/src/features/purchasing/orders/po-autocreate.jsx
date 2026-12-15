import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiAutocomplete, UiButton, UiCheckbox, UiMessage, UiNumber, UiSelect, UiTableWrap, fmtNumber, useToast } from '@/components/ui';

/** Autocreate: pick approved requisition lines, choose supplier and site, and create one purchase order. */
export function PoAutocreate() {
  const navigate = useNavigate();
  const toast = useToast();

  const [ous, setOus] = useState([]);
  const [currencies, setCurrencies] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [picks, setPicks] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [supplier, setSupplier] = useState(null);
  const [found, setFound] = useState([]);
  const [sites, setSites] = useState([]);
  const [siteId, setSiteId] = useState(null);
  const [blankets, setBlankets] = useState([]);
  const [blanketId, setBlanketId] = useState(null);
  const [currency, setCurrency] = useState(null);
  const [consolidate, setConsolidate] = useState(true);

  const chosen = picks.filter(p => p.selected && p.qty && p.qty > 0);
  const ready = chosen.length > 0 && !!supplier;

  useEffect(() => {
    http.get('/api/org/operating-units').then(setOus).catch(() => {});
    http.get('/api/org/currencies').then(v => setCurrencies(v.map(c => c.code))).catch(() => {});
  }, []);

  const patch = (i, p) => setPicks(a => a.map((x, n) => (n === i ? { ...x, ...p } : x)));

  const handleOuChange = async id => {
    setOuId(id);
    setPicks([]);
    if (!id) return;
    setLoading(true);
    try {
      const r = await http.get('/api/po/requisition-lines/approved-open', { params: { ouId: String(id) } });
      const rows = Array.isArray(r) ? r : r.rows ?? [];
      setPicks(
        rows.map(row => {
          const remaining = row.remainingQuantity ?? row.remaining ?? 0;
          return {
            row,
            lineId: row.requisitionLineId ?? row.id,
            req: `${row.requisitionNumber ?? row.number ?? ''}${row.lineNumber ? '/' + row.lineNumber : ''}`,
            item: row.itemCode ?? row.item ?? '',
            remaining,
            selected: false,
            qty: remaining,
          };
        }),
      );
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load requisition lines', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  };

  const search = async q => {
    try {
      const r = await http.get('/api/po/suppliers', { params: { q, status: 'Active', take: '15' } });
      setFound((r.rows ?? []).map(s => ({ ...s, label: `${s.number} - ${s.name}` })));
    } catch {
      setFound([]);
    }
  };

  const handleSupplierChange = async v => {
    const s = v && typeof v === 'object' ? v : null;
    setSupplier(s);
    setSites([]);
    setSiteId(null);
    setBlankets([]);
    setBlanketId(null);
    if (!s) return;
    http
      .get('/api/po/purchase-orders', { params: { type: 'Blanket', status: 'Approved', supplierId: String(s.id), ouId: String(ouId ?? ''), pageSize: '50' } })
      .then(r => setBlankets(r.rows ?? []))
      .catch(() => {});
    const d = await http.get('/api/po/suppliers/' + s.id);
    const ok = (d.sites ?? []).filter(x => x.isActive && x.isPurchasing && x.operatingUnitId === ouId);
    setSites(ok);
    setSiteId(ok[0]?.id ?? null);
  };

  const create = async () => {
    setError('');
    if (!siteId) {
      setError('Choose a purchasing site of the supplier in this operating unit.');
      return;
    }
    setBusy(true);
    try {
      const body = {
        lines: chosen.map(p => ({ requisitionLineId: p.lineId, quantity: p.qty })),
        supplierId: supplier.id,
        siteId,
        currency,
        consolidate,
        blanketId,
      };
      const po = await http.post('/api/po/purchase-orders/autocreate', body);
      toast.add({ severity: 'success', summary: 'Purchase order ' + po.number + ' created' });
      navigate('/po/orders/' + po.id);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <style>{'.ac-bar { display: flex; gap: .5rem; align-items: center; margin-top: 1rem }'}</style>
      <PageHeader title="Autocreate purchase order" subtitle="Turn approved requisition lines into a purchase order" />
      <div className="surface-card">
        <div className="toolbar">
          <div className="field">
            <label htmlFor="ac-ou">Operating unit</label>
            <UiSelect
              inputId="ac-ou"
              options={ous}
              optionLabel="code"
              optionValue="id"
              value={ouId}
              onChange={handleOuChange}
              placeholder="Select operating unit"
              ariaLabel="Operating unit"
            />
          </div>
        </div>
        <UiTableWrap loading={loading}>
          <table className="ui-table">
            <thead>
              <tr>
                <th></th>
                <th>Requisition</th>
                <th>Item</th>
                <th>Description</th>
                <th className="num">Remaining</th>
                <th className="num">Order qty</th>
                <th>UOM</th>
                <th className="num">Price</th>
                <th>Need by</th>
                <th>Destination</th>
              </tr>
            </thead>
            <tbody>
              {picks.map((p, i) => (
                <tr key={p.lineId}>
                  <td>
                    <UiCheckbox
                      binary
                      checked={p.selected}
                      onChange={v => patch(i, { selected: v })}
                      ariaLabel={'Select requisition line ' + p.req}
                    />
                  </td>
                  <td><b>{p.req}</b></td>
                  <td>{p.item}</td>
                  <td>{p.row.description}</td>
                  <td className="num">{fmtNumber(p.remaining, '1.0-4')}</td>
                  <td className="num">
                    <UiNumber
                      value={p.qty}
                      onChange={v => patch(i, { qty: v })}
                      min={0}
                      max={p.remaining}
                      maxFractionDigits={4}
                      ariaLabel="Quantity to order"
                    />
                  </td>
                  <td>{p.row.uom ?? p.row.uomCode}</td>
                  <td className="num">{fmtNumber(p.row.unitPrice ?? p.row.price, '1.2-2')}</td>
                  <td>{p.row.needByDate}</td>
                  <td>{p.row.destination ?? p.row.destinationOrg}</td>
                </tr>
              ))}
              {!picks.length && !loading && (
                <tr>
                  <td colSpan={10}>
                    <EmptyState title="Nothing to order" message="Pick an operating unit with approved requisition lines." />
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </UiTableWrap>
      </div>
      <div className="surface-card">
        <h3 className="card-title">Supplier</h3>
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="ac-sup">Supplier</label>
            <UiAutocomplete
              inputId="ac-sup"
              value={supplier}
              onChange={handleSupplierChange}
              suggestions={found}
              optionLabel="label"
              forceSelection
              completeMethod={search}
              placeholder="Search supplier"
              ariaLabel="Supplier"
            />
          </div>
          <div className="field">
            <label htmlFor="ac-site">Site</label>
            <UiSelect
              inputId="ac-site"
              options={sites}
              optionLabel="code"
              optionValue="id"
              value={siteId}
              onChange={setSiteId}
              placeholder="Select site"
              ariaLabel="Supplier site"
            />
          </div>
          <div className="field">
            <label htmlFor="ac-cur">Currency (default: supplier currency)</label>
            <UiSelect
              inputId="ac-cur"
              options={currencies}
              value={currency}
              onChange={setCurrency}
              showClear
              placeholder="Supplier currency"
              ariaLabel="Currency"
            />
          </div>
        </div>
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="ac-bl">Blanket agreement (optional)</label>
            <UiSelect
              inputId="ac-bl"
              options={blankets}
              optionLabel="number"
              optionValue="id"
              value={blanketId}
              onChange={setBlanketId}
              showClear
              placeholder="None: standard order"
              ariaLabel="Blanket agreement"
            />
            <small className="hint">Creates a release priced from the agreement lines (matched by item).</small>
          </div>
        </div>
        <UiCheckbox inputId="ac-cons" binary checked={consolidate} onChange={setConsolidate} label="Consolidate lines with the same item and price" />
        {error && <UiMessage severity="error">{error}</UiMessage>}
        <div className="ac-bar">
          <UiButton label="Create purchase order" icon="check" loading={busy} disabled={!ready} onClick={create} />
          <span>{chosen.length} line(s) selected</span>
        </div>
      </div>
    </>
  );
}
