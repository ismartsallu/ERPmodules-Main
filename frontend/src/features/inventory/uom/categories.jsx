import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiCheckbox, UiDialog, UiNumber, UiPaginator, UiSelect, UiTableWrap, UiTag, paginate, useToast } from '@/components/ui';

/** Categories of one category set, with default GL accounts per inventory org. */
export function Categories() {
  const toast = useToast();
  const auth = useAuth();
  const canManage = auth.can('INV.SETUP');

  const [sets, setSets] = useState([]);
  const [setId, setSetId] = useState(null);
  const [categories, setCategories] = useState([]);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [seeding, setSeeding] = useState(false);
  const [error, setError] = useState('');

  const [catDialog, setCatDialog] = useState(false);
  const [editing, setEditing] = useState(null);
  const [catModel, setCatModel] = useState({ code: '', description: '', isActive: true });

  const [accDialog, setAccDialog] = useState(false);
  const [current, setCurrent] = useState(null);
  const [accRows, setAccRows] = useState([]);

  const currentSet = sets.find(s => s.id === setId) ?? null;
  const pageRows = paginate(categories, page, pageSize);

  const loadCategories = useCallback(
    async id => {
      if (id === null) return;
      setLoading(true);
      try {
        setCategories(await http.get(`/api/inv/category-sets/${id}/categories`));
      } catch (e) {
        toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [toast],
  );

  const selectSet = useCallback(
    id => {
      setSetId(id);
      setCategories([]);
      setPage(0);
      if (id !== null) loadCategories(id);
    },
    [loadCategories],
  );

  const loadSets = useCallback(
    async (currentSelected = setId) => {
      try {
        const rows = await http.get('/api/inv/category-sets');
        setSets(rows);
        if (currentSelected === null && rows.length) {
          selectSet((rows.find(r => r.isMandatory) ?? rows[0]).id);
        }
      } catch (e) {
        toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
      }
    },
    [setId, selectSet, toast],
  );

  useEffect(() => {
    loadSets(null);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const openCategory = c => {
    setError('');
    setEditing(c ?? null);
    setCatModel(c ? { code: c.code, description: c.description, isActive: c.isActive } : { code: '', description: '', isActive: true });
    setCatDialog(true);
  };

  const saveCategory = async e => {
    e?.preventDefault?.();
    if (setId === null) return;
    setSaving(true);
    setError('');
    const url = editing ? `/api/inv/category-sets/${setId}/categories/${editing.id}` : `/api/inv/category-sets/${setId}/categories`;
    try {
      await (editing ? http.put(url, catModel) : http.post(url, catModel));
      setCatDialog(false);
      toast.add({ severity: 'success', summary: 'Saved' });
      await loadCategories(setId);
    } catch (err) {
      setError(errorText(err));
    } finally {
      setSaving(false);
    }
  };

  const openAccounts = async c => {
    setCurrent(c);
    setError('');
    setAccRows([]);
    setAccDialog(true);
    try {
      const [orgs, accounts] = await Promise.all([http.get('/api/inv/orgs'), http.get(`/api/inv/categories/${c.id}/accounts`)]);
      setAccRows(
        orgs.map(o => {
          const a = accounts.find(x => x.orgId === o.id);
          return {
            ...o,
            inventoryAccountId: a?.inventoryAccountId ?? null,
            expenseAccountId: a?.expenseAccountId ?? null,
            cogsAccountId: a?.cogsAccountId ?? null,
          };
        }),
      );
    } catch (e) {
      setError(errorText(e));
    }
  };

  const patchAccRow = (orgId, key, val) => setAccRows(rs => rs.map(r => (r.id === orgId ? { ...r, [key]: val } : r)));

  const saveAccounts = async () => {
    if (!current) return;
    setSaving(true);
    setError('');
    const body = accRows.map(r => ({
      orgId: r.id,
      inventoryAccountId: r.inventoryAccountId,
      expenseAccountId: r.expenseAccountId,
      cogsAccountId: r.cogsAccountId,
    }));
    try {
      await http.put(`/api/inv/categories/${current.id}/accounts`, body);
      setAccDialog(false);
      toast.add({ severity: 'success', summary: 'Accounts saved' });
    } catch (e) {
      setError(errorText(e));
    } finally {
      setSaving(false);
    }
  };

  const seed = async () => {
    setSeeding(true);
    try {
      await http.post('/api/inv/category-sets/seed', {});
      await loadSets(setId);
      toast.add({ severity: 'success', summary: 'Default sets seeded' });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Seed failed', detail: errorText(e) });
    } finally {
      setSeeding(false);
    }
  };

  return (
    <>
      <PageHeader title="Categories">
        {canManage && <UiButton icon="download" label="Seed default sets" severity="secondary" loading={seeding} onClick={seed} />}
      </PageHeader>

      <div className="toolbar">
        <div className="field">
          <label htmlFor="catSet">Category set</label>
          <UiSelect
            inputId="catSet"
            value={setId}
            onChange={selectSet}
            options={sets}
            optionLabel="name"
            optionValue="id"
            placeholder="Select a set"
            className="min-w-64"
          />
        </div>
        {currentSet && (
          <>
            {currentSet.isMandatory && <UiTag severity="info" value="Mandatory" />}
            {canManage && <UiButton icon="plus" label="New category" onClick={() => openCategory()} />}
          </>
        )}
      </div>

      {setId !== null && (
        <>
          <UiTableWrap loading={loading}>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Code</th>
                  <th>Description</th>
                  <th>Status</th>
                  <th className="actions"></th>
                </tr>
              </thead>
              <tbody>
                {pageRows.map(c => (
                  <tr key={c.id}>
                    <td>{c.code}</td>
                    <td>{c.description}</td>
                    <td><UiTag severity={c.isActive ? 'success' : 'secondary'} value={c.isActive ? 'Active' : 'Inactive'} /></td>
                    <td className="actions">
                      {canManage && <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit category" onClick={() => openCategory(c)} />}
                      <UiButton label="Accounts by org" icon="building" text onClick={() => openAccounts(c)} />
                    </td>
                  </tr>
                ))}
                {!pageRows.length && !loading && (
                  <tr>
                    <td colSpan={4}>No categories in this set yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </UiTableWrap>
          {categories.length > 20 && (
            <UiPaginator total={categories.length} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />
          )}
        </>
      )}

      <UiDialog
        header={`${editing ? 'Edit' : 'New'} category`}
        visible={catDialog}
        onVisibleChange={setCatDialog}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setCatDialog(false)} />
            <UiButton label="Save" loading={saving} onClick={saveCategory} />
          </>
        }
      >
        <form className="form-grid cols-1" id="catForm" onSubmit={saveCategory} aria-label="Category">
          <div className="field">
            <label htmlFor="catCode">Code<span className="req">*</span></label>
            <input
              id="catCode"
              className="ui-input"
              value={catModel.code}
              onChange={e => setCatModel(m => ({ ...m, code: e.target.value }))}
              required
              maxLength={60}
              placeholder="e.g. PPE.HELMET"
            />
          </div>
          <div className="field">
            <label htmlFor="catDesc">Description<span className="req">*</span></label>
            <input
              id="catDesc"
              className="ui-input"
              value={catModel.description}
              onChange={e => setCatModel(m => ({ ...m, description: e.target.value }))}
              required
              maxLength={150}
            />
          </div>
          <div className="field check">
            <UiCheckbox inputId="catActive" binary checked={catModel.isActive} onChange={v => setCatModel(m => ({ ...m, isActive: v }))} />
            <label htmlFor="catActive">Active</label>
          </div>
        </form>
        {error && <small className="err" role="alert">{error}</small>}
      </UiDialog>

      <UiDialog
        header={`Accounts by org: ${current?.code ?? ''}`}
        visible={accDialog}
        onVisibleChange={setAccDialog}
        width="min(760px, 95vw)"
        footer={
          <>
            <UiButton label="Close" severity="secondary" text onClick={() => setAccDialog(false)} />
            {canManage && accRows.length > 0 && <UiButton label="Save accounts" loading={saving} onClick={saveAccounts} />}
          </>
        }
      >
        <p className="text-muted mt-0">GL code combination IDs. Leave a field blank to use the organisation default.</p>
        {accRows.length ? (
          <div className="ui-table-wrap">
            <table className="ui-table acc-table">
              <thead>
                <tr>
                  <th scope="col">Organisation</th>
                  <th scope="col">Inventory</th>
                  <th scope="col">Expense</th>
                  <th scope="col">COGS</th>
                </tr>
              </thead>
              <tbody>
                {accRows.map(row => (
                  <tr key={row.id}>
                    <th scope="row">
                      {row.code} {row.name}
                    </th>
                    <td>
                      <label className="sr-only" htmlFor={`inv-${row.id}`}>
                        Inventory account for {row.code}
                      </label>
                      <UiNumber
                        inputId={`inv-${row.id}`}
                        value={row.inventoryAccountId}
                        onChange={v => patchAccRow(row.id, 'inventoryAccountId', v)}
                        useGrouping={false}
                        disabled={!canManage}
                      />
                    </td>
                    <td>
                      <label className="sr-only" htmlFor={`exp-${row.id}`}>
                        Expense account for {row.code}
                      </label>
                      <UiNumber
                        inputId={`exp-${row.id}`}
                        value={row.expenseAccountId}
                        onChange={v => patchAccRow(row.id, 'expenseAccountId', v)}
                        useGrouping={false}
                        disabled={!canManage}
                      />
                    </td>
                    <td>
                      <label className="sr-only" htmlFor={`cogs-${row.id}`}>
                        COGS account for {row.code}
                      </label>
                      <UiNumber
                        inputId={`cogs-${row.id}`}
                        value={row.cogsAccountId}
                        onChange={v => patchAccRow(row.id, 'cogsAccountId', v)}
                        useGrouping={false}
                        disabled={!canManage}
                      />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : (
          <p>No inventory organisations found.</p>
        )}
        {error && <small className="err" role="alert">{error}</small>}
      </UiDialog>
    </>
  );
}
