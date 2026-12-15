import { useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { HttpError, http } from '@/lib/api-client';
import { PageHeader, UiButton, UiDialog, UiNumber, UiSelect, UiTableWrap, UiTag, fmtNumber, humanize, useToast } from '@/components/ui';

const blankForm = () => ({ version: null, period: null, from: '', to: '', amount: null, reason: '' });

/** Move budget between two accounts: create a draft, submit it for approval, and follow its status. */
export function BudgetTransfers() {
  const toast = useToast();
  const auth = useAuth();

  const [ledgers, setLedgers] = useState([]);
  const [versions, setVersions] = useState([]);
  const [periods, setPeriods] = useState([]);
  const [rows, setRows] = useState([]);
  const [dialog, setDialog] = useState(false);
  const [error, setError] = useState('');
  const [ledgerId, setLedgerId] = useState(null);
  const [m, setM] = useState(blankForm);

  useEffect(() => {
    http.get('/api/org/ledgers').then(setLedgers).catch(() => {});
  }, []);

  const sev = s => (s === 'Approved' ? 'success' : s === 'Pending' ? 'info' : s === 'Rejected' ? 'danger' : 'secondary');

  const load = async (lid = ledgerId) => {
    if (!lid) {
      setRows([]);
      return;
    }
    try {
      setRows(await http.get('/api/gl/budgets/transfers', { params: { ledgerId: lid } }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
    }
  };

  const loadAll = async lid => {
    if (!lid) {
      setVersions([]);
      setRows([]);
      return;
    }
    setVersions(await http.get('/api/gl/budgets/versions', { params: { ledgerId: lid } }));
    await load(lid);
  };

  const open = () => {
    setM(blankForm());
    setPeriods([]);
    setError('');
    setDialog(true);
  };

  const loadPeriods = async verId => {
    const v = versions.find(x => x.id === verId);
    if (v) {
      setPeriods(await http.get(`/api/org/ledgers/${ledgerId}/periods`, { params: { year: v.fiscalYear } }));
    } else {
      setPeriods([]);
    }
  };

  const accountId = async code => {
    const hit = (await http.get('/api/gl/budgets/accounts', { params: { ledgerId, q: code.trim() } })).find(
      a => a.code === code.trim(),
    );
    if (!hit) throw new Error(`Account ${code} not found or budgeting not allowed`);
    return hit.id;
  };

  const create = async () => {
    try {
      await http.post('/api/gl/budgets/transfers', {
        ledgerId,
        budgetVersionId: m.version,
        periodId: m.period,
        amount: m.amount,
        reason: m.reason,
        fromCodeCombinationId: await accountId(m.from),
        toCodeCombinationId: await accountId(m.to),
      });
      setDialog(false);
      await load(ledgerId);
    } catch (e) {
      setError(e instanceof HttpError ? errorText(e) : e instanceof Error ? e.message : errorText(e));
    }
  };

  const submit = async t => {
    try {
      await http.post(`/api/gl/budgets/transfers/${t.id}/submit`, {});
      await load(ledgerId);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Submit failed', detail: errorText(e) });
    }
  };

  return (
    <>
      <PageHeader title="Budget Transfers">
        {auth.can('GL.BUDGET_MANAGE') && <UiButton icon="plus" label="New" onClick={open} disabled={!ledgerId} />}
      </PageHeader>
      <section className="toolbar">
        <UiSelect
          options={ledgers}
          optionLabel="name"
          optionValue="id"
          value={ledgerId}
          onChange={v => {
            setLedgerId(v);
            loadAll(v);
          }}
          placeholder="Select ledger"
          ariaLabel="Ledger"
        />
      </section>
      <UiTableWrap>
        <table className="ui-table">
          <thead>
            <tr>
              <th>#</th>
              <th>From</th>
              <th>To</th>
              <th>Period</th>
              <th className="num">Amount</th>
              <th>Reason</th>
              <th>Status</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={8}>{ledgerId ? 'No transfers.' : 'Select a ledger.'}</td>
              </tr>
            ) : (
              rows.map(t => (
                <tr key={t.id}>
                  <td>{t.id}</td>
                  <td>{t.fromCode}</td>
                  <td>{t.toCode}</td>
                  <td>{t.periodName}</td>
                  <td className="num">{fmtNumber(t.amount, '1.2-2')}</td>
                  <td>{humanize(t.reason)}</td>
                  <td>
                    <UiTag value={t.status} severity={sev(t.status)} />
                    {t.outcome && <small> {humanize(t.outcome)}</small>}
                  </td>
                  <td className="actions">
                    {t.status === 'Draft' && auth.can('GL.BUDGET_MANAGE') && (
                      <UiButton size="small" label="Submit" onClick={() => submit(t)} />
                    )}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header="New budget transfer"
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(520px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Create draft" onClick={create} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="tv">Budget version</label>
            <UiSelect
              inputId="tv"
              options={versions}
              optionLabel="name"
              optionValue="id"
              value={m.version}
              onChange={v => {
                setM(prev => ({ ...prev, version: v }));
                loadPeriods(v);
              }}
            />
          </div>
          <div className="field">
            <label htmlFor="tp">Period</label>
            <UiSelect
              inputId="tp"
              options={periods}
              optionLabel="name"
              optionValue="id"
              value={m.period}
              onChange={v => setM(prev => ({ ...prev, period: v }))}
            />
          </div>
          <div className="field">
            <label htmlFor="tf">From account</label>
            <input
              className="ui-input"
              id="tf"
              value={m.from}
              onChange={e => setM(prev => ({ ...prev, from: e.target.value }))}
            />
          </div>
          <div className="field">
            <label htmlFor="tt">To account</label>
            <input
              className="ui-input"
              id="tt"
              value={m.to}
              onChange={e => setM(prev => ({ ...prev, to: e.target.value }))}
            />
          </div>
          <div className="field">
            <label htmlFor="ta">Amount</label>
            <UiNumber
              inputId="ta"
              value={m.amount}
              onChange={v => setM(prev => ({ ...prev, amount: v }))}
              min={0.01}
            />
          </div>
          <div className="field">
            <label htmlFor="tr">Reason</label>
            <input
              className="ui-input"
              id="tr"
              value={m.reason}
              onChange={e => setM(prev => ({ ...prev, reason: e.target.value }))}
            />
          </div>
        </div>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </UiDialog>
    </>
  );
}
