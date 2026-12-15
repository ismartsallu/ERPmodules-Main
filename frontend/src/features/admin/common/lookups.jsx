import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiDialog, UiNumber, UiTableWrap, UiTag, useToast } from '@/components/ui';

const API = '/api/common';

/** Lookup types on the left; the selected type's values on the right, with add/edit. Values are deactivated, never deleted. */
export function Lookups() {
  const toast = useToast();

  const [types, setTypes] = useState([]);
  const [selected, setSelected] = useState(null);
  const [values, setValues] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const [typeDialog, setTypeDialog] = useState(false);
  const [typeEditing, setTypeEditing] = useState(null);
  const [typeForm, setTypeForm] = useState({ code: '', name: '' });

  const [valueDialog, setValueDialog] = useState(false);
  const [valueEditing, setValueEditing] = useState(null);
  const [valueForm, setValueForm] = useState({ code: '', meaning: '', description: '', sortOrder: 0, isActive: true });

  const fail = (e, summary) => toast.add({ severity: 'error', summary, detail: errorText(e) });

  const loadTypes = async () => {
    try {
      setTypes(await http.get(`${API}/lookup-types`));
    } catch (e) {
      fail(e, 'Load failed');
    }
  };

  useEffect(() => {
    loadTypes();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const loadValues = async (t = selected) => {
    if (!t) return;
    setLoading(true);
    try {
      setValues(await http.get(`${API}/lookup-types/${t.id}/values`));
    } catch (e) {
      fail(e, 'Load failed');
    } finally {
      setLoading(false);
    }
  };

  const select = async t => {
    setSelected(t);
    await loadValues(t);
  };

  const openType = t => {
    setError('');
    setTypeEditing(t ?? null);
    setTypeForm({ code: t?.code ?? '', name: t?.name ?? '' });
    setTypeDialog(true);
  };

  const saveType = async e => {
    e?.preventDefault();
    try {
      const body = { code: typeForm.code, name: typeForm.name };
      const saved = await (typeEditing
        ? http.put(`${API}/lookup-types/${typeEditing.id}`, body)
        : http.post(`${API}/lookup-types`, body));
      setTypeDialog(false);
      toast.add({ severity: 'success', summary: 'Saved' });
      if (selected?.id === saved.id) setSelected(saved);
      await loadTypes();
    } catch (err) {
      setError(errorText(err));
    }
  };

  const openValue = v => {
    setError('');
    setValueEditing(v ?? null);
    setValueForm({
      code: v?.code ?? '',
      meaning: v?.meaning ?? '',
      description: v?.description ?? '',
      sortOrder: v?.sortOrder ?? 0,
      isActive: v?.isActive ?? true,
    });
    setValueDialog(true);
  };

  const saveValue = async e => {
    e?.preventDefault();
    if (!selected) return;
    try {
      const body = { ...valueForm, description: valueForm.description || null };
      await (valueEditing
        ? http.put(`${API}/lookup-values/${valueEditing.id}`, body)
        : http.post(`${API}/lookup-types/${selected.id}/values`, body));
      setValueDialog(false);
      toast.add({ severity: 'success', summary: 'Saved' });
      await loadValues(selected);
    } catch (err) {
      setError(errorText(err));
    }
  };

  return (
    <div className="p-common-lookups">
      <style>{`
        .p-common-lookups .lookups { display: grid; grid-template-columns: minmax(260px, 1fr) minmax(0, 1.6fr); gap: 1.5rem; align-items: start; }
        @media (max-width: 800px) { .p-common-lookups .lookups { grid-template-columns: 1fr; } }
        .p-common-lookups .lookups h3 { margin: 0; }
      `}</style>
      <PageHeader title="Lookups">
        <UiButton icon="plus" label="New type" onClick={() => openType()} />
      </PageHeader>
      <div className="lookups">
        <section>
          <div className="section-head">
            <h3>Types</h3>
          </div>
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Code</th>
                  <th>Name</th>
                  <th>Kind</th>
                  <th className="actions"></th>
                </tr>
              </thead>
              <tbody>
                {types.length === 0 ? (
                  <tr>
                    <td colSpan={4}>
                      <EmptyState title="No lookup types yet." />
                    </td>
                  </tr>
                ) : (
                  types.map(t => (
                    <tr
                      key={t.id}
                      className={`clickable ${t.id === selected?.id ? 'selected' : ''}`.trim()}
                      tabIndex={0}
                      onClick={e => {
                        if (!e.target.closest('button')) select(t);
                      }}
                      onKeyDown={e => {
                        if (e.key === 'Enter' && e.target === e.currentTarget) select(t);
                      }}
                    >
                      <td>{t.code}</td>
                      <td>{t.name}</td>
                      <td>
                        <UiTag severity={t.isSystem ? 'info' : 'secondary'} value={t.isSystem ? 'System' : 'Custom'} />
                      </td>
                      <td className="actions">
                        <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit type" onClick={() => openType(t)} />
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </section>

        <section>
          <div className="section-head">
            <h3>{selected?.name ?? 'Select a type'}</h3>
            {selected && <UiButton icon="plus" label="New value" onClick={() => openValue()} />}
          </div>
          {selected && (
            <UiTableWrap loading={loading}>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Code</th>
                    <th>Meaning</th>
                    <th>Description</th>
                    <th className="num">Sort</th>
                    <th>Active</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {values.length === 0 ? (
                    <tr>
                      <td colSpan={6}>
                        <EmptyState title="No values yet." />
                      </td>
                    </tr>
                  ) : (
                    values.map(v => (
                      <tr key={v.id}>
                        <td>{v.code}</td>
                        <td>{v.meaning}</td>
                        <td>{v.description}</td>
                        <td className="num">{v.sortOrder}</td>
                        <td>
                          <UiTag severity={v.isActive ? 'success' : 'secondary'} value={v.isActive ? 'Yes' : 'No'} />
                        </td>
                        <td className="actions">
                          <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit value" onClick={() => openValue(v)} />
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          )}
        </section>
      </div>

      <UiDialog
        header={`${typeEditing ? 'Edit' : 'New'} lookup type`}
        visible={typeDialog}
        onVisibleChange={setTypeDialog}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setTypeDialog(false)} />
            <UiButton label="Save" onClick={saveType} />
          </>
        }
      >
        <form className="form-grid cols-1" id="typeForm" onSubmit={saveType}>
          <div className="field">
            <label htmlFor="tCode">
              Code<span className="req">*</span>
            </label>
            <input
              className="ui-input"
              id="tCode"
              name="tCode"
              value={typeForm.code}
              onChange={e => setTypeForm(f => ({ ...f, code: e.target.value }))}
              readOnly={!!typeEditing}
            />
          </div>
          <div className="field">
            <label htmlFor="tName">
              Name<span className="req">*</span>
            </label>
            <input
              className="ui-input"
              id="tName"
              name="tName"
              value={typeForm.name}
              onChange={e => setTypeForm(f => ({ ...f, name: e.target.value }))}
            />
          </div>
        </form>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </UiDialog>

      <UiDialog
        header={`${valueEditing ? 'Edit' : 'New'} value`}
        visible={valueDialog}
        onVisibleChange={setValueDialog}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setValueDialog(false)} />
            <UiButton label="Save" onClick={saveValue} />
          </>
        }
      >
        <form className="form-grid cols-1" id="valueForm" onSubmit={saveValue}>
          <div className="field">
            <label htmlFor="vCode">
              Code<span className="req">*</span>
            </label>
            <input
              className="ui-input"
              id="vCode"
              name="vCode"
              value={valueForm.code}
              onChange={e => setValueForm(f => ({ ...f, code: e.target.value }))}
              readOnly={!!valueEditing}
            />
          </div>
          <div className="field">
            <label htmlFor="vMeaning">
              Meaning<span className="req">*</span>
            </label>
            <input
              className="ui-input"
              id="vMeaning"
              name="vMeaning"
              value={valueForm.meaning}
              onChange={e => setValueForm(f => ({ ...f, meaning: e.target.value }))}
            />
          </div>
          <div className="field">
            <label htmlFor="vDescription">Description</label>
            <input
              className="ui-input"
              id="vDescription"
              name="vDescription"
              value={valueForm.description}
              onChange={e => setValueForm(f => ({ ...f, description: e.target.value }))}
            />
          </div>
          <div className="field">
            <label htmlFor="vSort">Sort order</label>
            <UiNumber
              inputId="vSort"
              value={valueForm.sortOrder ?? null}
              onChange={v => setValueForm(f => ({ ...f, sortOrder: v }))}
              useGrouping={false}
            />
          </div>
          <div className="field check">
            <UiCheckbox
              inputId="vActive"
              binary
              checked={!!valueForm.isActive}
              onChange={v => setValueForm(f => ({ ...f, isActive: v }))}
            />
            <label htmlFor="vActive">Active</label>
          </div>
        </form>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </UiDialog>
    </div>
  );
}
