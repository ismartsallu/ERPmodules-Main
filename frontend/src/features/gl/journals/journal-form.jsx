import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { Attachments } from '@/features/admin/files/attachments';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import {
  EmptyState,
  PageHeader,
  UiButton,
  UiCheckbox,
  UiDialog,
  UiNumber,
  UiSelect,
  UiTableWrap,
  UiTag,
  humanize,
  useToast,
} from '@/components/ui';
import { JournalLines, emptyLine } from './journal-lines';

const blankHeader = () => ({
  ledgerId: null,
  periodId: null,
  accountingDate: '',
  name: '',
  description: '',
  categoryCode: null,
  currency: '',
  rateType: '',
  rate: null,
  autoReverse: false,
});

/** Journal entry: header, editable lines, Submit / Post / Reverse, approval history and attachments. */
export function JournalForm() {
  const toast = useToast();
  const navigate = useNavigate();
  const auth = useAuth();
  const { id: routeId } = useParams();
  const baseRef = useRef(null);

  const [id, setId] = useState(null);
  const [number, setNumber] = useState('');
  const [status, setStatus] = useState('Draft');
  const [reversalOfId, setReversalOfId] = useState(null);
  const [reversedId, setReversedId] = useState(null);
  const [reversalOfNumber, setReversalOfNumber] = useState('');
  const [reversedNumber, setReversedNumber] = useState('');
  const [busy, setBusy] = useState(false);
  const [steps, setSteps] = useState([]);
  const [ledgers, setLedgers] = useState([]);
  const [periods, setPeriods] = useState([]);
  const [categories, setCategories] = useState([]);
  const [currencies, setCurrencies] = useState([]);
  const [lines, setLines] = useState(() => [emptyLine(), emptyLine()]);
  const [reverseOpen, setReverseOpen] = useState(false);
  const [rev, setRev] = useState({ periodId: null, date: '', post: false });
  const [h, setH] = useState(blankHeader);

  const editable = status === 'Draft' || status === 'Rejected';
  const coaId = useMemo(() => ledgers.find(l => l.id === h.ledgerId)?.coaId ?? null, [ledgers, h.ledgerId]);
  const foreign = !!h.currency && h.currency !== ledgers.find(l => l.id === h.ledgerId)?.currency;
  const canSubmit = status === 'Draft' && auth.can('GL.JOURNAL_ENTER');

  const fail = (summary, e) => toast.add({ severity: 'error', summary, detail: errorText(e) });

  const loadPeriods = async lid => {
    setPeriods(lid ? await http.get(`/api/org/ledgers/${lid}/periods`) : []);
  };

  const load = async (journalId, ledgerList = ledgers) => {
    try {
      const j = await http.get(`/api/gl/journals/${journalId}`);
      setId(j.id);
      setNumber(j.number);
      breadcrumbService.setDetail(j.number);
      setStatus(j.status);
      setReversalOfId(j.reversalOfId);
      setReversedId(j.reversedJournalId);
      setReversalOfNumber(j.reversalOfNumber ?? '');
      setReversedNumber(j.reversedJournalNumber ?? '');
      setH({
        ledgerId: j.ledgerId,
        periodId: j.periodId,
        accountingDate: j.accountingDate,
        name: j.name,
        description: j.description ?? '',
        categoryCode: j.categoryCode,
        currency: j.currency,
        rateType: j.rateType ?? '',
        rate: ledgerList.find(l => l.id === j.ledgerId)?.currency === j.currency ? null : j.rate,
        autoReverse: j.autoReverse,
      });
      setLines(
        j.lines.map(l => ({
          account: { id: l.codeCombinationId, code: l.accountCode },
          dr: l.enteredDr || null,
          cr: l.enteredCr || null,
          description: l.description ?? '',
        })),
      );
      await loadPeriods(j.ledgerId);
      const hist = await http
        .get('/api/workflow/history', { params: { documentType: 'GL_JOURNAL', documentId: journalId } })
        .catch(() => []);
      setSteps(hist.flatMap(i => i.steps.map(s => ({ ...s, request: i.id }))));
    } catch (e) {
      fail('Load failed', e);
    }
  };

  useEffect(() => {
    // ledgers must be loaded first (account lookup needs the COA); the component is reused when moving between journals
    baseRef.current = Promise.all([
      http.get('/api/org/ledgers').then(l => {
        setLedgers(l);
        return l;
      }),
      http.get('/api/gl/journal-categories').then(setCategories).catch(() => {}),
      http.get('/api/org/currencies').then(setCurrencies).catch(() => {}),
    ]);
  }, []);

  useEffect(() => {
    if (routeId) {
      let active = true;
      baseRef.current.then(([loadedLedgers]) => {
        if (active) load(+routeId, loadedLedgers);
      });
      return () => {
        active = false;
      };
    }
    setId(null);
    setNumber('');
    setStatus('Draft');
    setReversalOfId(null);
    setReversedId(null);
    setReversalOfNumber('');
    setReversedNumber('');
    setSteps([]);
    setPeriods([]);
    setH(blankHeader());
    setLines([emptyLine(), emptyLine()]);
    breadcrumbService.setDetail(null);
    return undefined;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [routeId]);

  const ledgerChanged = async lid => {
    const l = ledgers.find(x => x.id === lid);
    setH(prev => ({
      ...prev,
      ledgerId: lid,
      periodId: null,
      currency: l && !prev.currency ? l.currency : prev.currency,
    }));
    await loadPeriods(lid);
  };

  const save = async () => {
    const body = {
      ledgerId: h.ledgerId,
      name: h.name,
      description: h.description || null,
      categoryCode: h.categoryCode,
      periodId: h.periodId,
      accountingDate: h.accountingDate,
      currency: h.currency,
      rateType: foreign ? h.rateType || null : null,
      rate: foreign ? h.rate : null,
      autoReverse: h.autoReverse,
      sourceCode: 'MANUAL',
      lines: lines
        .filter(l => l.account)
        .map(l => ({
          codeCombinationId: l.account.id,
          enteredDr: l.dr ?? 0,
          enteredCr: l.cr ?? 0,
          description: l.description || null,
        })),
    };
    setBusy(true);
    try {
      const r = await (id ? http.put(`/api/gl/journals/${id}`, body) : http.post('/api/gl/journals', body));
      toast.add({ severity: 'success', summary: 'Saved' });
      if (id) await load(r.id);
      else navigate(`/gl/journals/${r.id}`);
    } catch (e) {
      fail('Not saved', e);
    } finally {
      setBusy(false);
    }
  };

  const act = async action => {
    try {
      await http.post(`/api/gl/journals/${id}/${action}`, {});
      toast.add({ severity: 'success', summary: action === 'post' ? 'Posted' : 'Submitted' });
      await load(id);
    } catch (e) {
      fail('Not done', e);
    }
  };

  const openReverse = () => {
    setRev({ periodId: h.periodId, date: h.accountingDate, post: false });
    setReverseOpen(true);
  };

  const reverse = async () => {
    try {
      const r = await http.post(`/api/gl/journals/${id}/reverse`, rev);
      setReverseOpen(false);
      toast.add({ severity: 'success', summary: 'Reversal created' });
      navigate(`/gl/journals/${r.id}`);
    } catch (e) {
      fail('Not reversed', e);
    }
  };

  return (
    <>
      <PageHeader title={id ? `Journal ${number}` : 'New journal'}>
        {id && <UiTag value={status} />}
      </PageHeader>
      {reversalOfId && (
        <p>
          Reversal of <Link to={`/gl/journals/${reversalOfId}`}>journal {reversalOfNumber}</Link>.
        </p>
      )}
      {reversedId && (
        <p>
          Reversed by <Link to={`/gl/journals/${reversedId}`}>journal {reversedNumber}</Link>.
        </p>
      )}

      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="ledger">
              Ledger<span className="req">*</span>
            </label>
            <UiSelect
              inputId="ledger"
              options={ledgers}
              optionLabel="name"
              optionValue="id"
              value={h.ledgerId}
              onChange={ledgerChanged}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="period">
              Period<span className="req">*</span>
            </label>
            <UiSelect
              inputId="period"
              options={periods}
              optionLabel="name"
              optionValue="id"
              value={h.periodId}
              onChange={v => setH(prev => ({ ...prev, periodId: v }))}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="date">
              Accounting date<span className="req">*</span>
            </label>
            <input
              id="date"
              className="ui-input"
              type="date"
              value={h.accountingDate}
              onChange={e => setH(prev => ({ ...prev, accountingDate: e.target.value }))}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="name">
              Name<span className="req">*</span>
            </label>
            <input
              id="name"
              className="ui-input"
              type="text"
              value={h.name}
              onChange={e => setH(prev => ({ ...prev, name: e.target.value }))}
              maxLength={150}
              disabled={!editable}
            />
          </div>
          <div className="field span-2">
            <label htmlFor="desc">Description</label>
            <input
              id="desc"
              className="ui-input"
              type="text"
              value={h.description}
              onChange={e => setH(prev => ({ ...prev, description: e.target.value }))}
              maxLength={500}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="cat">Category</label>
            <UiSelect
              inputId="cat"
              options={categories}
              optionLabel="name"
              optionValue="code"
              value={h.categoryCode}
              onChange={v => setH(prev => ({ ...prev, categoryCode: v }))}
              showClear
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="cur">
              Currency<span className="req">*</span>
            </label>
            <UiSelect
              inputId="cur"
              options={currencies}
              optionLabel="code"
              optionValue="code"
              value={h.currency}
              onChange={v => setH(prev => ({ ...prev, currency: v }))}
              disabled={!editable}
            />
          </div>
          {foreign && (
            <>
              <div className="field">
                <label htmlFor="rt">Rate type</label>
                <input
                  id="rt"
                  className="ui-input"
                  type="text"
                  value={h.rateType}
                  onChange={e => setH(prev => ({ ...prev, rateType: e.target.value }))}
                  placeholder="CORPORATE"
                  maxLength={20}
                  disabled={!editable}
                />
              </div>
              <div className="field">
                <label htmlFor="rate">Rate</label>
                <UiNumber
                  inputId="rate"
                  value={h.rate}
                  onChange={v => setH(prev => ({ ...prev, rate: v }))}
                  minFractionDigits={2}
                  maxFractionDigits={8}
                  disabled={!editable}
                  placeholder="Looked up if empty"
                />
              </div>
            </>
          )}
          <div className="field check">
            <UiCheckbox
              inputId="ar"
              checked={h.autoReverse}
              onChange={v => setH(prev => ({ ...prev, autoReverse: v }))}
              binary
              disabled={!editable}
            />
            <label htmlFor="ar">Auto-reverse</label>
          </div>
        </div>
      </div>

      <h3 className="card-title">Lines</h3>
      <JournalLines coaId={coaId} lines={lines} onLinesChange={setLines} readonly={!editable} />

      <div className="form-actions">
        {editable && <UiButton label="Save" icon="save" loading={busy} onClick={save} />}
        {id && canSubmit && <UiButton label="Submit" icon="send" severity="secondary" onClick={() => act('submit')} />}
        {id && status === 'Approved' && auth.can('GL.JOURNAL_POST') && (
          <UiButton label="Post" icon="check" severity="success" onClick={() => act('post')} />
        )}
        {id && status === 'Posted' && !reversedId && (
          <UiButton label="Reverse" icon="replay" severity="warn" outlined onClick={openReverse} />
        )}
      </div>

      {id && (
        <>
          <h3 className="card-title mt-6">Approval history</h3>
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Request</th>
                  <th>#</th>
                  <th>Approver</th>
                  <th>Status</th>
                  <th>When</th>
                  <th>Comment</th>
                </tr>
              </thead>
              <tbody>
                {steps.length === 0 ? (
                  <tr>
                    <td colSpan={6}>
                      <EmptyState title="No approvals" message="Not submitted for approval." />
                    </td>
                  </tr>
                ) : (
                  steps.map((s, idx) => (
                    <tr key={idx}>
                      <td>{s.request}</td>
                      <td>{s.seq}</td>
                      <td>{s.approverName}</td>
                      <td>{humanize(s.status)}</td>
                      <td>{s.actedAt}</td>
                      <td>{s.comment}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </UiTableWrap>
          <h3 className="card-title mt-6">Attachments</h3>
          <Attachments entityType="GL_JOURNAL" entityId={id} />
        </>
      )}

      <UiDialog
        header="Reverse journal"
        visible={reverseOpen}
        onVisibleChange={setReverseOpen}
        width="min(480px, 95vw)"
        footer={<UiButton label="Reverse" severity="warn" onClick={reverse} />}
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="rp">Period</label>
            <UiSelect
              inputId="rp"
              options={periods}
              optionLabel="name"
              optionValue="id"
              value={rev.periodId}
              onChange={v => setRev(prev => ({ ...prev, periodId: v }))}
            />
          </div>
          <div className="field">
            <label htmlFor="rd">Date</label>
            <input
              id="rd"
              className="ui-input"
              type="date"
              value={rev.date}
              onChange={e => setRev(prev => ({ ...prev, date: e.target.value }))}
            />
          </div>
          {auth.can('GL.JOURNAL_POST') && (
            <div className="field check">
              <UiCheckbox
                inputId="rpost"
                checked={rev.post}
                onChange={v => setRev(prev => ({ ...prev, post: v }))}
                binary
              />
              <label htmlFor="rpost">Post now</label>
            </div>
          )}
        </div>
      </UiDialog>
    </>
  );
}
