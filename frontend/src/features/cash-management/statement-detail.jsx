import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { JournalRef } from '@/features/gl/journals/journal-ref';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiSelect, UiSpinner, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { balancePreview, lineStatusSeverity, problemDetail, statementStatusSeverity } from './cm-util';

const FILTER_OPTS = [
  { label: 'All lines', value: 'All' },
  { label: 'Unreconciled', value: 'Unreconciled' },
  { label: 'Reconciled', value: 'Reconciled' },
  { label: 'External', value: 'External' },
];

/** Reconciliation workbench: statement lines on the left, open payment candidates for the selected line on the right. */
export function StatementWorkbench() {
  const toast = useToast();
  const auth = useAuth();
  const { id: idParam } = useParams();
  const id = Number(idParam);

  const [d, setD] = useState(null);
  const [selected, setSelected] = useState(null);
  const [statusFilter, setStatusFilter] = useState('All');
  const [candidates, setCandidates] = useState([]);
  const [journalCandidates, setJournalCandidates] = useState([]);
  const [candLoading, setCandLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [autoResult, setAutoResult] = useState(null);
  const [extOpen, setExtOpen] = useState(false);
  const [glAccounts, setGlAccounts] = useState([]);
  const [extForm, setExtForm] = useState({ offsetAccountId: null, description: '' });
  const [extTouched, setExtTouched] = useState(false);

  const selectedIdRef = useRef(null);

  const visibleLines = useMemo(() => {
    if (!d) return [];
    return statusFilter === 'All' ? d.lines : d.lines.filter(l => l.status === statusFilter);
  }, [d, statusFilter]);

  const unreconciled = useMemo(() => d?.lines.filter(l => l.status === 'Unreconciled').length ?? 0, [d]);

  const balance = useMemo(
    () => (d ? balancePreview(d.openingBalance, d.closingBalance, d.lines.map(l => l.amount)) : null),
    [d],
  );

  const select = useCallback(
    async l => {
      selectedIdRef.current = l?.id ?? null;
      setSelected(l);
      setCandidates([]);
      setJournalCandidates([]);
      if (!l || l.status !== 'Unreconciled') return;
      setCandLoading(true);
      try {
        const params = { lineId: l.id };
        const [c, jc] = await Promise.all([
          http.get(`/api/cm/statements/${id}/candidates`, { params }),
          http.get(`/api/cm/statements/${id}/journal-candidates`, { params }),
        ]);
        if (selectedIdRef.current === l.id) {
          setCandidates(c);
          setJournalCandidates(jc);
        }
      } catch (e) {
        toast.add({ severity: 'error', summary: 'Could not load candidates', detail: errorText(e) });
      } finally {
        setCandLoading(false);
      }
    },
    [id, toast],
  );

  const load = useCallback(async () => {
    try {
      const stmt = await http.get(`/api/cm/statements/${id}`);
      setD(stmt);
      breadcrumbService.setDetail(stmt.statementNumber);
      // keep the selection on the refreshed line; drop it if the line is gone
      const curId = selectedIdRef.current;
      const fresh = curId ? stmt.lines.find(l => l.id === curId) : undefined;
      if (fresh) {
        await select(fresh);
      } else {
        selectedIdRef.current = null;
        setSelected(null);
        setCandidates([]);
        setJournalCandidates([]);
      }
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load statement', detail: errorText(e) });
    }
  }, [id, select, toast]);

  useEffect(() => {
    selectedIdRef.current = null;
    setSelected(null);
    load();
  }, [id, load]);

  /** Posts one line action, then reloads the statement. Returns true on success. */
  const act = async (url, body, ok) => {
    setBusy(true);
    let done = false;
    try {
      await http.post(url, body);
      toast.add({ severity: 'success', summary: ok });
      done = true;
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Action failed', detail: problemDetail(e) });
    } finally {
      setBusy(false);
    }
    return done;
  };

  const reconcile = c => {
    if (selected) act(`/api/cm/statement-lines/${selected.id}/reconcile`, { sourceType: 'AP_PAYMENT', sourceId: c.id }, 'Line reconciled');
  };

  const matchJournal = j => {
    if (selected) act(`/api/cm/statement-lines/${selected.id}/reconcile`, { sourceType: 'GL_JOURNAL', sourceId: j.id }, 'Line matched to journal');
  };

  const unreconcile = l => {
    act(`/api/cm/statement-lines/${l.id}/unreconcile`, null, 'Line unreconciled');
  };

  const openExternal = async () => {
    setExtForm({ offsetAccountId: null, description: selected?.description ?? '' });
    setExtTouched(false);
    setExtOpen(true);
    const le = d?.legalEntityId;
    if (!le) return;
    try {
      setGlAccounts(await http.get('/api/cm/accounts', { params: { legalEntityId: le } }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load GL accounts', detail: errorText(e) });
    }
  };

  const saveExternal = async e => {
    e?.preventDefault();
    if (!selected) return;
    if (extForm.offsetAccountId == null || !extForm.description.trim() || extForm.description.length > 240) {
      setExtTouched(true);
      return;
    }
    if (
      await act(
        `/api/cm/statement-lines/${selected.id}/external`,
        { offsetAccountId: extForm.offsetAccountId, description: extForm.description.trim() },
        'External item posted',
      )
    ) {
      setExtOpen(false);
    }
  };

  const autoReconcile = async () => {
    setBusy(true);
    try {
      const r = await http.post(`/api/cm/statements/${id}/auto-reconcile`, null);
      setAutoResult(r);
      toast.add({
        severity: 'success',
        summary: 'Auto-reconcile finished',
        detail: `Matched ${r.matched}, unmatched ${r.unmatched}`,
      });
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Auto-reconcile failed', detail: problemDetail(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="p-cm-statement-detail">
      <style>{`
        .p-cm-statement-detail .head { display: grid; grid-template-columns: repeat(auto-fit, minmax(9rem, 1fr)); gap: .6rem 1rem; margin: 0 0 .75rem; }
        .p-cm-statement-detail .head dt { color: var(--ui-text-muted); font-size: .8rem; }
        .p-cm-statement-detail .head dd { margin: 0; font-weight: 600; }
        .p-cm-statement-detail .bench { display: grid; grid-template-columns: minmax(0, 1.3fr) minmax(0, 1fr); gap: 1rem; align-items: start; }
        .p-cm-statement-detail .pane-head { display: flex; flex-wrap: wrap; gap: .5rem; align-items: center; justify-content: space-between; }
        .p-cm-statement-detail .pane-head .field { min-width: 11rem; }
        .p-cm-statement-detail .muted { font-size: .85rem; margin: .15rem 0 .5rem; }
        .p-cm-statement-detail tr.clickable { cursor: pointer; }
        .p-cm-statement-detail .spin { display: flex; justify-content: center; padding: 1rem; }
        @media (max-width: 900px) { .p-cm-statement-detail .bench { grid-template-columns: 1fr; } }
      `}</style>
      {d ? (
        <>
          <PageHeader title={`Statement ${d.statementNumber}`} subtitle={`${d.bankAccountName} - ${d.statementDate}`} />

          <section className="surface-card" aria-label="Statement summary">
            <dl className="head">
              <div>
                <dt>Opening</dt>
                <dd>
                  {fmtNumber(d.openingBalance, '1.2-2')} {d.currency}
                </dd>
              </div>
              <div>
                <dt>Closing</dt>
                <dd>
                  {fmtNumber(d.closingBalance, '1.2-2')} {d.currency}
                </dd>
              </div>
              <div>
                <dt>Lines</dt>
                <dd>{d.lines.length}</dd>
              </div>
              <div>
                <dt>Unreconciled</dt>
                <dd>{unreconciled}</dd>
              </div>
              <div>
                <dt>Status</dt>
                <dd>
                  <UiTag value={d.status} severity={statementStatusSeverity(d.status)} />
                </dd>
              </div>
              <div>
                <dt>Balance check</dt>
                <dd>
                  {balance && (
                    <UiTag
                      value={balance.balanced ? 'Balanced' : `Difference ${balance.difference.toFixed(2)}`}
                      severity={balance.balanced ? 'success' : 'danger'}
                    />
                  )}
                </dd>
              </div>
            </dl>
            {auth.can('CM.RECONCILE') && (
              <UiButton label="Auto-reconcile statement" icon="play" loading={busy} onClick={autoReconcile} />
            )}
            {autoResult && (
              <UiMessage severity="info">
                Auto-reconcile finished: matched {autoResult.matched}, unmatched {autoResult.unmatched}.
              </UiMessage>
            )}
          </section>

          <div className="bench">
            <section className="surface-card" aria-labelledby="wb-lines">
              <div className="pane-head">
                <h3 className="card-title" id="wb-lines">
                  Statement lines
                </h3>
                <div className="field">
                  <label htmlFor="wb-filter">Show</label>
                  <UiSelect
                    inputId="wb-filter"
                    options={FILTER_OPTS}
                    optionLabel="label"
                    optionValue="value"
                    value={statusFilter}
                    onChange={setStatusFilter}
                    ariaLabel="Filter lines by status"
                  />
                </div>
              </div>
              <UiTableWrap maxHeight="62vh">
                <table className="ui-table">
                  <thead>
                    <tr>
                      <th className="num">#</th>
                      <th>Date</th>
                      <th>Description</th>
                      <th className="num">Amount</th>
                      <th>Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {visibleLines.length === 0 ? (
                      <tr>
                        <td colSpan={5}>
                          <EmptyState title="No lines" message="No statement lines match this filter." />
                        </td>
                      </tr>
                    ) : (
                      visibleLines.map(l => (
                        <tr
                          key={l.id}
                          className={`clickable ${selected?.id === l.id ? 'selected' : ''}`.trim()}
                          aria-selected={selected?.id === l.id}
                          tabIndex={0}
                          onClick={() => select(l)}
                          onKeyDown={e => {
                            if (e.key === 'Enter') select(l);
                          }}
                        >
                          <td className="num">{l.lineNumber}</td>
                          <td>{l.transactionDate}</td>
                          <td>
                            {l.description ?? ''}
                            <div className="muted">{l.reference ?? ''}</div>
                          </td>
                          <td className="num">{fmtNumber(l.amount, '1.2-2')}</td>
                          <td>
                            <UiTag value={l.status} severity={lineStatusSeverity(l.status)} />
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </UiTableWrap>
            </section>

            <section className="surface-card" aria-labelledby="wb-cand">
              {selected ? (
                <>
                  <h3 className="card-title" id="wb-cand">
                    Line {selected.lineNumber}: {fmtNumber(selected.amount, '1.2-2')} on {selected.transactionDate}
                  </h3>
                  <p className="muted">
                    {selected.description ?? ''} {selected.reference ?? ''}
                  </p>

                  {selected.status === 'Unreconciled' ? (
                    <>
                      {candLoading ? (
                        <div className="spin">
                          <UiSpinner size="1.5rem" />
                        </div>
                      ) : (
                        <>
                          <h4 className="card-title">Payments</h4>
                          <UiTableWrap maxHeight="30vh">
                            <table className="ui-table">
                              <thead>
                                <tr>
                                  <th>Payment</th>
                                  <th>Date</th>
                                  <th className="num">Amount</th>
                                  <th>Cheque / method</th>
                                  <th className="num">Days apart</th>
                                  <th>Match</th>
                                  <th className="actions"></th>
                                </tr>
                              </thead>
                              <tbody>
                                {candidates.length === 0 ? (
                                  <tr>
                                    <td colSpan={7}>
                                      <EmptyState
                                        title="No candidates"
                                        message="No open payments match this line. Mark it external if it is a bank charge or interest."
                                      />
                                    </td>
                                  </tr>
                                ) : (
                                  candidates.map(c => (
                                    <tr key={c.id}>
                                      <td>
                                        <b>{c.number}</b>
                                      </td>
                                      <td>{c.paymentDate}</td>
                                      <td className="num">{fmtNumber(c.amount, '1.2-2')}</td>
                                      <td>
                                        {c.chequeNumber ?? ''} {c.method ?? ''}
                                      </td>
                                      <td className="num">{c.daysApart}</td>
                                      <td>{c.referenceMatch && <UiTag value="Reference" severity="success" />}</td>
                                      <td className="actions">
                                        {auth.can('CM.RECONCILE') && (
                                          <UiButton
                                            label="Reconcile"
                                            size="small"
                                            ariaLabel={`Reconcile with payment ${c.number}`}
                                            disabled={busy}
                                            onClick={() => reconcile(c)}
                                          />
                                        )}
                                      </td>
                                    </tr>
                                  ))
                                )}
                              </tbody>
                            </table>
                          </UiTableWrap>
                          <h4 className="card-title">GL journals</h4>
                          <UiTableWrap maxHeight="30vh">
                            <table className="ui-table">
                              <thead>
                                <tr>
                                  <th>Journal</th>
                                  <th>Date</th>
                                  <th>Description</th>
                                  <th className="num">Amount</th>
                                  <th className="num">Days apart</th>
                                  <th>Match</th>
                                  <th className="actions"></th>
                                </tr>
                              </thead>
                              <tbody>
                                {journalCandidates.length === 0 ? (
                                  <tr>
                                    <td colSpan={7}>
                                      <EmptyState
                                        title="No journals"
                                        message="No posted journal moved this amount on the bank's cash account within 7 days."
                                      />
                                    </td>
                                  </tr>
                                ) : (
                                  journalCandidates.map(j => (
                                    <tr key={j.id}>
                                      <td>
                                        <b>{j.number}</b>
                                        <div className="muted">{j.source}</div>
                                      </td>
                                      <td>{j.accountingDate}</td>
                                      <td>{j.description ?? ''}</td>
                                      <td className="num">{fmtNumber(j.amount, '1.2-2')}</td>
                                      <td className="num">{j.daysApart}</td>
                                      <td>{j.referenceMatch && <UiTag value="Reference" severity="success" />}</td>
                                      <td className="actions">
                                        {auth.can('CM.RECONCILE') && (
                                          <UiButton
                                            label="Match"
                                            size="small"
                                            ariaLabel={`Match with journal ${j.number}`}
                                            disabled={busy}
                                            onClick={() => matchJournal(j)}
                                          />
                                        )}
                                      </td>
                                    </tr>
                                  ))
                                )}
                              </tbody>
                            </table>
                          </UiTableWrap>
                        </>
                      )}
                      {auth.can('CM.RECONCILE') && (
                        <div className="actions-row">
                          <UiButton label="Mark external" icon="send" severity="secondary" outlined onClick={openExternal} />
                        </div>
                      )}
                    </>
                  ) : (
                    <>
                      <UiMessage severity={selected.status === 'External' ? 'info' : 'success'}>
                        This line is {selected.status === 'External' ? 'posted as an external item' : 'reconciled'}.{' '}
                        {selected.glJournalId && (
                          <>
                            Journal <JournalRef id={selected.glJournalId} />.{' '}
                          </>
                        )}
                        {selected.sourceType === 'GL_JOURNAL' && selected.sourceId && (
                          <>
                            Matched to GL journal <JournalRef id={selected.sourceId} />.
                          </>
                        )}
                      </UiMessage>
                      {auth.can('CM.RECONCILE') && (
                        <div className="actions-row">
                          <UiButton
                            label="Unreconcile"
                            icon="replay"
                            severity="secondary"
                            disabled={busy}
                            onClick={() => unreconcile(selected)}
                          />
                        </div>
                      )}
                    </>
                  )}
                </>
              ) : (
                <EmptyState title="Pick a line" message="Select a statement line to see the payments it could match." />
              )}
            </section>
          </div>

          <UiDialog
            header="Mark as external item"
            visible={extOpen}
            onVisibleChange={setExtOpen}
            width="min(520px, 95vw)"
            footer={
              <>
                <UiButton label="Cancel" severity="secondary" text onClick={() => setExtOpen(false)} />
                <UiButton label="Post external item" icon="check" loading={busy} onClick={saveExternal} />
              </>
            }
          >
            <form id="extForm" className="form-grid cols-1" onSubmit={saveExternal}>
              <div className="field">
                <label htmlFor="ext-acct">
                  Offset account<span className="req">*</span>
                </label>
                <UiSelect
                  inputId="ext-acct"
                  value={extForm.offsetAccountId}
                  onChange={v => setExtForm(f => ({ ...f, offsetAccountId: v }))}
                  options={glAccounts}
                  optionLabel="code"
                  optionValue="id"
                  filter
                  ariaLabel="Offset account"
                />
              </div>
              <div className="field">
                <label htmlFor="ext-desc">
                  Description<span className="req">*</span>
                </label>
                <input
                  id="ext-desc"
                  className={`ui-input ${extTouched && !extForm.description.trim() ? 'is-invalid' : ''}`.trim()}
                  value={extForm.description}
                  onChange={e => setExtForm(f => ({ ...f, description: e.target.value }))}
                  maxLength={240}
                />
              </div>
            </form>
            <p className="muted">Use for bank charges and interest. A GL journal is created for this line against the offset account.</p>
          </UiDialog>
        </>
      ) : (
        <EmptyState title="Loading statement" message="" />
      )}
    </div>
  );
}
