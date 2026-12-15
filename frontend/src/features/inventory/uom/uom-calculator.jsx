import { useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiNumber, UiSelect, fmtNumber, useToast } from '@/components/ui';

/** Converts a quantity between two units through the API (same class, stored conversion, or item-specific). */
export function UomCalculator() {
  const toast = useToast();
  const auth = useAuth();
  const canSetup = auth.can('INV.SETUP');

  const [uoms, setUoms] = useState([]);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [seeding, setSeeding] = useState(false);
  const [form, setForm] = useState({ qty: null, from: null, to: null, itemId: null });

  const loadUoms = async () => {
    try {
      setUoms(await http.get('/api/inv/uoms'));
    } catch (e) {
      setError(errorText(e));
    }
  };

  useEffect(() => {
    loadUoms();
  }, []);

  const codeOf = id => uoms.find(u => u.id === id)?.code ?? String(id);

  const convert = async () => {
    setError('');
    setResult(null);
    const { qty, from, to, itemId } = form;
    if (qty === null || from === null || to === null) {
      setError('Quantity, from and to are required.');
      return;
    }
    const params = { qty: String(qty), from: String(from), to: String(to) };
    if (itemId !== null) params.itemId = String(itemId);
    setBusy(true);
    try {
      setResult(await http.get('/api/inv/uoms/convert', { params }));
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const seed = async () => {
    setSeeding(true);
    try {
      const r = await http.post('/api/inv/uoms/seed', {});
      toast.add({
        severity: 'success',
        summary: 'Standard units seeded',
        detail: `${r.classesCreated} classes, ${r.uomsCreated} units created.`,
      });
      await loadUoms();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Seed failed', detail: errorText(e) });
    } finally {
      setSeeding(false);
    }
  };

  return (
    <>
      <style>{`
        .uc-result { margin-top: 16px; font-size: 18px; }
        .uc-result small { display: block; margin-top: 4px; color: var(--ui-text-muted); font-size: 13px; }
      `}</style>
      <PageHeader title="UOM Calculator">
        {canSetup && <UiButton icon="download" label="Seed standard units" severity="secondary" loading={seeding} onClick={seed} />}
      </PageHeader>

      <section className="surface-card max-w-2xl" aria-labelledby="calcTitle">
        <h3 id="calcTitle" className="card-title">Convert a quantity</h3>
        <div className="form-grid">
          <div className="field">
            <label htmlFor="calcQty">Quantity<span className="req">*</span></label>
            <UiNumber inputId="calcQty" value={form.qty} onChange={v => setForm(f => ({ ...f, qty: v }))} minFractionDigits={0} maxFractionDigits={10} useGrouping={false} />
          </div>

          <div className="field">
            <label htmlFor="calcItem">Item ID (optional)</label>
            <UiNumber inputId="calcItem" value={form.itemId} onChange={v => setForm(f => ({ ...f, itemId: v }))} useGrouping={false} placeholder="All items" />
          </div>

          <div className="field">
            <label htmlFor="calcFrom">From<span className="req">*</span></label>
            <UiSelect inputId="calcFrom" value={form.from} onChange={v => setForm(f => ({ ...f, from: v }))} options={uoms} optionLabel="code" optionValue="id" filter placeholder="Select" />
          </div>

          <div className="field">
            <label htmlFor="calcTo">To<span className="req">*</span></label>
            <UiSelect inputId="calcTo" value={form.to} onChange={v => setForm(f => ({ ...f, to: v }))} options={uoms} optionLabel="code" optionValue="id" filter placeholder="Select" />
          </div>
        </div>
        <div className="form-actions">
          <UiButton label="Convert" icon="calculator" loading={busy} onClick={convert} />
        </div>

        {error && <small className="err" role="alert">{error}</small>}
        {result && (
          <p className="uc-result" role="status">
            {result.qty} {codeOf(result.from)} = <strong>{fmtNumber(result.result, '1.0-10')}</strong> {codeOf(result.to)}
            <small>
              1 {codeOf(result.from)} = {fmtNumber(result.rate, '1.0-10')} {codeOf(result.to)}
              {result.itemId ? ` (item ${result.itemId})` : ''}
            </small>
          </p>
        )}
      </section>
    </>
  );
}
