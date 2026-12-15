import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { today } from '@/features/inventory/transactions/txn-util';
import { saveBlob } from '@/features/purchasing/receiving/types';
import { EmptyState, PageHeader, UiButton, UiMessage, UiNumber, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { balancePreview, problemDetail, rowErrors, statementQuery, statementStatusSeverity } from './cm-util';

const newLine = () => ({ transactionDate: today(), amount: null, description: '', reference: '' });

/** Statement list with bank-account filter, a manual statement form (header + line grid with balance preview) and a file upload panel. */
export function Statements() {
  const toast = useToast();
  const navigate = useNavigate();
  const auth = useAuth();

  const [legalEntities, setLegalEntities] = useState([]);
  const [legalEntityId, setLegalEntityId] = useState(null);
  const [accounts, setAccounts] = useState([]);
  const [bankFilter, setBankFilter] = useState(null);
  const [allRows, setAllRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [mode, setMode] = useState('none');

  // manual statement
  const [form, setForm] = useState(() => ({
    bankAccountId: null,
    statementNumber: '',
    statementDate: today(),
    openingBalance: null,
    closingBalance: null,
    lines: [newLine()],
  }));

  // upload
  const [upBank, setUpBank] = useState(null);
  const [upNumber, setUpNumber] = useState('');
  const [upDate, setUpDate] = useState(null);
  const [upOpening, setUpOpening] = useState(null);
  const [upClosing, setUpClosing] = useState(null);
  const [upFile, setUpFile] = useState(null);
  const [upErrors, setUpErrors] = useState([]);

  /** Statements of the selected legal entity (the API filters by bank account only, so the entity filter is applied here). */
  const rows = useMemo(() => {
    const ids = new Set(accounts.map(a => a.id));
    return allRows.filter(r => ids.has(r.bankAccountId));
  }, [accounts, allRows]);

  const preview = useMemo(() => {
    if (form.closingBalance === null || form.openingBalance === null) return null;
    return balancePreview(
      form.openingBalance,
      form.closingBalance,
      form.lines.map(l => l.amount ?? 0),
    );
  }, [form.openingBalance, form.closingBalance, form.lines]);

  const formValid = useMemo(
    () =>
      form.bankAccountId != null &&
      !!form.statementNumber.trim() &&
      form.statementNumber.length <= 64 &&
      !!form.statementDate &&
      form.openingBalance !== null &&
      form.closingBalance !== null &&
      form.lines.length > 0 &&
      form.lines.every(l => !!l.transactionDate && l.amount !== null),
    [form],
  );

  const canSaveManual = !!preview?.balanced && formValid && auth.can('CM.RECONCILE') && !busy;

  useEffect(() => {
    let active = true;
    http
      .get('/api/org/legal-entities')
      .then(les => {
        if (!active) return;
        setLegalEntities(les);
        if (les.length) {
          setLegalEntityId(les[0].id);
          setBankFilter(null);
        }
      })
      .catch(e => {
        if (active) toast.add({ severity: 'error', summary: 'Could not load legal entities', detail: errorText(e) });
      });
    return () => {
      active = false;
    };
  }, [toast]);

  useEffect(() => {
    if (!legalEntityId) {
      setAccounts([]);
      return undefined;
    }
    let active = true;
    http
      .get('/api/cm/bank-accounts', { params: { legalEntityId } })
      .then(res => {
        if (active) setAccounts(res);
      })
      .catch(e => {
        if (active) toast.add({ severity: 'error', summary: 'Could not load bank accounts', detail: errorText(e) });
      });
    return () => {
      active = false;
    };
  }, [legalEntityId, toast]);

  useEffect(() => {
    const params = statementQuery(bankFilter, legalEntityId);
    if (!params) {
      setAllRows([]);
      return undefined;
    }
    let active = true;
    setLoading(true);
    http
      .get('/api/cm/statements', { params })
      .then(res => {
        if (active) setAllRows(res);
      })
      .catch(e => {
        if (active) toast.add({ severity: 'error', summary: 'Could not load statements', detail: errorText(e) });
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [bankFilter, legalEntityId, toast]);

  const onLegalEntity = id => {
    setLegalEntityId(id);
    setBankFilter(null);
  };

  const toggle = m => {
    setError('');
    setUpErrors([]);
    if (mode === m) {
      setMode('none');
      return;
    }
    if (m === 'manual') {
      setForm({
        bankAccountId: bankFilter ?? accounts[0]?.id ?? null,
        statementNumber: '',
        statementDate: today(),
        openingBalance: null,
        closingBalance: null,
        lines: [newLine()],
      });
    }
    setMode(m);
  };

  const addLine = () => setForm(f => ({ ...f, lines: [...f.lines, newLine()] }));
  const removeLine = i => setForm(f => ({ ...f, lines: f.lines.filter((_, idx) => idx !== i) }));
  const updateLine = (i, patch) =>
    setForm(f => ({ ...f, lines: f.lines.map((ln, idx) => (idx === i ? { ...ln, ...patch } : ln)) }));

  const finished = res => {
    toast.add({ severity: 'success', summary: 'Statement saved', detail: res.statementNumber });
    for (const w of res.warnings ?? []) toast.add({ severity: 'warn', summary: 'Warning', detail: w });
    setMode('none');
    navigate(`/cm/statements/${res.id}`);
  };

  const saveManual = async e => {
    e?.preventDefault();
    if (!canSaveManual) return;
    const body = {
      bankAccountId: form.bankAccountId,
      statementNumber: form.statementNumber.trim(),
      statementDate: form.statementDate,
      openingBalance: form.openingBalance,
      closingBalance: form.closingBalance,
      lines: form.lines.map(l => ({
        transactionDate: l.transactionDate,
        amount: l.amount,
        description: l.description.trim() || null,
        reference: l.reference.trim() || null,
      })),
    };
    setBusy(true);
    setError('');
    try {
      const res = await http.post('/api/cm/statements', body);
      finished(res);
    } catch (err) {
      setError(problemDetail(err));
    } finally {
      setBusy(false);
    }
  };

  const onFile = ev => {
    setUpFile(ev.target.files?.[0] ?? null);
    setUpErrors([]);
  };

  const upload = async () => {
    if (!upFile || !upBank || !upNumber.trim()) return;
    const fd = new FormData();
    fd.append('file', upFile);
    fd.append('bankAccountId', String(upBank));
    fd.append('statementNumber', upNumber.trim());
    if (upDate) fd.append('statementDate', upDate);
    if (upOpening !== null) fd.append('openingBalance', String(upOpening));
    if (upClosing !== null) fd.append('closingBalance', String(upClosing));
    setBusy(true);
    setError('');
    setUpErrors([]);
    try {
      const res = await http.post('/api/cm/statements/upload', fd);
      finished(res);
    } catch (e) {
      const errs = rowErrors(e);
      setUpErrors(errs);
      setError(errs.length ? `${errs.length} row(s) rejected. Fix the file and upload again.` : problemDetail(e));
    } finally {
      setBusy(false);
    }
  };

  const downloadTemplate = async () => {
    try {
      saveBlob(await http.get('/api/cm/statements/template', { responseType: 'blob' }), 'statement-template.xlsx');
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not download the template', detail: errorText(e) });
    }
  };

  return (
    <div className="p-cm-statements">
      <style>{`
        .p-cm-statements .muted { font-size: .85rem; }
        .p-cm-statements .lines { display: grid; gap: .4rem; margin-top: .5rem; }
        .p-cm-statements .line { display: grid; grid-template-columns: 9rem 9rem minmax(0, 1fr) 8rem auto; gap: .4rem; align-items: center; }
        .p-cm-statements .line-head { font-size: .8rem; color: var(--ui-text-muted); }
        @media (max-width: 760px) { .p-cm-statements .line { grid-template-columns: 1fr 1fr; } .p-cm-statements .line-head { display: none; } }
      `}</style>
      <PageHeader title="Bank statements" subtitle="Imported and manual bank statements">
        {auth.can('CM.RECONCILE') && (
          <>
            <UiButton label="Upload file" icon="upload" severity="secondary" onClick={() => toggle('upload')} />
            <UiButton label="New statement" icon="plus" onClick={() => toggle('manual')} />
          </>
        )}
      </PageHeader>

      <div className="toolbar">
        <div className="field min-w-56">
          <label htmlFor="st-le">Legal entity</label>
          <UiSelect
            inputId="st-le"
            options={legalEntities}
            optionLabel="name"
            optionValue="id"
            value={legalEntityId}
            onChange={onLegalEntity}
            ariaLabel="Legal entity"
          />
        </div>
        <div className="field min-w-56">
          <label htmlFor="st-bank">Bank account</label>
          <UiSelect
            inputId="st-bank"
            options={accounts}
            optionLabel="name"
            optionValue="id"
            showClear
            filter
            value={bankFilter}
            onChange={setBankFilter}
            placeholder="All accounts"
            ariaLabel="Filter by bank account"
          />
        </div>
      </div>

      {mode === 'manual' && (
        <section className="surface-card" aria-labelledby="st-manual-title">
          <h3 className="card-title" id="st-manual-title">
            New statement
          </h3>
          <form className="form-grid cols-2" onSubmit={saveManual}>
            <div className="field">
              <label htmlFor="sm-bank">
                Bank account<span className="req">*</span>
              </label>
              <UiSelect
                inputId="sm-bank"
                value={form.bankAccountId}
                onChange={v => setForm(f => ({ ...f, bankAccountId: v }))}
                options={accounts}
                optionLabel="name"
                optionValue="id"
                filter
                ariaLabel="Bank account"
              />
            </div>
            <div className="field">
              <label htmlFor="sm-no">
                Statement number<span className="req">*</span>
              </label>
              <input
                id="sm-no"
                className="ui-input"
                value={form.statementNumber}
                onChange={e => setForm(f => ({ ...f, statementNumber: e.target.value }))}
                maxLength={64}
              />
            </div>
            <div className="field">
              <label htmlFor="sm-date">
                Statement date<span className="req">*</span>
              </label>
              <input
                id="sm-date"
                className="ui-input"
                type="date"
                value={form.statementDate}
                onChange={e => setForm(f => ({ ...f, statementDate: e.target.value }))}
              />
            </div>
            <div className="field">
              <label htmlFor="sm-open">
                Opening balance<span className="req">*</span>
              </label>
              <UiNumber
                inputId="sm-open"
                value={form.openingBalance}
                onChange={v => setForm(f => ({ ...f, openingBalance: v }))}
                useGrouping={false}
                ariaLabel="Opening balance"
              />
            </div>
            <div className="field">
              <label htmlFor="sm-close">
                Closing balance<span className="req">*</span>
              </label>
              <UiNumber
                inputId="sm-close"
                value={form.closingBalance}
                onChange={v => setForm(f => ({ ...f, closingBalance: v }))}
                useGrouping={false}
                ariaLabel="Closing balance"
              />
            </div>
          </form>

          <div className="lines">
            <div className="line line-head" aria-hidden="true">
              <span>Date</span>
              <span>Amount (+ in, - out)</span>
              <span>Description</span>
              <span>Reference</span>
              <span></span>
            </div>
            {form.lines.map((ln, i) => (
              <div key={i} className="line">
                <input
                  className="ui-input"
                  type="date"
                  value={ln.transactionDate}
                  onChange={e => updateLine(i, { transactionDate: e.target.value })}
                  aria-label={`Line ${i + 1} date`}
                />
                <UiNumber
                  value={ln.amount}
                  onChange={v => updateLine(i, { amount: v })}
                  useGrouping={false}
                  ariaLabel={`Line ${i + 1} amount`}
                />
                <input
                  className="ui-input"
                  value={ln.description}
                  onChange={e => updateLine(i, { description: e.target.value })}
                  maxLength={240}
                  aria-label={`Line ${i + 1} description`}
                />
                <input
                  className="ui-input"
                  value={ln.reference}
                  onChange={e => updateLine(i, { reference: e.target.value })}
                  maxLength={120}
                  aria-label={`Line ${i + 1} reference`}
                />
                <UiButton
                  icon="times"
                  text
                  severity="secondary"
                  ariaLabel={`Remove line ${i + 1}`}
                  disabled={form.lines.length === 1}
                  onClick={() => removeLine(i)}
                />
              </div>
            ))}
          </div>
          <div className="mt-3">
            <UiButton label="Add line" icon="plus" severity="secondary" outlined size="small" onClick={addLine} />
          </div>

          {preview && (
            <UiMessage severity={preview.balanced ? 'success' : 'warn'}>
              Opening plus lines is {fmtNumber(preview.expected, '1.2-2')}; closing is{' '}
              {fmtNumber(form.closingBalance, '1.2-2')}.{' '}
              {preview.balanced
                ? 'Balanced.'
                : `Difference ${fmtNumber(preview.difference, '1.2-2')}, the statement will be rejected.`}
            </UiMessage>
          )}
          {error && <UiMessage severity="error">{error}</UiMessage>}
          <div className="form-actions">
            <UiButton label="Cancel" severity="secondary" text onClick={() => setMode('none')} />
            <UiButton
              label="Save statement"
              icon="save"
              loading={busy}
              disabled={!canSaveManual}
              onClick={saveManual}
            />
          </div>
        </section>
      )}

      {mode === 'upload' && (
        <section className="surface-card" aria-labelledby="st-upload-title">
          <h3 className="card-title" id="st-upload-title">
            Upload statement file
          </h3>
          <p className="muted">CSV or Excel (.xlsx). Columns: Date, Description, Reference, Debit, Credit. Row 1 is the header.</p>
          <div className="form-grid cols-2">
            <div className="field">
              <label htmlFor="up-bank">
                Bank account<span className="req">*</span>
              </label>
              <UiSelect
                inputId="up-bank"
                options={accounts}
                optionLabel="name"
                optionValue="id"
                filter
                value={upBank}
                onChange={setUpBank}
                ariaLabel="Bank account"
              />
            </div>
            <div className="field">
              <label htmlFor="up-no">
                Statement number<span className="req">*</span>
              </label>
              <input id="up-no" className="ui-input" value={upNumber} onChange={e => setUpNumber(e.target.value)} maxLength={64} />
            </div>
            <div className="field">
              <label htmlFor="up-date">Statement date</label>
              <input
                id="up-date"
                className="ui-input"
                type="date"
                value={upDate ?? ''}
                onChange={e => setUpDate(e.target.value || null)}
              />
            </div>
            <div className="field">
              <label htmlFor="up-open">Opening balance</label>
              <UiNumber
                inputId="up-open"
                value={upOpening}
                onChange={setUpOpening}
                useGrouping={false}
                ariaLabel="Opening balance"
              />
            </div>
            <div className="field">
              <label htmlFor="up-close">Closing balance</label>
              <UiNumber
                inputId="up-close"
                value={upClosing}
                onChange={setUpClosing}
                useGrouping={false}
                ariaLabel="Closing balance"
              />
            </div>
            <div className="field">
              <label htmlFor="up-file">
                File<span className="req">*</span>
              </label>
              <input id="up-file" type="file" accept=".csv,.xlsx" onChange={onFile} />
            </div>
          </div>
          <p className="muted">
            Leave the dates and balances empty to take them from the file. A closing balance you enter must match the file.
          </p>
          {upErrors.length > 0 && (
            <div className="ui-table-wrap">
              <table className="ui-table" aria-label="Rows rejected">
                <thead>
                  <tr>
                    <th className="num">Row</th>
                    <th>Column</th>
                    <th>Problem</th>
                  </tr>
                </thead>
                <tbody>
                  {upErrors.map((e, idx) => (
                    <tr key={idx}>
                      <td className="num">{e.row}</td>
                      <td>{e.column}</td>
                      <td>{e.message}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          {error && <UiMessage severity="error">{error}</UiMessage>}
          <div className="form-actions">
            <UiButton label="Download template" icon="download" severity="secondary" text onClick={downloadTemplate} />
            <UiButton label="Cancel" severity="secondary" text onClick={() => setMode('none')} />
            <UiButton
              label="Upload"
              icon="upload"
              loading={busy}
              disabled={!upFile || !upBank || !upNumber.trim()}
              onClick={upload}
            />
          </div>
        </section>
      )}

      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Statement</th>
              <th>Bank account</th>
              <th>Date</th>
              <th className="num">Opening</th>
              <th className="num">Closing</th>
              <th className="num">Lines</th>
              <th className="num">Unreconciled</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="No statements" message="Upload a bank file or create a statement manually." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr key={r.id}>
                  <td>
                    <Link className="ui-link" to={`/cm/statements/${r.id}`}>
                      {r.statementNumber}
                    </Link>
                  </td>
                  <td>
                    {r.accountName} <span className="muted">{r.bankName}</span>
                  </td>
                  <td>{r.statementDate}</td>
                  <td className="num">{fmtNumber(r.openingBalance, '1.2-2')}</td>
                  <td className="num">{fmtNumber(r.closingBalance, '1.2-2')}</td>
                  <td className="num">{r.lineCount}</td>
                  <td className="num">{r.unreconciledCount}</td>
                  <td>
                    <UiTag value={r.status} severity={statementStatusSeverity(r.status)} />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
    </div>
  );
}
