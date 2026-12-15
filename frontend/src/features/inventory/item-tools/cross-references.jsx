import { useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { HttpError, http } from '@/lib/api-client';
import { PageHeader, UiAutocomplete, UiButton, UiMessage, UiNumber, UiSelect, UiTableWrap, label as fmtLabel, useToast } from '@/components/ui';
import { TOOL_STYLES, searchItems } from './shared';

const REF_TYPES = ['Supplier', 'Customer', 'OldCode', 'Manufacturer', 'Gtin'];

/** Cross references (alternate identifiers) and substitute items for one item, plus the reverse lookup. */
export function CrossReferences() {
  const toast = useToast();
  const auth = useAuth();

  const [suggestions, setSuggestions] = useState([]);
  const [item, setItem] = useState(null);
  const [refs, setRefs] = useState([]);
  const [subs, setSubs] = useState([]);
  const [lookupResult, setLookupResult] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const [picked, setPicked] = useState(null);
  const [pickedSub, setPickedSub] = useState(null);
  const [newRef, setNewRef] = useState({ type: 'Supplier', value: '', partyName: '', description: '' });
  const [newSub, setNewSub] = useState({ priority: 1, reciprocal: false, notes: '' });
  const [lookup, setLookup] = useState({ type: 'Supplier', value: '' });

  const search = async q => {
    try {
      setSuggestions(await searchItems(q));
    } catch (e) {
      setError(errorText(e));
    }
  };

  const reloadFor = async id => {
    if (!id) return;
    try {
      const [r, s] = await Promise.all([
        http.get(`/api/inv/items/${id}/cross-references`),
        http.get(`/api/inv/items/${id}/substitutes`),
      ]);
      setRefs(r);
      setSubs(s);
    } catch (e) {
      setError(errorText(e));
    }
  };

  const loadItem = async it => {
    setItem(it);
    setLookupResult('');
    setError('');
    await reloadFor(it?.id);
  };

  const addRef = async () => {
    if (!item?.id) return;
    setBusy(true);
    setError('');
    try {
      await http.post(`/api/inv/items/${item.id}/cross-references`, {
        type: newRef.type,
        value: newRef.value.trim(),
        partyName: newRef.partyName || null,
        description: newRef.description || null,
        isActive: true,
      });
      setNewRef(r => ({ type: r.type, value: '', partyName: '', description: '' }));
      toast.add({ severity: 'success', summary: 'Added', detail: 'Cross reference saved' });
      await reloadFor(item.id);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const toggle = async r => {
    setError('');
    try {
      await http.put(`/api/inv/cross-references/${r.id}`, {
        type: r.type,
        value: r.value,
        partyName: r.partyName,
        description: r.description,
        isActive: !r.isActive,
      });
      await reloadFor(item?.id);
    } catch (e) {
      setError(errorText(e));
    }
  };

  const findRef = async () => {
    setLookupResult('');
    setError('');
    try {
      const hit = await http.get('/api/inv/cross-references/lookup', {
        params: { type: lookup.type, value: lookup.value.trim() },
      });
      setLookupResult(`Item ${hit.code} (id ${hit.itemId}).`);
    } catch (e) {
      if (e instanceof HttpError && e.status === 404) setLookupResult('No active cross reference matches.');
      else setError(errorText(e));
    }
  };

  const addSub = async () => {
    if (!item?.id || !pickedSub) return;
    setBusy(true);
    setError('');
    try {
      await http.post(`/api/inv/items/${item.id}/substitutes`, {
        substituteItemId: pickedSub.id,
        priority: newSub.priority ?? 1,
        reciprocal: newSub.reciprocal,
        notes: newSub.notes || null,
      });
      setPickedSub(null);
      setNewSub({ priority: 1, reciprocal: false, notes: '' });
      toast.add({ severity: 'success', summary: 'Added', detail: 'Substitute saved' });
      await reloadFor(item.id);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const removeSub = async s => {
    if (!item?.id) return;
    setError('');
    try {
      await http.delete(`/api/inv/items/${item.id}/substitutes/${s.id}`);
      await reloadFor(item.id);
    } catch (e) {
      setError(errorText(e));
    }
  };

  return (
    <>
      <style>{TOOL_STYLES}</style>
      <PageHeader title="Cross References & Substitutes" />

      <div className="toolbar">
        <div className="field">
          <label htmlFor="cr-item">Item</label>
          <UiAutocomplete
            inputId="cr-item"
            value={picked}
            onChange={setPicked}
            suggestions={suggestions}
            completeMethod={search}
            onSelect={loadItem}
            optionLabel="code"
            forceSelection
            placeholder="Code or description"
            ariaLabel="Find item"
          />
        </div>
      </div>

      {error && <UiMessage severity="error">{error}</UiMessage>}

      {item && (
        <>
          <section className="surface-card">
            <h3 className="card-title">Cross references for {item.code}</h3>
            <UiTableWrap>
              <table className="ui-table" style={{ minWidth: '40rem' }}>
                <thead>
                  <tr>
                    <th scope="col">Type</th>
                    <th scope="col">Value</th>
                    <th scope="col">Party</th>
                    <th scope="col">Description</th>
                    <th scope="col">Status</th>
                    <th scope="col" className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {refs.map(r => (
                    <tr key={r.id}>
                      <td>{fmtLabel(r.type)}</td>
                      <td>{r.value}</td>
                      <td>{r.partyName}</td>
                      <td>{r.description}</td>
                      <td>{r.isActive ? 'Active' : 'Inactive'}</td>
                      <td className="actions">
                        {auth.can('INV.ITEM_MANAGE') && (
                          <UiButton
                            label={r.isActive ? 'Deactivate' : 'Reactivate'}
                            size="small"
                            severity="secondary"
                            ariaLabel={`${r.isActive ? 'Deactivate ' : 'Reactivate '}${r.type} ${r.value}`}
                            onClick={() => toggle(r)}
                          />
                        )}
                      </td>
                    </tr>
                  ))}
                  {!refs.length && (
                    <tr>
                      <td colSpan={6}>No cross references yet.</td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>

            {auth.can('INV.ITEM_MANAGE') && (
              <>
                <div className="form-grid cols-4 mt-4">
                  <div className="field">
                    <label htmlFor="nr-type">Type</label>
                    <UiSelect inputId="nr-type" options={REF_TYPES} value={newRef.type} onChange={v => setNewRef(r => ({ ...r, type: v }))} ariaLabel="Reference type" />
                  </div>
                  <div className="field">
                    <label htmlFor="nr-value">Value (max 60)</label>
                    <input id="nr-value" className="ui-input" maxLength={60} value={newRef.value} onChange={e => setNewRef(r => ({ ...r, value: e.target.value }))} />
                  </div>
                  <div className="field">
                    <label htmlFor="nr-party">Party name</label>
                    <input id="nr-party" className="ui-input" maxLength={150} value={newRef.partyName} onChange={e => setNewRef(r => ({ ...r, partyName: e.target.value }))} />
                  </div>
                  <div className="field">
                    <label htmlFor="nr-desc">Description</label>
                    <input id="nr-desc" className="ui-input" maxLength={240} value={newRef.description} onChange={e => setNewRef(r => ({ ...r, description: e.target.value }))} />
                  </div>
                  <small className="hint span-all">A value can be used once per type. Deactivated references no longer resolve in lookups.</small>
                </div>
                <div className="form-actions">
                  <UiButton label="Add cross reference" icon="plus" disabled={!newRef.value.trim() || busy} onClick={addRef} />
                </div>
              </>
            )}
          </section>

          <section className="surface-card">
            <h3 className="card-title">Find item by cross reference</h3>
            <div className="toolbar">
              <div className="field">
                <label htmlFor="lk-type">Type</label>
                <UiSelect inputId="lk-type" options={REF_TYPES} value={lookup.type} onChange={v => setLookup(l => ({ ...l, type: v }))} ariaLabel="Lookup type" />
              </div>
              <div className="field">
                <label htmlFor="lk-value">Value</label>
                <input id="lk-value" className="ui-input" maxLength={60} value={lookup.value} onChange={e => setLookup(l => ({ ...l, value: e.target.value }))} />
              </div>
              <UiButton label="Find" icon="search" severity="secondary" disabled={!lookup.value.trim()} onClick={findRef} />
            </div>
            {lookupResult && (
              <p className="text-muted" aria-live="polite">
                {lookupResult}
              </p>
            )}
          </section>

          <section className="surface-card">
            <h3 className="card-title">Substitute items</h3>
            <UiTableWrap>
              <table className="ui-table" style={{ minWidth: '44rem' }}>
                <thead>
                  <tr>
                    <th scope="col">Direction</th>
                    <th scope="col">Item</th>
                    <th scope="col">Description</th>
                    <th scope="col">Priority</th>
                    <th scope="col">Reciprocal</th>
                    <th scope="col">Notes</th>
                    <th scope="col" className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {subs.map(s => (
                    <tr key={s.id}>
                      <td>{s.incoming ? 'Incoming' : 'Outgoing'}</td>
                      <td>{s.relatedCode}</td>
                      <td>{s.relatedDescription}</td>
                      <td>{s.priority}</td>
                      <td>{s.reciprocal ? 'Yes' : 'No'}</td>
                      <td>{s.notes}</td>
                      <td className="actions">
                        {auth.can('INV.ITEM_MANAGE') && (
                          <UiButton label="Remove" size="small" severity="danger" ariaLabel={`Remove substitute ${s.relatedCode}`} onClick={() => removeSub(s)} />
                        )}
                      </td>
                    </tr>
                  ))}
                  {!subs.length && (
                    <tr>
                      <td colSpan={7}>No substitutes.</td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>

            {auth.can('INV.ITEM_MANAGE') && (
              <>
                <div className="form-grid cols-4 mt-4">
                  <div className="field">
                    <label htmlFor="ns-item">Substitute item</label>
                    <UiAutocomplete
                      inputId="ns-item"
                      value={pickedSub}
                      onChange={setPickedSub}
                      suggestions={suggestions}
                      completeMethod={search}
                      optionLabel="code"
                      forceSelection
                      placeholder="Code or description"
                      ariaLabel="Substitute item"
                    />
                  </div>
                  <div className="field">
                    <label htmlFor="ns-prio">Priority (1 = first)</label>
                    <UiNumber inputId="ns-prio" value={newSub.priority} onChange={v => setNewSub(s => ({ ...s, priority: v }))} min={1} max={999} useGrouping={false} ariaLabel="Priority" />
                  </div>
                  <div className="field">
                    <label htmlFor="ns-notes">Notes</label>
                    <input id="ns-notes" className="ui-input" maxLength={300} value={newSub.notes} onChange={e => setNewSub(s => ({ ...s, notes: e.target.value }))} />
                  </div>
                  <div className="field check">
                    <input id="ns-recip" type="checkbox" checked={newSub.reciprocal} onChange={e => setNewSub(s => ({ ...s, reciprocal: e.target.checked }))} />
                    <label htmlFor="ns-recip">Also substitute back</label>
                  </div>
                </div>
                <div className="form-actions">
                  <UiButton label="Add substitute" icon="plus" disabled={!pickedSub || busy} onClick={addSub} />
                </div>
              </>
            )}
          </section>
        </>
      )}
    </>
  );
}
