import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiDialog, UiNumber, UiSelect, UiTableWrap, UiTag, label as fmtLabel, useToast } from '@/components/ui';
import { CATEGORIES, KINDS, loadAccounts } from './payroll-common';

/** Salary components: earnings and deductions with their GL accounts and GOSI / EOSB / proration flags. */
export function PayrollComponents() {
  const toast = useToast();
  const auth = useAuth();

  const [rows, setRows] = useState([]);
  const [accounts, setAccounts] = useState([]);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [dialog, setDialog] = useState(false);
  const [editing, setEditing] = useState(null);
  const [m, setM] = useState({});

  const flags = (c) =>
    [c.isRecurring ? 'Recurring' : 'One-off', c.prorated ? 'Prorated' : '', c.gosiApplicable ? 'GOSI' : '', c.eosbApplicable ? 'EOSB' : '']
      .filter(Boolean)
      .join(', ');

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setRows(await http.get('/api/payroll/components'));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load components', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    load();
    loadAccounts().then(setAccounts);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const open = (c) => {
    setError('');
    setEditing(c ?? null);
    setM(
      c
        ? { ...c, nameAr: c.nameAr ?? '' }
        : {
            code: '',
            name: '',
            nameAr: '',
            kind: 'Earning',
            category: 'OtherAllowance',
            isRecurring: true,
            prorated: true,
            gosiApplicable: false,
            eosbApplicable: false,
            seq: (rows.length + 1) * 10,
            isActive: true,
            expenseAccountId: null,
            liabilityAccountId: null,
          },
    );
    setDialog(true);
  };

  const save = async (e) => {
    if (e?.preventDefault) e.preventDefault();
    setSaving(true);
    setError('');
    const body = { ...m, nameAr: m.nameAr?.trim() || null };
    try {
      if (editing) await http.put(`/api/payroll/components/${editing.id}`, body);
      else await http.post('/api/payroll/components', body);
      setDialog(false);
      toast.add({ severity: 'success', summary: 'Component saved' });
      await load();
    } catch (err) {
      setError(errorText(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <PageHeader title="Salary components" subtitle={`${rows.length} components`}>
        {auth.can('PAY.SETUP') && <UiButton icon="plus" label="New component" onClick={() => open()} />}
      </PageHeader>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Seq</th>
              <th>Code</th>
              <th>Name</th>
              <th>Arabic name</th>
              <th>Kind</th>
              <th>Category</th>
              <th>Flags</th>
              <th>Status</th>
              {auth.can('PAY.SETUP') && <th className="actions" />}
            </tr>
          </thead>
          <tbody>
            {rows.length ? (
              rows.map((c) => (
                <tr key={c.id}>
                  <td>{c.seq}</td>
                  <td><b>{c.code}</b></td>
                  <td>{c.name}</td>
                  <td dir="rtl">{c.nameAr}</td>
                  <td><UiTag value={c.kind} severity={c.kind === 'Earning' ? 'success' : 'warn'} /></td>
                  <td>{fmtLabel(c.category)}</td>
                  <td>{flags(c)}</td>
                  <td><UiTag value={c.isActive ? 'Active' : 'Inactive'} severity={c.isActive ? 'success' : 'secondary'} /></td>
                  {auth.can('PAY.SETUP') && (
                    <td className="actions">
                      <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit component" onClick={() => open(c)} />
                    </td>
                  )}
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="No components" message="Create Basic, Housing, GOSI and the other components payroll needs." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={`${editing ? 'Edit ' : 'New '}component`}
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(640px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Save" loading={saving} onClick={save} />
          </>
        }
      >
        <form className="form-grid" id="compForm" onSubmit={save}>
          <div className="field">
            <label htmlFor="sc-code">Code<span className="req">*</span></label>
            <input id="sc-code" className="ui-input" value={m.code ?? ''} onChange={(e) => setM((x) => ({ ...x, code: e.target.value }))} name="code" maxLength={30} />
          </div>
          <div className="field">
            <label htmlFor="sc-seq">Sequence</label>
            <UiNumber inputId="sc-seq" value={m.seq ?? null} onChange={(v) => setM((x) => ({ ...x, seq: v }))} useGrouping={false} />
          </div>
          <div className="field">
            <label htmlFor="sc-name">Name<span className="req">*</span></label>
            <input id="sc-name" className="ui-input" value={m.name ?? ''} onChange={(e) => setM((x) => ({ ...x, name: e.target.value }))} name="name" maxLength={100} />
          </div>
          <div className="field">
            <label htmlFor="sc-ar">Arabic name (payslip)</label>
            <input id="sc-ar" className="ui-input" dir="rtl" value={m.nameAr ?? ''} onChange={(e) => setM((x) => ({ ...x, nameAr: e.target.value }))} name="nameAr" maxLength={100} />
          </div>
          <div className="field">
            <label htmlFor="sc-kind">Kind<span className="req">*</span></label>
            <UiSelect inputId="sc-kind" options={KINDS} value={m.kind ?? null} onChange={(v) => setM((x) => ({ ...x, kind: v }))} ariaLabel="Kind" />
          </div>
          <div className="field">
            <label htmlFor="sc-cat">Category<span className="req">*</span></label>
            <UiSelect inputId="sc-cat" options={CATEGORIES} value={m.category ?? null} onChange={(v) => setM((x) => ({ ...x, category: v }))} ariaLabel="Category" />
          </div>
          <div className="field">
            <label htmlFor="sc-exp">Expense account (earnings)</label>
            <UiSelect inputId="sc-exp" options={accounts} optionLabel="label" optionValue="value" filter showClear value={m.expenseAccountId ?? null} onChange={(v) => setM((x) => ({ ...x, expenseAccountId: v }))} placeholder="Setup default" ariaLabel="Expense account" />
          </div>
          <div className="field">
            <label htmlFor="sc-lia">Liability account (deductions)</label>
            <UiSelect inputId="sc-lia" options={accounts} optionLabel="label" optionValue="value" filter showClear value={m.liabilityAccountId ?? null} onChange={(v) => setM((x) => ({ ...x, liabilityAccountId: v }))} placeholder="None" ariaLabel="Liability account" />
          </div>
          <div className="field check">
            <UiCheckbox inputId="sc-rec" checked={!!m.isRecurring} onChange={(v) => setM((x) => ({ ...x, isRecurring: v }))} binary />
            <label htmlFor="sc-rec">Recurring (monthly salary row)</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="sc-pro" checked={!!m.prorated} onChange={(v) => setM((x) => ({ ...x, prorated: v }))} binary />
            <label htmlFor="sc-pro">Prorated for joiners, leavers and unpaid days</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="sc-gosi" checked={!!m.gosiApplicable} onChange={(v) => setM((x) => ({ ...x, gosiApplicable: v }))} binary />
            <label htmlFor="sc-gosi">Part of the GOSI base</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="sc-eosb" checked={!!m.eosbApplicable} onChange={(v) => setM((x) => ({ ...x, eosbApplicable: v }))} binary />
            <label htmlFor="sc-eosb">Part of the EOSB wage</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="sc-act" checked={!!m.isActive} onChange={(v) => setM((x) => ({ ...x, isActive: v }))} binary />
            <label htmlFor="sc-act">Active</label>
          </div>
        </form>
        {error && <p className="error" role="alert">{error}</p>}
      </UiDialog>
    </>
  );
}
