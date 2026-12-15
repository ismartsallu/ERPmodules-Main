import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiMessage, UiMultiSelect, UiSelect, UiTableWrap, fmtNumber, useToast } from '@/components/ui';

/** New RFQ: pick approved requisition lines (merge several requisitions) and the suppliers to invite. */
export function RfqNew() {
  const navigate = useNavigate();
  const toast = useToast();

  const [ous, setOus] = useState([]);
  const [suppliers, setSuppliers] = useState([]);
  const [pool, setPool] = useState([]);
  const [picked, setPicked] = useState(() => new Set());
  const [ouId, setOuId] = useState(null);
  const [title, setTitle] = useState('');
  const [dueDate, setDueDate] = useState('');
  const [notes, setNotes] = useState('');
  const [supplierIds, setSupplierIds] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    http.get('/api/org/operating-units').then(setOus).catch(() => {});
    http
      .get('/api/po/suppliers', { params: { status: 'Active', take: '200' } })
      .then(r => setSuppliers((r.rows ?? []).map(s => ({ ...s, label: `${s.number} ${s.name}` }))))
      .catch(() => {});
  }, []);

  const canSave = !!ouId && !!title.trim() && !!dueDate && supplierIds.length > 0 && picked.size > 0;

  const toggle = (id, on) => {
    setPicked(prev => {
      const s = new Set(prev);
      if (on) s.add(id);
      else s.delete(id);
      return s;
    });
  };

  const handleOuChange = async id => {
    setOuId(id);
    setPicked(new Set());
    setPool([]);
    if (!id) return;
    setLoading(true);
    try {
      setPool(await http.get('/api/po/requisition-lines/approved-open', { params: { ouId: String(id) } }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load requisition lines', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  };

  const save = async () => {
    setBusy(true);
    setError('');
    try {
      const r = await http.post('/api/po/rfqs', {
        operatingUnitId: ouId,
        title: title.trim(),
        dueDate,
        notes: notes.trim() || null,
        requisitionLineIds: [...picked],
        supplierIds,
      });
      navigate('/po/rfqs/' + r.id);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="New RFQ" subtitle="Request quotations for approved requisition lines" />
      {error && <UiMessage severity="error">{error}</UiMessage>}
      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="rn-ou">
              Operating unit<span className="req">*</span>
            </label>
            <UiSelect
              inputId="rn-ou"
              options={ous}
              optionLabel="code"
              optionValue="id"
              value={ouId}
              onChange={handleOuChange}
              placeholder="Select operating unit"
              ariaLabel="Operating unit"
            />
          </div>
          <div className="field">
            <label htmlFor="rn-title">
              Title<span className="req">*</span>
            </label>
            <input id="rn-title" className="ui-input" value={title} onChange={e => setTitle(e.target.value)} maxLength={200} />
          </div>
          <div className="field">
            <label htmlFor="rn-due">
              Quotes due by<span className="req">*</span>
            </label>
            <input id="rn-due" className="ui-input" type="date" value={dueDate} onChange={e => setDueDate(e.target.value)} />
          </div>
          <div className="field span-all">
            <label htmlFor="rn-sup">
              Invited suppliers<span className="req">*</span>
            </label>
            <UiMultiSelect
              inputId="rn-sup"
              options={suppliers}
              optionLabel="label"
              optionValue="id"
              filter
              value={supplierIds}
              onChange={setSupplierIds}
              display="chip"
              placeholder="Select suppliers"
              ariaLabel="Invited suppliers"
            />
            <small className="hint">Active suppliers not on hold; the first purchasing site of the operating unit is used.</small>
          </div>
          <div className="field span-all">
            <label htmlFor="rn-notes">Notes</label>
            <textarea id="rn-notes" className="ui-textarea" rows={2} value={notes} onChange={e => setNotes(e.target.value)} maxLength={1000} />
          </div>
        </div>
      </div>
      <div className="surface-card mt-4">
        <h3 className="card-title">Requisition lines</h3>
        <UiTableWrap loading={loading}>
          <table className="ui-table">
            <thead>
              <tr>
                <th></th>
                <th>Requisition</th>
                <th>Item</th>
                <th>Description</th>
                <th className="num">Quantity</th>
                <th>UOM</th>
                <th>Need by</th>
              </tr>
            </thead>
            <tbody>
              {pool.map(p => (
                <tr key={p.requisitionLineId}>
                  <td>
                    <UiCheckbox
                      binary
                      checked={picked.has(p.requisitionLineId)}
                      onChange={on => toggle(p.requisitionLineId, on)}
                      ariaLabel={`Select line ${p.requisitionNumber}/${p.lineNumber}`}
                    />
                  </td>
                  <td>
                    <b>{p.requisitionNumber}</b> / {p.lineNumber}
                  </td>
                  <td>{p.itemCode}</td>
                  <td>{p.description}</td>
                  <td className="num">{fmtNumber(p.remaining, '1.0-4')}</td>
                  <td>{p.uom}</td>
                  <td>{p.needByDate}</td>
                </tr>
              ))}
              {!pool.length && !loading && (
                <tr>
                  <td colSpan={7}>
                    <EmptyState title="No approved lines" message="Choose an operating unit with approved, open requisition lines." />
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </UiTableWrap>
      </div>
      <div className="form-actions">
        <UiButton label="Cancel" severity="secondary" text onClick={() => navigate('/po/rfqs')} />
        <UiButton label="Create RFQ" loading={busy} disabled={!canSave} onClick={save} />
      </div>
    </>
  );
}
