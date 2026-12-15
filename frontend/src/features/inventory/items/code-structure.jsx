import { useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiNumber, UiSelect, useToast } from '@/components/ui';

const COUNTS = [1, 2, 3, 4, 5, 6].map(v => ({ label: String(v), value: v }));

/** Item code structure: number of segments, their names and lengths. Item codes are the segments joined by the delimiter (max 40). */
export function CodeStructure() {
  const toast = useToast();
  const canManage = useAuth().can('INV.ITEM_MANAGE');

  const [s, setS] = useState({ delimiter: '-', segmentCount: 1, segmentNames: ['Item'], segmentLengths: [40] });
  const [busy, setBusy] = useState(false);

  const total = s.segmentLengths.reduce((a, b) => a + (b ?? 0), 0) + s.segmentCount - 1;
  const example = s.segmentLengths.map(l => 'X'.repeat(Math.min(l ?? 1, 6))).join(s.delimiter);

  useEffect(() => {
    http.get('/api/inv/item-code-structure').then(setS).catch(() => {});
  }, []);

  const setCount = n => {
    const names = Array.from({ length: n }, (_, i) => s.segmentNames[i] ?? `Segment ${i + 1}`);
    const lens = Array.from({ length: n }, (_, i) => s.segmentLengths[i] ?? 10);
    setS(prev => ({ ...prev, segmentCount: n, segmentNames: names, segmentLengths: lens }));
  };

  const setName = (i, val) =>
    setS(prev => ({ ...prev, segmentNames: prev.segmentNames.map((x, idx) => (idx === i ? val : x)) }));
  const setLen = (i, val) =>
    setS(prev => ({ ...prev, segmentLengths: prev.segmentLengths.map((x, idx) => (idx === i ? val : x)) }));

  const save = async () => {
    setBusy(true);
    try {
      setS(await http.put('/api/inv/item-code-structure', s));
      toast.add({ severity: 'success', summary: 'Saved', detail: 'Item code structure updated.' });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Save failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <style>{`
        .cs-card { max-width: 52rem; }
        .cs-row { display: grid; grid-template-columns: 3rem 1fr 10rem; gap: .75rem; align-items: center; margin-bottom: .5rem; }
        .cs-head { color: var(--ui-text-muted); font-size: .75rem; font-weight: 600; text-transform: uppercase; letter-spacing: .05em; }
        .cs-top { display: flex; gap: 1.5rem; align-items: end; flex-wrap: wrap; margin-bottom: 1.25rem; padding-bottom: 1.25rem; border-bottom: 1px solid var(--ui-border); }
        .cs-idx { color: var(--ui-text-muted); font-variant-numeric: tabular-nums; }
        .cs-preview { margin-top: 1rem; padding: .75rem 1rem; border-radius: var(--ui-radius-md); background: var(--ui-hover); border: 1px dashed var(--ui-border); font-family: monospace; }
        .cs-muted { color: var(--ui-text-muted); }
        .cs-save-bar { margin-top: 1rem; }
      `}</style>
      <PageHeader title="Item Code Structure" subtitle="Segments, names and lengths that make up an item code" />
      <div className="surface-card cs-card">
        <h3 className="card-title">Structure</h3>
        <div className="cs-top">
          <div className="field">
            <label htmlFor="segCount">Number of segments</label>
            <UiSelect
              optionLabel="label"
              optionValue="value"
              inputId="segCount"
              options={COUNTS}
              value={s.segmentCount}
              onChange={setCount}
              disabled={!canManage}
              ariaLabel="Number of segments"
              style={{ width: '10rem' }}
            />
          </div>
          <div className="field">
            <label htmlFor="delim">Delimiter</label>
            <input
              className="ui-input"
              id="delim"
              maxLength={1}
              size={2}
              style={{ width: '5rem' }}
              value={s.delimiter}
              onChange={e => setS(prev => ({ ...prev, delimiter: e.target.value }))}
              disabled={!canManage || s.segmentCount === 1}
            />
          </div>
        </div>
        <div className="cs-row cs-head">
          <span>#</span>
          <span>Segment name</span>
          <span>Max length</span>
        </div>
        {s.segmentNames.map((n, i) => (
          <div key={i} className="cs-row">
            <span className="cs-idx">{i + 1}</span>
            <input
              className="ui-input"
              value={n}
              onChange={e => setName(i, e.target.value)}
              aria-label={`Segment ${i + 1} name`}
              disabled={!canManage}
            />
            <UiNumber
              value={s.segmentLengths[i]}
              onChange={v => setLen(i, v)}
              min={1}
              max={40}
              ariaLabel={`Segment ${i + 1} length`}
              disabled={!canManage}
            />
          </div>
        ))}
        <div className="cs-preview">
          {example} <span className="cs-muted"> (max {total} of 40 characters)</span>
        </div>
        <p className="cs-muted">Codes are uppercase letters, digits and &apos;-&apos; in each segment. Existing items keep their codes.</p>
        {canManage && (
          <div className="cs-save-bar">
            <UiButton label="Save structure" icon="check" loading={busy} onClick={save} />
          </div>
        )}
      </div>
    </>
  );
}
