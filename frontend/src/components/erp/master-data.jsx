import { useCallback, useEffect, useMemo, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import {
  EmptyState,
  PageHeader,
  UiButton,
  UiCheckbox,
  UiDialog,
  UiIcon,
  UiMultiSelect,
  UiNumber,
  UiPaginator,
  UiSelect,
  UiSortable,
  UiTableWrap,
  UiTag,
  formatNumber,
  humanize,
  paginate,
  useTableSort,
  useToast,
} from '@/components/ui';
import { GlAccount } from './gl-account';

/** List + create/edit dialog for simple master data, driven by a route-provided config. */
export function MasterData({ config, reloadKey = 0 }) {
  const toast = useToast();
  const auth = useAuth();

  const key = config.key ?? 'id';
  const listFields = useMemo(() => config.fields.filter(f => !f.hideInList && f.type !== 'password'), [config]);
  const canManage = auth.can(config.managePerm);

  const [rows, setRows] = useState([]);
  const [opts, setOpts] = useState({});
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [editing, setEditing] = useState(null);
  const [dialog, setDialog] = useState(false);
  const [model, setModel] = useState({});
  const [ledgers, setLedgers] = useState([]);

  const [query, setQuery] = useState('');
  const sort = useTableSort();
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setRows(await http.get(config.endpoint));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [config.endpoint, toast]);

  const loadOptions = useCallback(async () => {
    const result = {};
    for (const f of config.fields) {
      if (!f.options) continue;
      if (Array.isArray(f.options)) {
        result[f.key] = f.options;
        continue;
      }
      const src = f.options;
      const data = await http.get(src.url).catch(() => []);
      result[f.key] = data.map(d =>
        typeof d === 'string' ? { label: f.enum ? humanize(d) : d, value: d } : { label: d[src.label], value: d[src.value] },
      );
    }
    setOpts(result);
    if (config.fields.some(f => f.ledgerKey)) {
      setLedgers(await http.get('/api/org/ledgers').catch(() => []));
    }
  }, [config]);

  useEffect(() => {
    setQuery('');
    setPage(0);
    setDialog(false);
    load();
    loadOptions();
  }, [config, reloadKey, load, loadOptions]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return q ? rows.filter(r => listFields.some(f => String(r[f.key] ?? '').toLowerCase().includes(q))) : rows;
  }, [rows, query, listFields]);

  const sorted = useMemo(() => sort.apply(filtered), [sort, filtered]);
  const pageRows = useMemo(() => {
    const last = Math.max(0, Math.ceil(sorted.length / pageSize) - 1);
    return paginate(sorted, Math.min(page, last), pageSize);
  }, [sorted, page, pageSize]);

  const fmtAmount = v => (typeof v === 'number' ? formatNumber(v, { min: 2, max: 2 }) : v);
  const search = q => {
    setQuery(q);
    setPage(0);
  };

  const siblingAccount = f =>
    config.fields
      .filter(x => x.type === 'account' && x.key !== f.key)
      .map(x => model[x.key])
      .find(v => !!v) ?? null;

  const coaFor = f => (f.ledgerKey ? ledgers.find(l => l.id === model[f.ledgerKey])?.coaId ?? null : null);
  const labelOf = (f, v) => opts[f.key]?.find(o => o.value === v)?.label ?? v;
  const display = (f, row) => ((f.fromRow ? f.fromRow(row) : row[f.key]) ?? []).join(', ');

  const open = row => {
    setError('');
    setEditing(row ?? null);
    setModel(
      Object.fromEntries(
        config.fields.map(f => [
          f.key,
          row ? (f.fromRow ? f.fromRow(row) : row[f.key]) : f.default ?? (f.type === 'multiselect' ? [] : null),
        ]),
      ),
    );
    setDialog(true);
  };

  const save = async e => {
    e?.preventDefault();
    setSaving(true);
    setError('');
    const url = config.endpoint;
    try {
      await (editing ? http.put(`${url}/${editing[key]}`, model) : http.post(url, model));
      setDialog(false);
      toast.add({ severity: 'success', summary: 'Saved' });
      await load();
    } catch (err) {
      setError(errorText(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <PageHeader title={config.title} subtitle={`${rows.length} records`}>
        {canManage && <UiButton icon="plus" label="New" onClick={() => open()} />}
      </PageHeader>
      <div className="toolbar">
        <span className="search-field">
          <UiIcon name="search" />
          <input
            className="ui-input"
            type="search"
            placeholder="Search"
            aria-label="Search"
            value={query}
            onChange={e => search(e.target.value)}
          />
        </span>
      </div>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              {listFields.map(f => (
                <UiSortable key={f.key} field={f.key} sort={sort} className={f.type === 'number' ? 'num' : ''}>
                  {f.label}
                </UiSortable>
              ))}
              {canManage && config.canEdit !== false && <th className="actions"></th>}
            </tr>
          </thead>
          <tbody>
            {pageRows.length === 0 ? (
              <tr>
                <td colSpan={listFields.length + 1}>
                  <EmptyState title="No records yet" message="Nothing to show. Adjust the search or create a new record." />
                </td>
              </tr>
            ) : (
              pageRows.map((row, idx) => (
                <tr key={row[key] ?? idx}>
                  {listFields.map(f => (
                    <td key={f.key} className={f.type === 'number' ? 'num' : undefined}>
                      {f.type === 'checkbox' ? (
                        <UiTag severity={row[f.key] ? 'success' : 'secondary'} value={row[f.key] ? 'Yes' : 'No'} />
                      ) : f.type === 'select' ? (
                        labelOf(f, row[f.key])
                      ) : f.type === 'multiselect' ? (
                        display(f, row)
                      ) : f.amount ? (
                        fmtAmount(row[f.key])
                      ) : f.enum ? (
                        humanize(row[f.key])
                      ) : (
                        row[f.key]
                      )}
                    </td>
                  ))}
                  {canManage && config.canEdit !== false && (
                    <td className="actions">
                      <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit" onClick={() => open(row)} />
                    </td>
                  )}
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      {rows.length > 20 && (
        <UiPaginator total={filtered.length} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />
      )}

      <UiDialog
        header={(editing ? 'Edit ' : 'New ') + config.title}
        visible={dialog}
        onVisibleChange={setDialog}
        modal
        width="min(560px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Save" loading={saving} onClick={save} />
          </>
        }
      >
        <form className="form-grid cols-1" onSubmit={save} id="mdForm">
          {config.fields.map(f =>
            f.type === 'checkbox' ? (
              <div key={f.key} className="field check">
                <UiCheckbox
                  inputId={f.key}
                  binary
                  checked={!!model[f.key]}
                  onChange={v => setModel(m => ({ ...m, [f.key]: v }))}
                />
                <label htmlFor={f.key}>{f.label}</label>
              </div>
            ) : (
              <div key={f.key} className="field">
                <label htmlFor={f.key}>
                  {f.label}
                  {f.required && <span className="req">*</span>}
                </label>
                {f.type === 'number' ? (
                  <UiNumber
                    inputId={f.key}
                    value={model[f.key] ?? null}
                    onChange={v => setModel(m => ({ ...m, [f.key]: v }))}
                    useGrouping={!!f.amount}
                    maxFractionDigits={f.amount ? 2 : undefined}
                  />
                ) : f.type === 'select' ? (
                  <UiSelect
                    inputId={f.key}
                    value={model[f.key] ?? null}
                    onChange={v => setModel(m => ({ ...m, [f.key]: v }))}
                    options={opts[f.key] ?? []}
                    optionLabel="label"
                    optionValue="value"
                    filter
                    disabled={!!editing && !!f.readonlyOnEdit}
                    placeholder="Select"
                  />
                ) : f.type === 'multiselect' ? (
                  <UiMultiSelect
                    inputId={f.key}
                    value={model[f.key] ?? []}
                    onChange={v => setModel(m => ({ ...m, [f.key]: v }))}
                    options={opts[f.key] ?? []}
                    optionLabel="label"
                    optionValue="value"
                    display="chip"
                  />
                ) : f.type === 'account' ? (
                  <GlAccount
                    inputId={f.key}
                    ariaLabel={f.label}
                    value={model[f.key] ?? null}
                    onChange={v => setModel(m => ({ ...m, [f.key]: v }))}
                    coaId={coaFor(f)}
                    defaultId={siblingAccount(f)}
                  />
                ) : f.type === 'password' ? (
                  <input
                    className="ui-input"
                    type="password"
                    id={f.key}
                    name={f.key}
                    value={model[f.key] ?? ''}
                    onChange={e => setModel(m => ({ ...m, [f.key]: e.target.value }))}
                    autoComplete="new-password"
                  />
                ) : (
                  <input
                    className="ui-input"
                    id={f.key}
                    name={f.key}
                    value={model[f.key] ?? ''}
                    onChange={e => setModel(m => ({ ...m, [f.key]: e.target.value }))}
                    readOnly={!!editing && !!f.readonlyOnEdit}
                  />
                )}
              </div>
            ),
          )}
        </form>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </UiDialog>
    </>
  );
}
