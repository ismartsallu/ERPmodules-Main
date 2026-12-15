import { useCallback, useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { useInvContext } from '@/features/inventory/transactions/inv-context';
import { ConfirmDialog, ItemPicker } from '@/features/inventory/transactions/parts';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, StatCard, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTab, UiTableWrap, UiTabs, UiTag, fmtNumber, label as fmtLabel, useToast } from '@/components/ui';
import { physicalSeverity } from './physical-list';

const tagSeverity = s => (s === 'Counted' || s === 'Approved' ? 'success' : s === 'Void' || s === 'Rejected' ? 'danger' : s === 'Pending' ? 'warn' : 'secondary');
const SORTS = [
  { label: 'Item', value: 'item' },
  { label: 'Sub-inventory', value: 'subinventory' },
  { label: 'Locator', value: 'locator' },
];
const TAG_STATUSES = ['Pending', 'Counted', 'Void'];

/** Physical inventory workbench: setup + tag generation, count entry, approvals, summary / post / cancel. */
export function PhysicalDetail() {
  const { id: routeId } = useParams();
  const id = Number(routeId ?? 0);
  const toast = useToast();
  const auth = useAuth();
  const ctx = useInvContext();

  const [tab, setTab] = useState('setup');
  const [d, setD] = useState(null);
  const [s, setS] = useState(null);
  const [tags, setTags] = useState([]);
  const [subs, setSubs] = useState([]);
  const [uoms, setUoms] = useState([]);
  const [locators, setLocators] = useState([]);
  const [entries, setEntries] = useState({});
  const [comments, setComments] = useState({});
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [blankOpen, setBlankOpen] = useState(false);
  const [confirm, setConfirm] = useState({ act: 'cancel', header: '', message: '', label: '' });

  const [description, setDescription] = useState('');
  const [pct, setPct] = useState(null);
  const [value, setValue] = useState(null);
  const [g, setG] = useState({
    snapshotDate: null,
    minQuantity: null,
    minUnitValue: null,
    categoryId: null,
    subInventoryId: null,
    samplePct: null,
    sampleCount: null,
    sortBy: 'item',
  });
  const [fStatus, setFStatus] = useState(null);
  const [fSub, setFSub] = useState(null);
  const [fQ, setFQ] = useState('');
  const [scan, setScan] = useState('');
  const [scanQty, setScanQty] = useState(null);
  const [blank, setBlank] = useState({ item: null, sub: null, loc: null, lot: '', serial: '' });

  const canSetup = auth.can('INV.PHYSICAL');
  const canCount = auth.can('INV.PHYSICAL_COUNT');
  const canApprove = auth.can('INV.PHYSICAL_APPROVE');
  const pendingApprovals = tags.filter(t => t.approvalStatus === 'Pending');
  const entered = Object.values(entries).some(e => e.qty !== null);

  const fail = useCallback((summary, e) => toast.add({ severity: 'error', summary, detail: errorText(e) }), [toast]);

  const entry = t => entries[t.id] ?? { qty: t.countQuantity, uom: null, type: null };
  const setEntry = (t, p) => setEntries(prev => ({ ...prev, [t.id]: { ...entry(t), ...p } }));

  const loadTags = useCallback(
    async (st = fStatus, subId = fSub, query = fQ) => {
      const params = {};
      if (st) params.status = st;
      if (subId) params.subInventoryId = String(subId);
      if (query.trim()) params.q = query.trim();
      setLoading(true);
      try {
        setTags(await http.get(`/api/inv/physical/${id}/tags`, { params }));
        setEntries({});
      } catch (e) {
        setTags([]);
        fail('Could not load tags', e);
      } finally {
        setLoading(false);
      }
    },
    [id, fStatus, fSub, fQ, fail],
  );

  const reload = useCallback(async () => {
    try {
      const detail = await http.get(`/api/inv/physical/${id}`);
      setD(detail);
      breadcrumbService.setDetail(detail.number);
      setDescription(detail.description);
      setPct(detail.approvalTolerancePct);
      setValue(detail.approvalToleranceValue);
      const subList = await ctx.subInventories(detail.orgId);
      setSubs(subList.filter(x => x.quantityTracked && (detail.allSubInventories || detail.subInventoryIds.includes(x.id))));
      setS(await http.get(`/api/inv/physical/${id}/summary`));
      if (detail.status !== 'Draft') setTab(prev => (prev === 'setup' ? 'tags' : prev));
      await loadTags();
    } catch (e) {
      fail('Could not load physical inventory', e);
    }
  }, [id, ctx, loadTags, fail]);

  useEffect(() => {
    reload();
    ctx.uoms().then(setUoms).catch(() => {});
  }, [ctx, reload]);

  const act = async (label, fn, ok) => {
    setBusy(true);
    try {
      const r = await fn();
      if (ok) toast.add({ severity: 'success', summary: ok(r) });
      await reload();
      return r;
    } catch (e) {
      fail(label, e);
      return null;
    } finally {
      setBusy(false);
    }
  };

  const saveDefinition = () =>
    act(
      'Could not save',
      () =>
        http.put(`/api/inv/physical/${id}`, {
          orgId: d.orgId,
          description: description.trim() || null,
          allSubInventories: d.allSubInventories,
          subInventoryIds: d.allSubInventories ? null : d.subInventoryIds,
          freezeTransactions: d.freezeTransactions,
          approvalTolerancePct: pct,
          approvalToleranceValue: value,
        }),
      () => 'Definition saved',
    );

  const generate = async () => {
    const r = await act(
      'Could not generate tags',
      () => http.post(`/api/inv/physical/${id}/generate`, { ...g, snapshotDate: g.snapshotDate || null }),
      res => `${res.tags} tags generated`,
    );
    if (r) setTab('tags');
  };

  const saveOne = t => {
    const e = entry(t);
    return act('Could not save count', () => http.put(`/api/inv/physical/${id}/tags/${t.id}/count`, { quantity: e.qty, uomId: e.uom, adjustmentType: e.type }), () => `Counted ${t.tagNumber}`);
  };

  const saveAll = () => {
    const lines = tags
      .filter(t => entries[t.id]?.qty != null)
      .map(t => ({ tagId: t.id, quantity: entries[t.id].qty, uomId: entries[t.id].uom, adjustmentType: entries[t.id].type }));
    return act('Could not save counts', () => http.post(`/api/inv/physical/${id}/count-bulk`, { lines }), r => `${r.counted} counts saved`);
  };

  const scanCount = async () => {
    if (!scan.trim() || scanQty === null) return;
    const r = await act('Could not count', () => http.post(`/api/inv/physical/${id}/count-by-code`, { code: scan.trim(), quantity: scanQty }), res => `Counted ${res.tagNumber}`);
    if (r) {
      setScan('');
      setScanQty(null);
    }
  };

  const voidTag = t => act('Could not void', () => http.post(`/api/inv/physical/${id}/tags/${t.id}/void`, {}), () => `Voided ${t.tagNumber}`);

  const approve = (t, ok) =>
    act('Could not record decision', () => http.post(`/api/inv/physical/${id}/tags/${t.id}/approve`, { approve: ok, comment: comments[t.id] || null }), () =>
      ok ? `Approved ${t.tagNumber}` : `Rejected ${t.tagNumber}`,
    );

  const openBlank = () => {
    setBlank({ item: null, sub: null, loc: null, lot: '', serial: '' });
    setLocators([]);
    setBlankOpen(true);
  };

  const pickSub = async sid => {
    setBlank(b => ({ ...b, sub: sid, loc: null }));
    setLocators(sid ? (await ctx.locators(sid)).filter(l => l.isActive) : []);
  };

  const addBlank = async () => {
    await act(
      'Could not add tag',
      () =>
        http.post(`/api/inv/physical/${id}/blank-tags`, {
          itemId: blank.item.id,
          subInventoryId: blank.sub,
          locatorId: blank.loc,
          lotNumber: blank.lot.trim() || null,
          serialNumber: blank.serial.trim() || null,
        }),
      () => 'Blank tag added',
    );
    setBlankOpen(false);
  };

  const ask = action => {
    setConfirm(
      action === 'post'
        ? { act: action, header: 'Post adjustments', message: 'Post the inventory adjustments and complete this physical inventory? This releases the freeze.', label: 'Post' }
        : { act: action, header: 'Cancel physical inventory', message: 'Cancel this physical inventory? Nothing is adjusted and the freeze is released.', label: 'Cancel physical inventory' },
    );
    setConfirmOpen(true);
  };

  const runConfirm = async action => {
    await act(action === 'post' ? 'Could not post' : 'Could not cancel', () => http.post(`/api/inv/physical/${id}/${action}`, {}), r =>
      action === 'post' ? `${r.adjustments} adjustments posted` : 'Cancelled',
    );
    setConfirmOpen(false);
  };

  return (
    <>
      <style>{`
        .pd-cell-count { display: flex; gap: .35rem; align-items: center; min-width: 17rem; }
        .pd-cell-count .ui-number { width: 7rem; }
        .pd-cell-count .ui-select { width: 6rem; }
        .pd-muted { color: var(--ui-text-muted); font-size: .78rem; }
      `}</style>
      <PageHeader title={`Physical inventory ${d?.number ?? ''}`} subtitle={d?.description ?? ''}>
        {d && <UiTag value={d.status} severity={physicalSeverity(d.status)} />}
      </PageHeader>

      {d && (
        <UiTabs value={tab} onValueChange={setTab}>
          <UiTab value="setup" label="Setup" icon="cog">
            <div className="surface-card">
              <h3 className="card-title">Definition</h3>
              <div className="form-grid cols-3">
                <div className="field">
                  <label htmlFor="pd-desc">Description</label>
                  <input id="pd-desc" className="ui-input" value={description} onChange={e => setDescription(e.target.value)} maxLength={240} disabled={d.status !== 'Draft'} />
                </div>
                <div className="field">
                  <label htmlFor="pd-pct">Approval tolerance %</label>
                  <UiNumber inputId="pd-pct" value={pct} onChange={setPct} min={0} maxFractionDigits={2} disabled={d.status !== 'Draft'} ariaLabel="Approval tolerance percent" />
                </div>
                <div className="field">
                  <label htmlFor="pd-val">Approval tolerance value</label>
                  <UiNumber inputId="pd-val" value={value} onChange={setValue} min={0} maxFractionDigits={2} disabled={d.status !== 'Draft'} ariaLabel="Approval tolerance value" />
                </div>
              </div>
              <p className="pd-muted">
                {d.allSubInventories ? 'All sub-inventories' : `${d.subInventoryIds.length} selected sub-inventories`} · transactions{' '}
                {d.freezeTransactions ? 'are frozen while counting' : 'are not frozen'}
                {d.snapshotDate ? ` · snapshot ${d.snapshotDate}` : ''}
              </p>
              {d.status === 'Draft' && canSetup && (
                <div className="form-actions">
                  <UiButton label="Save definition" icon="save" loading={busy} onClick={saveDefinition} />
                </div>
              )}
            </div>
            {(d.status === 'Draft' || d.status === 'Frozen') && canSetup && (
              <div className="surface-card">
                <h3 className="card-title">{d.status === 'Draft' ? 'Freeze and generate tags' : 'Regenerate tags'}</h3>
                <p className="pd-muted">Takes a fresh on-hand snapshot. Regenerating replaces every tag and is only possible while nothing has been counted.</p>
                <div className="form-grid cols-4">
                  <div className="field">
                    <label htmlFor="g-date">Snapshot date</label>
                    <input id="g-date" className="ui-input" type="date" value={g.snapshotDate ?? ''} onChange={e => setG(prev => ({ ...prev, snapshotDate: e.target.value || null }))} />
                  </div>
                  <div className="field">
                    <label htmlFor="g-minq">Min quantity</label>
                    <UiNumber inputId="g-minq" value={g.minQuantity} onChange={v => setG(prev => ({ ...prev, minQuantity: v }))} min={0} maxFractionDigits={4} ariaLabel="Minimum quantity" />
                  </div>
                  <div className="field">
                    <label htmlFor="g-minv">Min unit value</label>
                    <UiNumber inputId="g-minv" value={g.minUnitValue} onChange={v => setG(prev => ({ ...prev, minUnitValue: v }))} min={0} maxFractionDigits={2} ariaLabel="Minimum unit value" />
                  </div>
                  <div className="field">
                    <label htmlFor="g-cat">Category id</label>
                    <UiNumber inputId="g-cat" value={g.categoryId} onChange={v => setG(prev => ({ ...prev, categoryId: v }))} min={1} maxFractionDigits={0} useGrouping={false} ariaLabel="Category id" />
                  </div>
                  <div className="field">
                    <label htmlFor="g-sub">Sub-inventory</label>
                    <UiSelect inputId="g-sub" options={subs} optionLabel="code" optionValue="id" value={g.subInventoryId} onChange={v => setG(prev => ({ ...prev, subInventoryId: v }))} showClear placeholder="All" ariaLabel="Sub-inventory" />
                  </div>
                  <div className="field">
                    <label htmlFor="g-pct">Random sample %</label>
                    <UiNumber inputId="g-pct" value={g.samplePct} onChange={v => setG(prev => ({ ...prev, samplePct: v }))} min={0} max={100} maxFractionDigits={2} ariaLabel="Random sample percent" />
                  </div>
                  <div className="field">
                    <label htmlFor="g-n">Or random N items</label>
                    <UiNumber inputId="g-n" value={g.sampleCount} onChange={v => setG(prev => ({ ...prev, sampleCount: v }))} min={1} maxFractionDigits={0} ariaLabel="Random item count" />
                  </div>
                  <div className="field">
                    <label htmlFor="g-sort">Sort tags by</label>
                    <UiSelect inputId="g-sort" options={SORTS} optionLabel="label" optionValue="value" value={g.sortBy} onChange={v => setG(prev => ({ ...prev, sortBy: v }))} ariaLabel="Sort tags by" />
                  </div>
                </div>
                <div className="form-actions">
                  <UiButton label={d.status === 'Draft' ? 'Freeze and generate tags' : 'Regenerate tags'} icon="tags" loading={busy} onClick={generate} />
                </div>
              </div>
            )}
          </UiTab>

          <UiTab value="tags" label="Tags" icon="list">
            <section className="toolbar" aria-label="Tag filters">
              <div className="field">
                <label htmlFor="tg-status">Status</label>
                <UiSelect
                  inputId="tg-status"
                  options={TAG_STATUSES}
                  value={fStatus}
                  onChange={v => {
                    setFStatus(v);
                    loadTags(v, fSub, fQ);
                  }}
                  showClear
                  placeholder="Any status"
                  ariaLabel="Tag status"
                />
              </div>
              <div className="field">
                <label htmlFor="tg-sub">Sub-inventory</label>
                <UiSelect
                  inputId="tg-sub"
                  options={subs}
                  optionLabel="code"
                  optionValue="id"
                  value={fSub}
                  onChange={v => {
                    setFSub(v);
                    loadTags(fStatus, v, fQ);
                  }}
                  showClear
                  placeholder="Any sub-inventory"
                  ariaLabel="Sub-inventory filter"
                />
              </div>
              <div className="field">
                <label htmlFor="tg-q">Search</label>
                <input id="tg-q" className="ui-input" value={fQ} onChange={e => setFQ(e.target.value)} onKeyDown={e => e.key === 'Enter' && loadTags()} placeholder="Tag, item code or description" aria-label="Search tags" />
              </div>
              <UiButton icon="search" label="Search" severity="secondary" outlined onClick={() => loadTags()} />
              {d.status === 'Frozen' && canSetup && <UiButton icon="plus" label="Blank tag" severity="secondary" outlined onClick={openBlank} />}
              {d.status === 'Frozen' && canCount && <UiButton icon="check" label="Save all entered" loading={busy} disabled={!entered} onClick={saveAll} />}
            </section>
            {d.status === 'Frozen' && canCount && (
              <div className="toolbar">
                <div className="field">
                  <label htmlFor="tg-scan">Scan</label>
                  <input id="tg-scan" className="ui-input" value={scan} onChange={e => setScan(e.target.value)} onKeyDown={e => e.key === 'Enter' && scanCount()} placeholder="Scan tag number or item barcode" aria-label="Tag number or barcode" />
                </div>
                <div className="field">
                  <label htmlFor="tg-qty">Quantity</label>
                  <UiNumber inputId="tg-qty" value={scanQty} onChange={setScanQty} min={0} maxFractionDigits={4} ariaLabel="Scanned quantity" placeholder="Quantity" />
                </div>
                <UiButton label="Count" icon="barcode" outlined severity="secondary" onClick={scanCount} />
              </div>
            )}
            <UiTableWrap loading={loading}>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Tag</th>
                    <th>Item</th>
                    <th>Location</th>
                    <th>Lot / serial</th>
                    <th className="num">System</th>
                    <th>Count</th>
                    <th className="num">Variance</th>
                    <th>Type</th>
                    <th>Approval</th>
                    <th>Status</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {tags.map(t => (
                    <tr key={t.id}>
                      <td>
                        <b>{t.tagNumber}</b>
                        {t.isBlank && <div className="pd-muted">blank</div>}
                      </td>
                      <td>
                        {t.itemCode}
                        <div className="pd-muted">{t.itemDescription}</div>
                      </td>
                      <td>
                        {t.subInventory}
                        {t.locator ? ' / ' + t.locator : ''}
                      </td>
                      <td>
                        {t.lotNumber}
                        {t.serialNumber ? ' ' + t.serialNumber : ''}
                      </td>
                      <td className="num">
                        {fmtNumber(t.systemQuantity, '1.0-4')} {t.uom}
                      </td>
                      <td>
                        {d.status === 'Frozen' && canCount && t.status !== 'Void' ? (
                          <div className="pd-cell-count">
                            <UiNumber value={entry(t).qty} onChange={v => setEntry(t, { qty: v })} min={0} maxFractionDigits={4} ariaLabel={'Count for ' + t.tagNumber} />
                            <UiSelect options={uoms} optionLabel="code" optionValue="id" value={entry(t).uom} onChange={v => setEntry(t, { uom: v })} showClear placeholder={t.uom} ariaLabel={'Unit for ' + t.tagNumber} />
                            <UiButton icon="check" text ariaLabel={'Save count for ' + t.tagNumber} disabled={entry(t).qty === null} onClick={() => saveOne(t)} />
                          </div>
                        ) : t.countQuantity === null ? (
                          ''
                        ) : (
                          fmtNumber(t.countQuantity, '1.0-4')
                        )}
                      </td>
                      <td className="num">
                        {t.variance !== null && (
                          <>
                            {fmtNumber(t.variance, '1.0-4')}
                            <div className="pd-muted">{fmtNumber(t.varianceValue, '1.2-2')}</div>
                          </>
                        )}
                      </td>
                      <td>{t.adjustmentType !== 'None' && fmtLabel(t.adjustmentType)}</td>
                      <td>{t.approvalStatus !== 'NotRequired' && <UiTag value={t.approvalStatus} severity={tagSeverity(t.approvalStatus)} />}</td>
                      <td><UiTag value={t.status} severity={tagSeverity(t.status)} /></td>
                      <td className="actions">
                        {d.status === 'Frozen' && canCount && t.status !== 'Void' && (
                          <UiButton icon="ban" text severity="danger" ariaLabel={'Void tag ' + t.tagNumber} onClick={() => voidTag(t)} />
                        )}
                      </td>
                    </tr>
                  ))}
                  {!tags.length && (
                    <tr>
                      <td colSpan={11} className="pd-muted">
                        No tags. Generate tags on the Setup tab.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>

          <UiTab value="approvals" label="Approvals" icon="check-circle">
            <UiTableWrap loading={loading}>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Tag</th>
                    <th>Item</th>
                    <th className="num">System</th>
                    <th className="num">Count</th>
                    <th className="num">Variance</th>
                    <th className="num">Value</th>
                    <th>Comment</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {pendingApprovals.map(t => (
                    <tr key={t.id}>
                      <td><b>{t.tagNumber}</b></td>
                      <td>
                        {t.itemCode}
                        <div className="pd-muted">{t.subInventory}</div>
                      </td>
                      <td className="num">{fmtNumber(t.systemQuantity, '1.0-4')}</td>
                      <td className="num">{fmtNumber(t.countQuantity, '1.0-4')}</td>
                      <td className="num">{fmtNumber(t.variance, '1.0-4')}</td>
                      <td className="num">{fmtNumber(t.varianceValue, '1.2-2')}</td>
                      <td>
                        <input
                          className="ui-input"
                          value={comments[t.id] ?? ''}
                          onChange={e => setComments(c => ({ ...c, [t.id]: e.target.value }))}
                          maxLength={500}
                          aria-label={'Comment for ' + t.tagNumber}
                        />
                      </td>
                      <td className="actions">
                        {canApprove && (
                          <>
                            <UiButton label="Approve" size="small" severity="success" onClick={() => approve(t, true)} />
                            <UiButton label="Reject" size="small" severity="danger" outlined onClick={() => approve(t, false)} />
                          </>
                        )}
                      </td>
                    </tr>
                  ))}
                  {!pendingApprovals.length && (
                    <tr>
                      <td colSpan={8} className="pd-muted">
                        Nothing is waiting for approval.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
            <p className="pd-muted">You cannot approve a count you entered yourself. A rejection needs a comment and posts nothing for that tag.</p>
          </UiTab>

          <UiTab value="summary" label="Summary" icon="chart-bar">
            {s && (
              <>
                <div className="kpis">
                  <StatCard label="Complete" value={`${s.percentComplete} %`} hint={`${s.counted} of ${s.total} tags counted`} icon="check-circle" />
                  <StatCard label="Awaiting approval" value={s.pendingApproval} icon="clock" />
                  <StatCard label="Shortage value" value={fmtNumber(s.shortageValue, '1.2-2')} icon="arrow-down" />
                  <StatCard label="Excess value" value={fmtNumber(s.excessValue, '1.2-2')} icon="arrow-up" />
                  <StatCard label="Net variance value" value={fmtNumber(s.netVarianceValue, '1.2-2')} icon="chart-bar" />
                </div>
                <UiTableWrap>
                  <table className="ui-table">
                    <thead>
                      <tr>
                        <th>Sub-inventory</th>
                        <th className="num">Tags</th>
                        <th className="num">Counted</th>
                        <th className="num">Pending</th>
                        <th className="num">Void</th>
                        <th className="num">% complete</th>
                        <th className="num">Shortage</th>
                        <th className="num">Excess</th>
                      </tr>
                    </thead>
                    <tbody>
                      {s.rows.map(r => (
                        <tr key={r.subInventoryId}>
                          <td>{r.subInventory}</td>
                          <td className="num">{r.total}</td>
                          <td className="num">{r.counted}</td>
                          <td className="num">{r.pending}</td>
                          <td className="num">{r.void}</td>
                          <td className="num">{r.percentComplete}</td>
                          <td className="num">{fmtNumber(r.shortageValue, '1.2-2')}</td>
                          <td className="num">{fmtNumber(r.excessValue, '1.2-2')}</td>
                        </tr>
                      ))}
                      {!s.rows.length && (
                        <tr>
                          <td colSpan={8} className="pd-muted">
                            No tags yet.
                          </td>
                        </tr>
                      )}
                    </tbody>
                  </table>
                </UiTableWrap>
              </>
            )}
            {d.status === 'Frozen' && canSetup ? (
              <>
                <UiMessage severity="info">
                  Posting needs every tag counted or voided and nothing waiting for approval. Adjustments are dated {d.snapshotDate}; that inventory period
                  must be open.
                </UiMessage>
                <div className="flex flex-wrap gap-2 mt-4">
                  <UiButton label="Post adjustments" icon="check" severity="success" loading={busy} onClick={() => ask('post')} />
                  <UiButton label="Cancel physical inventory" icon="ban" severity="danger" outlined onClick={() => ask('cancel')} />
                </div>
              </>
            ) : (
              d.status === 'Draft' &&
              canSetup && (
                <div className="flex flex-wrap gap-2 mt-4">
                  <UiButton label="Cancel physical inventory" icon="ban" severity="danger" outlined onClick={() => ask('cancel')} />
                </div>
              )
            )}
          </UiTab>
        </UiTabs>
      )}

      <UiDialog
        header="Add blank tag"
        visible={blankOpen}
        onVisibleChange={setBlankOpen}
        width="min(520px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setBlankOpen(false)} />
            <UiButton label="Add tag" loading={busy} disabled={!blank.item || !blank.sub} onClick={addBlank} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="bt-item">Item</label>
            <ItemPicker inputId="bt-item" value={blank.item} onChange={v => setBlank(b => ({ ...b, item: v }))} orgId={d?.orgId ?? null} />
          </div>
          <div className="field">
            <label htmlFor="bt-sub">Sub-inventory</label>
            <UiSelect inputId="bt-sub" options={subs} optionLabel="code" optionValue="id" value={blank.sub} onChange={pickSub} ariaLabel="Sub-inventory" />
          </div>
          {locators.length > 0 && (
            <div className="field">
              <label htmlFor="bt-loc">Locator</label>
              <UiSelect inputId="bt-loc" options={locators} optionLabel="code" optionValue="id" value={blank.loc} onChange={v => setBlank(b => ({ ...b, loc: v }))} showClear ariaLabel="Locator" />
            </div>
          )}
          <div className="field">
            <label htmlFor="bt-lot">Lot (lot-controlled items)</label>
            <input id="bt-lot" className="ui-input" value={blank.lot} onChange={e => setBlank(b => ({ ...b, lot: e.target.value }))} maxLength={80} />
          </div>
          <div className="field">
            <label htmlFor="bt-ser">Serial (serial-controlled items)</label>
            <input id="bt-ser" className="ui-input" value={blank.serial} onChange={e => setBlank(b => ({ ...b, serial: e.target.value }))} maxLength={80} />
          </div>
        </div>
      </UiDialog>

      <ConfirmDialog
        header={confirm.header}
        message={confirm.message}
        confirmLabel={confirm.label}
        severity={confirm.act === 'cancel' ? 'danger' : 'primary'}
        visible={confirmOpen}
        onVisibleChange={setConfirmOpen}
        busy={busy}
        onConfirmed={() => runConfirm(confirm.act)}
      />
    </>
  );
}
