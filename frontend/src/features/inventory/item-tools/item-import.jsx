import { useEffect, useRef, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { HttpError, http } from '@/lib/api-client';
import { PageHeader, UiButton, UiMessage, UiSelect, UiTableWrap, useToast } from '@/components/ui';
import { TOOL_STYLES, blobErrorText, saveBlob } from './shared';

/** Item master import: validate the whole workbook first, then import all rows or none. */
export function ItemImport() {
  const toast = useToast();
  const auth = useAuth();
  const fileRef = useRef(null);

  const [legalEntities, setLegalEntities] = useState([]);
  const [result, setResult] = useState(null);
  const [validated, setValidated] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [legalEntityId, setLegalEntityId] = useState(null);

  useEffect(() => {
    http.get('/api/org/legal-entities').then(setLegalEntities).catch(() => {});
  }, []);

  const reset = () => {
    setResult(null);
    setValidated(false);
    setError('');
  };

  const downloadTemplate = async () => {
    setBusy(true);
    try {
      saveBlob(await http.get('/api/inv/items/import-template', { responseType: 'blob' }), 'item-import-template.xlsx');
    } catch (e) {
      setError(await blobErrorText(e));
    } finally {
      setBusy(false);
    }
  };

  const run = async validateOnly => {
    const file = fileRef.current?.files?.[0];
    if (!file) {
      setError('Choose an .xlsx file.');
      return;
    }
    const body = new FormData();
    body.append('file', file);
    setBusy(true);
    setError('');
    try {
      const r = await http.post('/api/inv/items/import', body, {
        params: { legalEntityId: String(legalEntityId), validateOnly: String(validateOnly) },
      });
      setResult(r);
      setValidated(validateOnly && r.errors.length === 0);
      if (!validateOnly && r.errors.length === 0) {
        toast.add({ severity: 'success', summary: 'Imported', detail: `${r.imported} item(s) created` });
        setValidated(false);
      }
    } catch (e) {
      if (e instanceof HttpError && e.status === 400 && Array.isArray(e.body?.errors)) {
        setResult(e.body);
        setValidated(false);
      } else {
        setError(errorText(e));
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <style>{TOOL_STYLES}</style>
      <PageHeader title="Item Import" />
      <div className="surface-card">
        <div className="section-head">
          <p className="text-muted m-0">
            Items are created in the item master organisation of the selected legal entity, with their INV category and an organisation assignment. Row 1
            must hold the column names from the template.
          </p>
          <UiButton label="Download template" icon="download" severity="secondary" loading={busy} onClick={downloadTemplate} />
        </div>
      </div>

      <section className="surface-card">
        <h3 className="card-title">Upload and validate</h3>
        <div className="form-grid">
          <div className="field">
            <label htmlFor="ii-le">Legal entity</label>
            <UiSelect
              inputId="ii-le"
              options={legalEntities}
              optionLabel="name"
              optionValue="id"
              value={legalEntityId}
              onChange={v => {
                setLegalEntityId(v);
                reset();
              }}
              placeholder="Select legal entity"
              ariaLabel="Legal entity"
            />
          </div>
          <div className="field">
            <label htmlFor="ii-file">Workbook (.xlsx)</label>
            <input ref={fileRef} id="ii-file" type="file" accept=".xlsx" onChange={reset} />
          </div>
        </div>
        {error && <UiMessage severity="error" className="mt-3">{error}</UiMessage>}
        <div className="form-actions">
          <UiButton label="Validate" icon="check-circle" disabled={!legalEntityId || busy} loading={busy} onClick={() => run(true)} />
          {auth.can('INV.ITEM_MANAGE') && (
            <UiButton label="Import" icon="upload" disabled={!validated || busy} onClick={() => run(false)} />
          )}
        </div>
      </section>

      {result && (
        <section className="surface-card" aria-live="polite">
          {result.errors.length ? (
            <>
              <UiMessage severity="warn">
                {result.errors.length} problem(s) found in {result.rows} row(s). Nothing was imported.
              </UiMessage>
              <UiTableWrap className="mt-3">
                <table className="ui-table" style={{ minWidth: '32rem' }}>
                  <thead>
                    <tr>
                      <th scope="col">Row</th>
                      <th scope="col">Column</th>
                      <th scope="col">Message</th>
                    </tr>
                  </thead>
                  <tbody>
                    {result.errors.map((e, idx) => (
                      <tr key={idx}>
                        <td>{e.row}</td>
                        <td>{e.column}</td>
                        <td>{e.message}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </UiTableWrap>
            </>
          ) : result.imported ? (
            <UiMessage severity="success">Imported {result.imported} item(s).</UiMessage>
          ) : (
            <UiMessage severity="success">All {result.rows} row(s) are valid.</UiMessage>
          )}
        </section>
      )}
    </>
  );
}
