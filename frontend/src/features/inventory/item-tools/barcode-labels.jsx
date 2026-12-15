import { useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiAutocomplete, UiButton, UiMessage, UiNumber, UiSelect } from '@/components/ui';
import { TOOL_STYLES, blobErrorText, saveBlob, searchItems } from './shared';

const FORMATS = [
  { label: 'ZPL text file (Zebra printers)', value: 'zpl' },
  { label: 'PDF (any printer)', value: 'pdf' },
];

/** Barcode labels for selected items: ZPL for Zebra-type printers, or a PDF sheet for any printer. */
export function BarcodeLabels() {
  const [suggestions, setSuggestions] = useState([]);
  const [selected, setSelected] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [copies, setCopies] = useState(1);
  const [format, setFormat] = useState('zpl');

  const search = async q => {
    try {
      setSuggestions(await searchItems(q));
    } catch (e) {
      setError(errorText(e));
    }
  };

  const download = async () => {
    setBusy(true);
    setError('');
    try {
      const blob = await http.post(
        '/api/inv/items/labels',
        { itemIds: selected.map(i => i.id), copies: copies ?? 1, format },
        { responseType: 'blob' },
      );
      saveBlob(blob, format === 'zpl' ? 'item-labels.zpl' : 'item-labels.pdf');
    } catch (e) {
      setError(await blobErrorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <style>{TOOL_STYLES}</style>
      <PageHeader title="Barcode Labels" />
      <div className="surface-card">
        <p className="text-muted mt-0">
          Each label shows the item barcode (the item code when there is none), the description and the code. Size 50 x 25 mm.
        </p>
        <div className="form-grid">
          <div className="field span-all">
            <label htmlFor="bl-items">Items</label>
            <UiAutocomplete
              inputId="bl-items"
              value={selected}
              onChange={v => setSelected(v ?? [])}
              multiple
              suggestions={suggestions}
              completeMethod={search}
              optionLabel="code"
              forceSelection
              placeholder="Code or description"
              ariaLabel="Items to label"
            />
          </div>
          <div className="field">
            <label htmlFor="bl-copies">Copies per item (1 to 100)</label>
            <UiNumber inputId="bl-copies" value={copies} onChange={setCopies} min={1} max={100} useGrouping={false} ariaLabel="Copies per item" />
          </div>
          <div className="field">
            <label htmlFor="bl-format">Format</label>
            <UiSelect inputId="bl-format" options={FORMATS} optionLabel="label" optionValue="value" value={format} onChange={setFormat} ariaLabel="Label format" />
          </div>
        </div>
        <div className="form-actions">
          <span className="text-muted me-auto" aria-live="polite">
            {selected.length} item(s) selected
          </span>
          <UiButton label="Download labels" icon="download" disabled={!selected.length || busy} loading={busy} onClick={download} />
        </div>
      </div>

      {error && <UiMessage severity="error">{error}</UiMessage>}
    </>
  );
}
