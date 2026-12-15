import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { UiButton, UiCheckbox, UiNumber, UiSelect, useToast } from '@/components/ui';

/** Admin-defined extra fields for an existing screen: <CustomFields entityType="ITEM" entityId={id} /> */
export function CustomFields({ entityType, entityId }) {
  const toast = useToast();

  const [defs, setDefs] = useState([]);
  const [options, setOptions] = useState({});
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [values, setValues] = useState({});

  useEffect(() => {
    let active = true;
    const load = async () => {
      const base = `/api/custom-fields/${entityType}`;
      try {
        const [loadedDefs, loadedValues] = await Promise.all([
          http.get(`${base}/definitions`),
          http.get(`${base}/${entityId}`),
        ]);
        if (!active) return;
        setValues(loadedValues ?? {});
        setDefs(loadedDefs ?? []);
        const opts = {};
        for (const d of (loadedDefs ?? []).filter(x => x.dataType === 'List' && x.lookupTypeCode)) {
          const rows = await http.get(`/api/common/lookups/${d.lookupTypeCode}`).catch(() => []);
          opts[d.code] = rows.map(r =>
            typeof r === 'string'
              ? { label: r, value: r }
              : { label: r.meaning ?? r.name ?? r.label ?? r.code, value: r.code ?? r.value },
          );
        }
        if (!active) return;
        setOptions(opts);
      } catch (e) {
        if (active) toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
      }
    };
    load();
    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [entityType, entityId]);

  const save = async e => {
    e?.preventDefault();
    setBusy(true);
    setError('');
    try {
      await http.put(`/api/custom-fields/${entityType}/${entityId}`, { values });
      toast.add({ severity: 'success', summary: 'Saved' });
    } catch (err) {
      setError(errorText(err));
    } finally {
      setBusy(false);
    }
  };

  if (!defs.length) return null;

  return (
    <>
      <form onSubmit={save}>
        <div className="form-grid">
          {defs.map(d =>
            d.dataType === 'Boolean' ? (
              <div key={d.code} className="field check">
                <UiCheckbox
                  inputId={`cf_${d.code}`}
                  binary
                  checked={!!values[d.code]}
                  onChange={v => setValues(prev => ({ ...prev, [d.code]: v }))}
                />
                <label htmlFor={`cf_${d.code}`}>{d.label}</label>
              </div>
            ) : (
              <div key={d.code} className="field">
                <label htmlFor={`cf_${d.code}`}>
                  {d.label}
                  {d.required && <span className="req">*</span>}
                </label>
                {d.dataType === 'Number' ? (
                  <UiNumber
                    inputId={`cf_${d.code}`}
                    value={values[d.code] ?? null}
                    onChange={v => setValues(prev => ({ ...prev, [d.code]: v }))}
                    useGrouping={false}
                    ariaLabel={d.label}
                  />
                ) : d.dataType === 'Date' ? (
                  <input
                    className="ui-input"
                    type="date"
                    id={`cf_${d.code}`}
                    name={d.code}
                    value={values[d.code] ?? ''}
                    onChange={e => setValues(prev => ({ ...prev, [d.code]: e.target.value }))}
                  />
                ) : d.dataType === 'List' ? (
                  <UiSelect
                    inputId={`cf_${d.code}`}
                    value={values[d.code] ?? null}
                    onChange={v => setValues(prev => ({ ...prev, [d.code]: v }))}
                    options={options[d.code] ?? []}
                    optionLabel="label"
                    optionValue="value"
                    showClear
                    placeholder="Select"
                    ariaLabel={d.label}
                  />
                ) : (
                  <input
                    className="ui-input"
                    id={`cf_${d.code}`}
                    name={d.code}
                    value={values[d.code] ?? ''}
                    onChange={e => setValues(prev => ({ ...prev, [d.code]: e.target.value }))}
                  />
                )}
              </div>
            ),
          )}
        </div>
        <div className="form-actions">
          <UiButton type="submit" label="Save" loading={busy} />
        </div>
      </form>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
    </>
  );
}
