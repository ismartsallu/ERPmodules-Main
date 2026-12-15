import { useEffect, useMemo, useRef, useState } from 'react';
import { saveBlob } from '@/features/payables/payments/pay-util';
import { errorText } from '@/lib/errors';
import { HttpError, http } from '@/lib/api-client';
import {
  EmptyState,
  PageHeader,
  UiButton,
  UiCheckbox,
  UiDialog,
  UiIcon,
  UiNumber,
  UiSelect,
  UiTag,
  humanize,
  useToast,
} from '@/components/ui';

const API = '/api/gl';
const QUALIFIERS = ['None', 'Balancing', 'CostCenter', 'NaturalAccount', 'Intercompany', 'Project'].map(v => ({
  label: v,
  value: v,
}));
const TYPES = ['Asset', 'Liability', 'Equity', 'Revenue', 'Expense'].map(v => ({ label: v, value: v }));

const blankValue = () => ({
  value: '',
  description: '',
  parentId: null,
  isSummary: false,
  accountType: null,
  allowBudgeting: true,
  isActive: true,
});

/** Chart of accounts setup: charts (freeze, Excel export/import), segment structure, segment value hierarchy, and account combinations. */
export function Coa() {
  const toast = useToast();
  const pickerRef = useRef(null);
  const importForRef = useRef(null);

  const [coas, setCoas] = useState([]);
  const [coa, setCoa] = useState(null);
  const [segments, setSegments] = useState([]);
  const [segment, setSegment] = useState(null);
  const [values, setValues] = useState([]);
  const [combos, setCombos] = useState([]);
  const [error, setError] = useState('');
  const [comboError, setComboError] = useState('');
  const [valueQuery, setValueQuery] = useState('');
  const [comboQuery, setComboQuery] = useState('');
  const [newCode, setNewCode] = useState('');

  const [collapsed, setCollapsed] = useState(() => new Set());

  const [coaDialog, setCoaDialog] = useState(false);
  const [coaStandard, setCoaStandard] = useState(false);
  const [coaEditing, setCoaEditing] = useState(null);
  const [coaForm, setCoaForm] = useState({ code: '', name: '', delimiter: '.' });

  const [segDialog, setSegDialog] = useState(false);
  const [segEditing, setSegEditing] = useState(null);
  const [segForm, setSegForm] = useState({ code: '', name: '', qualifier: 'None', maxLength: 10 });

  const [valDialog, setValDialog] = useState(false);
  const [valEditing, setValEditing] = useState(null);
  const [valForm, setValForm] = useState(blankValue);

  const [codeDialog, setCodeDialog] = useState(false);
  const [codeEditing, setCodeEditing] = useState(null);
  const [codeForm, setCodeForm] = useState('');

  const [confirmOpen, setConfirmOpen] = useState(false);
  const [confirmAct, setConfirmAct] = useState(null);

  const [importTitle, setImportTitle] = useState('');
  const [importErrors, setImportErrors] = useState([]);

  const fail = (e, summary = 'Load failed') =>
    toast.add({ severity: 'error', summary, detail: errorText(e) });

  const loadSegments = async (chart = coa) => {
    if (!chart) return;
    try {
      setSegments(await http.get(`${API}/coas/${chart.id}/segments`));
    } catch (e) {
      fail(e);
    }
  };

  const loadValues = async (seg = segment, q = valueQuery) => {
    if (!seg) return;
    try {
      setValues(await http.get(`${API}/segments/${seg.id}/values`, { params: { q } }));
    } catch (e) {
      fail(e);
    }
  };

  const loadCombos = async (chart = coa, q = comboQuery) => {
    if (!chart) return;
    try {
      setCombos(await http.get(`${API}/combinations`, { params: { coaId: chart.id, q } }));
    } catch (e) {
      fail(e);
    }
  };

  const selectCoa = async c => {
    setCoa(c);
    setSegment(null);
    setValues([]);
    setComboError('');
    await Promise.all([loadSegments(c), loadCombos(c, comboQuery)]);
  };

  const loadCoas = async (autoSelect = false) => {
    try {
      const list = await http.get(`${API}/coas`);
      setCoas(list);
      // Open the chart straight away so its segments and values are visible without an extra click.
      if (autoSelect && list.length) await selectCoa(list[0]);
      return list;
    } catch (e) {
      fail(e);
      return [];
    }
  };

  useEffect(() => {
    loadCoas(true);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  /** Value hierarchy flattened depth-first into table rows; children of collapsed parents are skipped. */
  const visibleRows = useMemo(() => {
    const ids = new Set(values.map(v => v.id));
    const kids = new Map();
    for (const v of values) {
      const k = v.parentId && ids.has(v.parentId) ? v.parentId : null;
      if (!kids.has(k)) kids.set(k, []);
      kids.get(k).push(v);
    }
    const out = [];
    const walk = (parent, level) => {
      for (const v of kids.get(parent) ?? []) {
        out.push({ v, level, hasChildren: kids.has(v.id) });
        if (!collapsed.has(v.id)) walk(v.id, level + 1);
      }
    };
    walk(null, 0);
    return out;
  }, [values, collapsed]);

  const toggle = id => {
    setCollapsed(c => {
      const n = new Set(c);
      if (!n.delete(id)) n.add(id);
      return n;
    });
  };

  const summaryOptions = useMemo(
    () =>
      values
        .filter(v => v.isSummary && v.id !== valEditing?.id)
        .map(v => ({ label: `${v.value} ${v.description}`, value: v.id })),
    [values, valEditing],
  );

  const selectSegment = async s => {
    setSegment(s);
    setValueQuery('');
    await loadValues(s, '');
  };

  const createCombo = async () => {
    if (!coa || !newCode.trim()) return;
    setComboError('');
    try {
      await http.post(`${API}/combinations`, { coaId: coa.id, code: newCode.trim() });
      setNewCode('');
      toast.add({ severity: 'success', summary: 'Account ready' });
      await loadCombos(coa, comboQuery);
    } catch (e) {
      setComboError(errorText(e));
    }
  };

  const saveCombo = async (x, patch) => {
    const next = { ...x, ...patch };
    setCombos(prev => prev.map(item => (item.id === x.id ? next : item)));
    try {
      await http.put(`${API}/combinations/${x.id}`, {
        allowPosting: next.allowPosting,
        allowBudgeting: next.allowBudgeting,
        isEnabled: next.isEnabled,
      });
    } catch (e) {
      fail(e, 'Save failed');
      await loadCombos(coa, comboQuery);
    }
  };

  const openCode = x => {
    setError('');
    setCodeEditing(x);
    setCodeForm(x.code);
    setCodeDialog(true);
  };

  const saveCode = async e => {
    e?.preventDefault();
    try {
      await http.put(`${API}/combinations/${codeEditing.id}/code`, { code: codeForm.trim() });
      setCodeDialog(false);
      toast.add({ severity: 'success', summary: 'Account updated' });
      await loadCombos(coa, comboQuery);
    } catch (err) {
      setError(errorText(err));
    }
  };

  const ask = (kind, target) => {
    setError('');
    setConfirmAct(
      kind === 'freeze'
        ? {
            kind,
            label: target.code,
            run: async () => {
              await http.post(`${API}/coas/${target.id}/freeze`, {});
              const list = await loadCoas(false);
              setCoa(prev => list.find(c => c.id === target.id) ?? prev);
            },
          }
        : {
            kind,
            label: target.code,
            run: async () => {
              await http.delete(`${API}/combinations/${target.id}`);
              await loadCombos(coa, comboQuery);
            },
          },
    );
    setConfirmOpen(true);
  };

  const confirmed = async () => {
    const act = confirmAct;
    try {
      await act.run();
      toast.add({ severity: 'success', summary: act.kind === 'freeze' ? 'Chart frozen' : 'Account deleted' });
      setConfirmOpen(false);
    } catch (e) {
      setError(errorText(e));
    }
  };

  const exportCoa = async c => {
    try {
      saveBlob(
        await http.get(`${API}/coas/${c.id}/export`, { responseType: 'blob' }),
        `${c.code}-chart-of-accounts.xlsx`,
      );
    } catch (e) {
      fail(e, 'Export failed');
    }
  };

  const importCoa = async input => {
    const file = input.files?.[0];
    const c = importForRef.current;
    if (!file || !c) return;
    const body = new FormData();
    body.append('file', file);
    input.value = '';
    setImportErrors([]);
    try {
      const r = await http.post(`${API}/coas/${c.id}/import`, body);
      toast.add({
        severity: 'success',
        summary: 'Import done',
        detail: `${r.valuesCreated} values added, ${r.valuesUpdated} updated; ${r.combinationsCreated} accounts added, ${r.combinationsExisting} already existed.`,
      });
      await selectCoa(c);
    } catch (e) {
      const list = e instanceof HttpError ? e.error?.errors : null;
      if (Array.isArray(list)) {
        setImportErrors(list);
        setImportTitle(e.error.title);
      } else {
        fail(e, 'Import failed');
      }
    }
  };

  const openCoa = (standard = false, c) => {
    setError('');
    setCoaStandard(standard);
    setCoaEditing(c ?? null);
    setCoaForm({ code: c?.code ?? '', name: c?.name ?? '', delimiter: c?.delimiter ?? '.' });
    setCoaDialog(true);
  };

  const saveCoa = async e => {
    e?.preventDefault();
    try {
      const saved = await (coaEditing
        ? http.put(`${API}/coas/${coaEditing.id}`, coaForm)
        : http.post(`${API}/coas${coaStandard ? '/standard' : ''}`, coaForm));
      setCoaDialog(false);
      toast.add({ severity: 'success', summary: 'Saved' });
      const list = await loadCoas(false);
      await selectCoa(list.find(c => c.id === saved.id) ?? saved);
    } catch (err) {
      setError(errorText(err));
    }
  };

  const openSeg = s => {
    setError('');
    setSegEditing(s ?? null);
    setSegForm({
      code: s?.code ?? '',
      name: s?.name ?? '',
      qualifier: s?.qualifier ?? 'None',
      maxLength: s?.maxLength ?? 10,
    });
    setSegDialog(true);
  };

  const saveSeg = async e => {
    e?.preventDefault();
    if (!coa) return;
    try {
      await (segEditing
        ? http.put(`${API}/coas/${coa.id}/segments/${segEditing.id}`, segForm)
        : http.post(`${API}/coas/${coa.id}/segments`, segForm));
      setSegDialog(false);
      toast.add({ severity: 'success', summary: 'Saved' });
      await loadSegments(coa);
    } catch (err) {
      setError(errorText(err));
    }
  };

  const openValue = (v, parent) => {
    setError('');
    setValEditing(v ?? null);
    setValForm(
      v
        ? {
            value: v.value,
            description: v.description,
            parentId: v.parentId,
            isSummary: v.isSummary,
            accountType: v.accountType,
            allowBudgeting: v.allowBudgeting,
            isActive: v.isActive,
          }
        : { ...blankValue(), parentId: parent?.id ?? null, accountType: parent?.accountType ?? null },
    );
    setValDialog(true);
  };

  const saveValue = async e => {
    e?.preventDefault();
    if (!segment) return;
    try {
      await (valEditing
        ? http.put(`${API}/segment-values/${valEditing.id}`, valForm)
        : http.post(`${API}/segments/${segment.id}/values`, valForm));
      setValDialog(false);
      toast.add({ severity: 'success', summary: 'Saved' });
      await loadValues(segment, valueQuery);
    } catch (err) {
      setError(errorText(err));
    }
  };

  return (
    <div className="p-gl-coa-coa">
      <style>{`
        .p-gl-coa-coa .inline { display: flex; gap: .5rem; align-items: center; flex-wrap: wrap; }
        .p-gl-coa-coa .inline input { min-width: 16rem; }
        .p-gl-coa-coa tr.clickable { cursor: pointer; }
        .p-gl-coa-coa .tree-cell { display: flex; align-items: center; gap: .25rem; }
        .p-gl-coa-coa .toggle { width: 1.6rem; height: 1.6rem; display: inline-grid; place-items: center; flex: none; border: 0; border-radius: var(--ui-radius-sm); background: none; color: var(--ui-text); cursor: pointer; }
        .p-gl-coa-coa .toggle:hover { background: var(--ui-hover); }
        .p-gl-coa-coa .toggle:focus-visible { outline: 2px solid var(--ui-primary); outline-offset: 1px; }
        .p-gl-coa-coa .toggle .ui-icon { transition: transform .12s; }
        .p-gl-coa-coa .toggle[aria-expanded='true'] .ui-icon { transform: rotate(90deg); }
        .p-gl-coa-coa .spacer { width: 1.6rem; flex: none; }
        .p-gl-coa-coa .summary-val { font-weight: 600; }
      `}</style>

      <PageHeader title="Chart of Accounts" subtitle="Charts, segments, segment values and account combinations">
        <UiButton icon="plus" label="New chart" severity="secondary" onClick={() => openCoa()} />
        <UiButton icon="sitemap" label="Create standard 6-segment COA" onClick={() => openCoa(true)} />
      </PageHeader>

      <section className="surface-card">
        <h3 className="card-title">Charts</h3>
        <div className="ui-table-wrap">
          <table className="ui-table">
            <thead>
              <tr>
                <th>Code</th>
                <th>Name</th>
                <th>Delimiter</th>
                <th>Structure</th>
                <th className="actions"></th>
              </tr>
            </thead>
            <tbody>
              {coas.length === 0 ? (
                <tr>
                  <td colSpan={5}>
                    <EmptyState title="No charts of accounts yet" message="Create a chart to get started." />
                  </td>
                </tr>
              ) : (
                coas.map(c => (
                  <tr
                    key={c.id}
                    className={`clickable ${c.id === coa?.id ? 'selected' : ''}`.trim()}
                    tabIndex={0}
                    onClick={() => selectCoa(c)}
                    onKeyDown={e => {
                      if (e.key === 'Enter' && e.target === e.currentTarget) selectCoa(c);
                    }}
                  >
                    <td>{c.code}</td>
                    <td>{c.name}</td>
                    <td>{c.delimiter}</td>
                    <td>
                      <UiTag severity={c.isFrozen ? 'info' : 'warn'} value={c.isFrozen ? 'Frozen' : 'Open'} />
                    </td>
                    <td className="actions" style={{ whiteSpace: 'nowrap' }}>
                      {!c.isFrozen && (
                        <UiButton
                          icon="lock"
                          label="Freeze"
                          text
                          severity="secondary"
                          onClick={e => {
                            e.stopPropagation();
                            ask('freeze', c);
                          }}
                        />
                      )}
                      <UiButton
                        icon="download"
                        label="Export"
                        text
                        severity="secondary"
                        onClick={e => {
                          e.stopPropagation();
                          exportCoa(c);
                        }}
                      />
                      <UiButton
                        icon="upload"
                        label="Import"
                        text
                        severity="secondary"
                        onClick={e => {
                          e.stopPropagation();
                          importForRef.current = c;
                          pickerRef.current?.click();
                        }}
                      />
                      <UiButton
                        icon="pencil"
                        text
                        severity="secondary"
                        ariaLabel="Edit chart"
                        onClick={e => {
                          e.stopPropagation();
                          openCoa(false, c);
                        }}
                      />
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
        <input
          ref={pickerRef}
          type="file"
          accept=".xlsx"
          hidden
          aria-label="Chart of accounts workbook"
          onChange={e => importCoa(e.target)}
        />
        <p className="text-muted mb-0">
          Export gives a workbook with a Values sheet and a Combinations sheet. Fill in the same layout and Import it: new values and accounts are added, existing values are updated, and any bad row rejects the whole file.
        </p>
        {importErrors.length > 0 && (
          <>
            <p className="error" role="alert">
              {importTitle}
            </p>
            <div className="ui-table-wrap">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Sheet</th>
                    <th className="num">Row</th>
                    <th>Error</th>
                  </tr>
                </thead>
                <tbody>
                  {importErrors.map((e, idx) => (
                    <tr key={idx}>
                      <td>{e.sheet}</td>
                      <td className="num">{e.row}</td>
                      <td>{e.message}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}
      </section>

      {coa && (
        <>
          <section className="surface-card">
            <div className="section-head">
              <h3 className="card-title">Segments of {coa.code}</h3>
              {!coa.isFrozen && <UiButton icon="plus" label="Add segment" onClick={() => openSeg()} />}
            </div>
            {coa.isFrozen && (
              <p className="text-muted">
                <UiIcon name="lock" /> The structure is frozen: segments and the delimiter can no longer change. Values and accounts can still be added.
              </p>
            )}
            <p className="text-muted">Select a segment, or use its Values button, to add and edit the segment's values.</p>
            <div className="ui-table-wrap">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th className="num">#</th>
                    <th>Code</th>
                    <th>Name</th>
                    <th>Qualifier</th>
                    <th className="num">Length</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {segments.length === 0 ? (
                    <tr>
                      <td colSpan={6}>
                        <EmptyState title="No segments yet" message="Add the first segment of this chart." />
                      </td>
                    </tr>
                  ) : (
                    segments.map(s => (
                      <tr
                        key={s.id}
                        className={`clickable ${s.id === segment?.id ? 'selected' : ''}`.trim()}
                        tabIndex={0}
                        onClick={() => selectSegment(s)}
                        onKeyDown={e => {
                          if (e.key === 'Enter' && e.target === e.currentTarget) selectSegment(s);
                        }}
                      >
                        <td className="num">{s.segmentNum}</td>
                        <td>{s.code}</td>
                        <td>{s.name}</td>
                        <td>{humanize(s.qualifier)}</td>
                        <td className="num">{s.maxLength}</td>
                        <td className="actions" style={{ whiteSpace: 'nowrap' }}>
                          <UiButton
                            icon="list"
                            label="Values"
                            text
                            severity="secondary"
                            onClick={e => {
                              e.stopPropagation();
                              selectSegment(s);
                            }}
                          />
                          {!coa.isFrozen && (
                            <UiButton
                              icon="pencil"
                              text
                              severity="secondary"
                              ariaLabel="Edit segment"
                              onClick={e => {
                                e.stopPropagation();
                                openSeg(s);
                              }}
                            />
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </section>

          {segment && (
            <section className="surface-card">
              <div className="section-head">
                <h3 className="card-title">Values of {segment.name}</h3>
                <div className="inline">
                  <span className="search-field">
                    <UiIcon name="search" />
                    <input
                      className="ui-input"
                      type="search"
                      placeholder="Search values"
                      aria-label="Search values"
                      value={valueQuery}
                      onChange={e => {
                        const q = e.target.value;
                        setValueQuery(q);
                        loadValues(segment, q);
                      }}
                    />
                  </span>
                  <UiButton icon="plus" label="Add value" onClick={() => openValue()} />
                </div>
              </div>
              <div className="ui-table-wrap">
                <table className="ui-table">
                  <thead>
                    <tr>
                      <th>Value</th>
                      <th>Description</th>
                      <th>Kind</th>
                      <th>Type</th>
                      <th>Active</th>
                      <th className="actions"></th>
                    </tr>
                  </thead>
                  <tbody>
                    {visibleRows.length === 0 ? (
                      <tr>
                        <td colSpan={6}>
                          <EmptyState title="No values yet" message="Add the first value of this segment." />
                        </td>
                      </tr>
                    ) : (
                      visibleRows.map(r => (
                        <tr key={r.v.id}>
                          <td>
                            <div className="tree-cell" style={{ paddingInlineStart: `${r.level * 1.5}rem` }}>
                              {r.hasChildren ? (
                                <button
                                  type="button"
                                  className="toggle"
                                  aria-expanded={!collapsed.has(r.v.id)}
                                  aria-label={(collapsed.has(r.v.id) ? 'Expand ' : 'Collapse ') + r.v.value}
                                  onClick={() => toggle(r.v.id)}
                                >
                                  <UiIcon name="chevron-right" />
                                </button>
                              ) : (
                                <span className="spacer"></span>
                              )}
                              <span className={r.v.isSummary ? 'summary-val' : undefined}>{r.v.value}</span>
                            </div>
                          </td>
                          <td>{r.v.description}</td>
                          <td>{r.v.isSummary ? 'Summary' : 'Postable'}</td>
                          <td>{humanize(r.v.accountType)}</td>
                          <td>
                            <UiTag severity={r.v.isActive ? 'success' : 'secondary'} value={r.v.isActive ? 'Yes' : 'No'} />
                          </td>
                          <td className="actions">
                            {r.v.isSummary && (
                              <UiButton
                                icon="plus"
                                text
                                severity="secondary"
                                ariaLabel="Add child value"
                                onClick={() => openValue(undefined, r.v)}
                              />
                            )}
                            <UiButton
                              icon="pencil"
                              text
                              severity="secondary"
                              ariaLabel="Edit value"
                              onClick={() => openValue(r.v)}
                            />
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </section>
          )}

          <section className="surface-card">
            <div className="section-head">
              <h3 className="card-title">Account combinations</h3>
            </div>
            <p className="text-muted">
              An account can be edited or deleted until a transaction or setup uses it; after that it can only be disabled.
            </p>
            <div className="toolbar">
              <span className="search-field">
                <UiIcon name="search" />
                <input
                  className="ui-input"
                  type="search"
                  placeholder="Search accounts"
                  aria-label="Search accounts"
                  value={comboQuery}
                  onChange={e => {
                    const q = e.target.value;
                    setComboQuery(q);
                    loadCombos(coa, q);
                  }}
                />
              </span>
              <input
                className="ui-input min-w-72"
                placeholder="New account, e.g. 01.100.11010.000.0000.00"
                aria-label="New account code"
                value={newCode}
                onChange={e => setNewCode(e.target.value)}
                onKeyUp={e => {
                  if (e.key === 'Enter') createCombo();
                }}
              />
              <UiButton label="Create" onClick={createCombo} />
            </div>
            {comboError && (
              <p className="error" role="alert">
                {comboError}
              </p>
            )}
            <div className="ui-table-wrap">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Account</th>
                    <th>Type</th>
                    <th>Posting</th>
                    <th>Budgeting</th>
                    <th>Enabled</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {combos.length === 0 ? (
                    <tr>
                      <td colSpan={6}>
                        <EmptyState title="No combinations found" message="Search again or create an account above." />
                      </td>
                    </tr>
                  ) : (
                    combos.map(x => (
                      <tr key={x.id}>
                        <td>{x.code}</td>
                        <td>{humanize(x.accountType)}</td>
                        <td>
                          <UiCheckbox
                            binary
                            checked={x.allowPosting}
                            onChange={v => saveCombo(x, { allowPosting: v })}
                            ariaLabel={`Allow posting ${x.code}`}
                          />
                        </td>
                        <td>
                          <UiCheckbox
                            binary
                            checked={x.allowBudgeting}
                            onChange={v => saveCombo(x, { allowBudgeting: v })}
                            ariaLabel={`Allow budgeting ${x.code}`}
                          />
                        </td>
                        <td>
                          <UiCheckbox
                            binary
                            checked={x.isEnabled}
                            onChange={v => saveCombo(x, { isEnabled: v })}
                            ariaLabel={`Enabled ${x.code}`}
                          />
                        </td>
                        <td className="actions" style={{ whiteSpace: 'nowrap' }}>
                          <UiButton
                            icon="pencil"
                            text
                            severity="secondary"
                            ariaLabel={`Edit ${x.code}`}
                            onClick={() => openCode(x)}
                          />
                          <UiButton
                            icon="trash"
                            text
                            severity="danger"
                            ariaLabel={`Delete ${x.code}`}
                            onClick={() => ask('delete', x)}
                          />
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </section>
        </>
      )}

      <UiDialog
        header={coaStandard ? 'Create standard 6-segment COA' : coaEditing ? 'Edit chart' : 'New chart'}
        visible={coaDialog}
        onVisibleChange={setCoaDialog}
        width="min(460px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setCoaDialog(false)} />
            <UiButton label="Save" onClick={saveCoa} />
          </>
        }
      >
        <form className="form-grid cols-1" onSubmit={saveCoa}>
          <div className="field">
            <label htmlFor="cCode">
              Code<span className="req">*</span>
            </label>
            <input
              className="ui-input"
              id="cCode"
              name="cCode"
              value={coaForm.code}
              onChange={e => setCoaForm(f => ({ ...f, code: e.target.value }))}
              readOnly={!!coaEditing}
            />
          </div>
          <div className="field">
            <label htmlFor="cName">
              Name<span className="req">*</span>
            </label>
            <input
              className="ui-input"
              id="cName"
              name="cName"
              value={coaForm.name}
              onChange={e => setCoaForm(f => ({ ...f, name: e.target.value }))}
            />
          </div>
          <div className="field">
            <label htmlFor="cDelim">Delimiter</label>
            <input
              className="ui-input"
              id="cDelim"
              name="cDelim"
              maxLength={1}
              value={coaForm.delimiter}
              onChange={e => setCoaForm(f => ({ ...f, delimiter: e.target.value }))}
              readOnly={coaStandard || !!coaEditing?.isFrozen}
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
        header={segEditing ? 'Edit segment' : 'Add segment'}
        visible={segDialog}
        onVisibleChange={setSegDialog}
        width="min(460px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setSegDialog(false)} />
            <UiButton label="Save" onClick={saveSeg} />
          </>
        }
      >
        <form className="form-grid cols-1" onSubmit={saveSeg}>
          <div className="field">
            <label htmlFor="sCode">
              Code<span className="req">*</span>
            </label>
            <input
              className="ui-input"
              id="sCode"
              name="sCode"
              value={segForm.code}
              onChange={e => setSegForm(f => ({ ...f, code: e.target.value }))}
            />
          </div>
          <div className="field">
            <label htmlFor="sName">
              Name<span className="req">*</span>
            </label>
            <input
              className="ui-input"
              id="sName"
              name="sName"
              value={segForm.name}
              onChange={e => setSegForm(f => ({ ...f, name: e.target.value }))}
            />
          </div>
          <div className="field">
            <label htmlFor="sQual">Qualifier</label>
            <UiSelect
              inputId="sQual"
              options={QUALIFIERS}
              optionLabel="label"
              optionValue="value"
              value={segForm.qualifier}
              onChange={v => setSegForm(f => ({ ...f, qualifier: v }))}
            />
          </div>
          <div className="field">
            <label htmlFor="sLen">Max length</label>
            <UiNumber
              inputId="sLen"
              value={segForm.maxLength}
              onChange={v => setSegForm(f => ({ ...f, maxLength: v }))}
              useGrouping={false}
              min={1}
              max={30}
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
        header={`Edit account ${codeEditing?.code ?? ''}`}
        visible={codeDialog}
        onVisibleChange={setCodeDialog}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setCodeDialog(false)} />
            <UiButton label="Save" onClick={saveCode} />
          </>
        }
      >
        <form className="form-grid cols-1" onSubmit={saveCode}>
          <div className="field">
            <label htmlFor="ccCode">
              Account code<span className="req">*</span>
            </label>
            <input
              className="ui-input"
              id="ccCode"
              name="ccCode"
              value={codeForm}
              onChange={e => setCodeForm(e.target.value)}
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
        header={(confirmAct?.kind === 'freeze' ? 'Freeze chart ' : 'Delete account ') + (confirmAct?.label ?? '')}
        visible={confirmOpen}
        onVisibleChange={setConfirmOpen}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setConfirmOpen(false)} />
            <UiButton
              label={confirmAct?.kind === 'freeze' ? 'Freeze' : 'Delete'}
              severity={confirmAct?.kind === 'freeze' ? 'primary' : 'danger'}
              onClick={confirmed}
            />
          </>
        }
      >
        <p className="mt-0">
          {confirmAct?.kind === 'freeze'
            ? 'After freezing, segments and the delimiter can never be changed again. Values and accounts can still be added.'
            : 'The account is removed for good. This only works while nothing uses it.'}
        </p>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </UiDialog>

      <UiDialog
        header={valEditing ? 'Edit value' : 'Add value'}
        visible={valDialog}
        onVisibleChange={setValDialog}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setValDialog(false)} />
            <UiButton label="Save" onClick={saveValue} />
          </>
        }
      >
        <form className="form-grid cols-1" onSubmit={saveValue}>
          <div className="field">
            <label htmlFor="vValue">
              Value<span className="req">*</span>
            </label>
            <input
              className="ui-input"
              id="vValue"
              name="vValue"
              value={valForm.value}
              onChange={e => setValForm(f => ({ ...f, value: e.target.value }))}
              readOnly={!!valEditing}
            />
          </div>
          <div className="field">
            <label htmlFor="vDesc">
              Description<span className="req">*</span>
            </label>
            <input
              className="ui-input"
              id="vDesc"
              name="vDesc"
              value={valForm.description}
              onChange={e => setValForm(f => ({ ...f, description: e.target.value }))}
            />
          </div>
          <div className="field">
            <label htmlFor="vParent">Parent (summary)</label>
            <UiSelect
              inputId="vParent"
              options={summaryOptions}
              optionLabel="label"
              optionValue="value"
              value={valForm.parentId}
              onChange={v => setValForm(f => ({ ...f, parentId: v }))}
              showClear
              filter
              placeholder="None (top level)"
            />
          </div>
          <div className="field check">
            <UiCheckbox
              inputId="vSum"
              binary
              checked={valForm.isSummary}
              onChange={v => setValForm(f => ({ ...f, isSummary: v }))}
            />
            <label htmlFor="vSum">Summary value</label>
          </div>
          {segment?.qualifier === 'NaturalAccount' && (
            <div className="field">
              <label htmlFor="vType">Account type{valForm.isSummary ? '' : ' *'}</label>
              <UiSelect
                inputId="vType"
                options={TYPES}
                optionLabel="label"
                optionValue="value"
                value={valForm.accountType}
                onChange={v => setValForm(f => ({ ...f, accountType: v }))}
                showClear
              />
            </div>
          )}
          <div className="field check">
            <UiCheckbox
              inputId="vBud"
              binary
              checked={valForm.allowBudgeting}
              onChange={v => setValForm(f => ({ ...f, allowBudgeting: v }))}
            />
            <label htmlFor="vBud">Allow budgeting</label>
          </div>
          <div className="field check">
            <UiCheckbox
              inputId="vAct"
              binary
              checked={valForm.isActive}
              onChange={v => setValForm(f => ({ ...f, isActive: v }))}
            />
            <label htmlFor="vAct">Active</label>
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
