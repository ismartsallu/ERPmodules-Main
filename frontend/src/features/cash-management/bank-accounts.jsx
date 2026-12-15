import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiDialog, UiMessage, UiSelect, UiTableWrap, UiTag, useToast } from '@/components/ui';
import { problemDetail } from './cm-util';

const FORMATS = [
  { label: 'CSV', value: 'CSV' },
  { label: 'SARIE', value: 'SARIE' },
];

const emptyForm = (le = null, currency = null) => ({
  bankId: null,
  legalEntityId: le,
  name: '',
  accountNumber: '',
  iban: '',
  currency,
  cashAccountId: null,
  clearingAccountId: null,
  bankChargesAccountId: null,
  paymentFileFormat: 'CSV',
  isActive: true,
});

/** Bank accounts per legal entity: the bank, cash / clearing / charges GL accounts, currency and payment file format. */
export function BankAccounts() {
  const toast = useToast();
  const auth = useAuth();

  const [legalEntities, setLegalEntities] = useState([]);
  const [legalEntityId, setLegalEntityId] = useState(null);
  const [banks, setBanks] = useState([]);
  const [currencies, setCurrencies] = useState([]);
  const [glAccounts, setGlAccounts] = useState([]);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [dialog, setDialog] = useState(false);
  const [editing, setEditing] = useState(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [touched, setTouched] = useState(false);
  const [form, setForm] = useState(() => emptyForm());

  const load = useCallback(
    async leId => {
      if (!leId) {
        setRows([]);
        return;
      }
      setLoading(true);
      try {
        setRows(await http.get('/api/cm/bank-accounts', { params: { legalEntityId: leId } }));
      } catch (e) {
        toast.add({ severity: 'error', summary: 'Could not load bank accounts', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [toast],
  );

  /** GL accounts of the legal entity's chart, for the cash / clearing / charges dropdowns. */
  const loadGl = useCallback(
    async leId => {
      if (!leId) {
        setGlAccounts([]);
        return;
      }
      try {
        setGlAccounts(await http.get('/api/cm/accounts', { params: { legalEntityId: leId } }));
      } catch (e) {
        toast.add({ severity: 'error', summary: 'Could not load GL accounts', detail: errorText(e) });
      }
    },
    [toast],
  );

  const onLegalEntity = useCallback(
    id => {
      setLegalEntityId(id);
      loadGl(id);
      load(id);
    },
    [loadGl, load],
  );

  useEffect(() => {
    let active = true;
    Promise.all([
      http.get('/api/org/legal-entities'),
      http.get('/api/cm/banks').catch(() => []),
      http.get('/api/org/currencies').catch(() => []),
    ])
      .then(([les, bks, ccys]) => {
        if (!active) return;
        setLegalEntities(les);
        setBanks(bks.filter(b => b.isActive));
        setCurrencies(ccys.filter(c => c.isActive));
        if (les.length) onLegalEntity(les[0].id);
      })
      .catch(e => {
        if (active) toast.add({ severity: 'error', summary: 'Could not load setup data', detail: errorText(e) });
      });
    return () => {
      active = false;
    };
  }, [onLegalEntity, toast]);

  const open = (row = null) => {
    setError('');
    setTouched(false);
    setEditing(row ?? null);
    const le = row?.legalEntityId ?? legalEntityId;
    setForm({
      bankId: row?.bankId ?? null,
      legalEntityId: le,
      name: row?.name ?? '',
      accountNumber: row?.accountNumber ?? '',
      iban: row?.iban ?? '',
      currency: row?.currency ?? legalEntities.find(e => e.id === le)?.functionalCurrency ?? null,
      cashAccountId: row?.cashAccountId ?? null,
      clearingAccountId: row?.clearingAccountId ?? null,
      bankChargesAccountId: row?.bankChargesAccountId ?? null,
      paymentFileFormat: row?.paymentFileFormat ?? 'CSV',
      isActive: row?.isActive ?? true,
    });
    loadGl(le);
    setDialog(true);
  };

  const isInvalid =
    form.bankId == null ||
    form.legalEntityId == null ||
    !form.name.trim() ||
    form.name.length > 120 ||
    !form.accountNumber.trim() ||
    form.accountNumber.length > 64 ||
    form.iban.length > 34 ||
    !form.currency ||
    form.cashAccountId == null ||
    !form.paymentFileFormat;

  const save = async e => {
    e?.preventDefault();
    if (isInvalid) {
      setTouched(true);
      return;
    }
    const body = {
      bankId: form.bankId,
      legalEntityId: form.legalEntityId,
      name: form.name.trim(),
      accountNumber: form.accountNumber.trim(),
      iban: form.iban.trim() || null,
      currency: form.currency,
      cashAccountId: form.cashAccountId,
      clearingAccountId: form.clearingAccountId,
      bankChargesAccountId: form.bankChargesAccountId,
      paymentFileFormat: form.paymentFileFormat,
      isActive: form.isActive,
    };
    setSaving(true);
    setError('');
    try {
      await (editing ? http.put(`/api/cm/bank-accounts/${editing.id}`, body) : http.post('/api/cm/bank-accounts', body));
      setDialog(false);
      toast.add({ severity: 'success', summary: 'Saved', detail: body.name });
      await load(legalEntityId);
    } catch (err) {
      setError(problemDetail(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="p-cm-bank-accounts">
      <style>{`
        .p-cm-bank-accounts .tag-stack { display: flex; flex-wrap: wrap; gap: .25rem; }
        .p-cm-bank-accounts .muted { font-size: .85rem; }
      `}</style>
      <PageHeader title="Bank accounts" subtitle={`${rows.length} accounts`}>
        {auth.can('CM.MANAGE') && (
          <UiButton icon="plus" label="New" disabled={!legalEntityId} onClick={() => open()} />
        )}
      </PageHeader>

      <div className="toolbar">
        <div className="field min-w-56">
          <label htmlFor="ba-le">Legal entity</label>
          <UiSelect
            inputId="ba-le"
            options={legalEntities}
            optionLabel="name"
            optionValue="id"
            filter
            value={legalEntityId}
            onChange={onLegalEntity}
            ariaLabel="Legal entity"
          />
        </div>
      </div>

      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Name</th>
              <th>Bank</th>
              <th>Account number</th>
              <th>IBAN</th>
              <th>Currency</th>
              <th>Cash account</th>
              <th>Clearing / charges</th>
              <th>Format</th>
              <th>Status</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={10}>
                  <EmptyState
                    title="No bank accounts"
                    message="Create a bank account for this legal entity to start reconciling."
                  />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr key={r.id}>
                  <td>
                    <b>{r.name}</b>
                  </td>
                  <td>{r.bankName}</td>
                  <td>{r.accountNumber}</td>
                  <td>{r.iban ?? ''}</td>
                  <td>{r.currency}</td>
                  <td>{r.cashAccountCode}</td>
                  <td>
                    <div className="tag-stack">
                      <span>{r.clearingAccountCode ?? '-'}</span> / <span>{r.bankChargesAccountCode ?? '-'}</span>
                    </div>
                  </td>
                  <td>{r.paymentFileFormat}</td>
                  <td>
                    <UiTag value={r.isActive ? 'Active' : 'Inactive'} severity={r.isActive ? 'success' : 'secondary'} />
                  </td>
                  <td className="actions">
                    {auth.can('CM.MANAGE') && (
                      <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit bank account" onClick={() => open(r)} />
                    )}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={`${editing ? 'Edit' : 'New'} bank account`}
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(680px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Save" icon="save" loading={saving} onClick={save} />
          </>
        }
      >
        <form id="baForm" className="form-grid cols-2" onSubmit={save}>
          <div className="field">
            <label htmlFor="ba-bank">
              Bank<span className="req">*</span>
            </label>
            <UiSelect
              inputId="ba-bank"
              value={form.bankId}
              onChange={v => setForm(f => ({ ...f, bankId: v }))}
              options={banks}
              optionLabel="name"
              optionValue="id"
              filter
              ariaLabel="Bank"
            />
          </div>

          <div className="field">
            <label htmlFor="ba-ent">
              Legal entity<span className="req">*</span>
            </label>
            <UiSelect
              inputId="ba-ent"
              value={form.legalEntityId}
              onChange={v => {
                setForm(f => ({ ...f, legalEntityId: v }));
                loadGl(v);
              }}
              options={legalEntities}
              optionLabel="name"
              optionValue="id"
              filter
              disabled={!!editing}
              ariaLabel="Legal entity"
            />
          </div>

          <div className="field">
            <label htmlFor="ba-name">
              Account name<span className="req">*</span>
            </label>
            <input
              id="ba-name"
              className={`ui-input ${touched && !form.name.trim() ? 'is-invalid' : ''}`.trim()}
              value={form.name}
              onChange={e => setForm(f => ({ ...f, name: e.target.value }))}
              maxLength={120}
            />
          </div>

          <div className="field">
            <label htmlFor="ba-no">
              Account number<span className="req">*</span>
            </label>
            <input
              id="ba-no"
              className={`ui-input ${touched && !form.accountNumber.trim() ? 'is-invalid' : ''}`.trim()}
              value={form.accountNumber}
              onChange={e => setForm(f => ({ ...f, accountNumber: e.target.value }))}
              maxLength={64}
            />
          </div>

          <div className="field">
            <label htmlFor="ba-iban">IBAN</label>
            <input
              id="ba-iban"
              className="ui-input"
              value={form.iban}
              onChange={e => setForm(f => ({ ...f, iban: e.target.value }))}
              maxLength={34}
              autoComplete="off"
            />
          </div>

          <div className="field">
            <label htmlFor="ba-ccy">
              Currency<span className="req">*</span>
            </label>
            <UiSelect
              inputId="ba-ccy"
              value={form.currency}
              onChange={v => setForm(f => ({ ...f, currency: v }))}
              options={currencies}
              optionLabel="code"
              optionValue="code"
              filter
              ariaLabel="Currency"
            />
          </div>

          <div className="field">
            <label htmlFor="ba-cash">
              Cash account<span className="req">*</span>
            </label>
            <UiSelect
              inputId="ba-cash"
              value={form.cashAccountId}
              onChange={v => setForm(f => ({ ...f, cashAccountId: v }))}
              options={glAccounts}
              optionLabel="code"
              optionValue="id"
              filter
              ariaLabel="Cash account"
            />
          </div>

          <div className="field">
            <label htmlFor="ba-clr">Clearing account</label>
            <UiSelect
              inputId="ba-clr"
              value={form.clearingAccountId}
              onChange={v => setForm(f => ({ ...f, clearingAccountId: v }))}
              options={glAccounts}
              optionLabel="code"
              optionValue="id"
              filter
              showClear
              ariaLabel="Clearing account"
            />
          </div>

          <div className="field">
            <label htmlFor="ba-chg">Bank charges account</label>
            <UiSelect
              inputId="ba-chg"
              value={form.bankChargesAccountId}
              onChange={v => setForm(f => ({ ...f, bankChargesAccountId: v }))}
              options={glAccounts}
              optionLabel="code"
              optionValue="id"
              filter
              showClear
              ariaLabel="Bank charges account"
            />
          </div>

          <div className="field">
            <label htmlFor="ba-fmt">
              Payment file format<span className="req">*</span>
            </label>
            <UiSelect
              inputId="ba-fmt"
              value={form.paymentFileFormat}
              onChange={v => setForm(f => ({ ...f, paymentFileFormat: v }))}
              options={FORMATS}
              optionLabel="label"
              optionValue="value"
              ariaLabel="Payment file format"
            />
          </div>

          <div className="field check">
            <UiCheckbox
              inputId="ba-active"
              binary
              checked={form.isActive}
              onChange={v => setForm(f => ({ ...f, isActive: v }))}
            />
            <label htmlFor="ba-active">Active</label>
          </div>
        </form>
        {!!editing && <p className="muted mt-3">The legal entity cannot be changed once the account exists.</p>}
        {error && <UiMessage severity="error">{error}</UiMessage>}
      </UiDialog>
    </div>
  );
}
