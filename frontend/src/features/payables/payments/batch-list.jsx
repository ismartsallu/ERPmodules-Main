import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiAutocomplete, UiButton, UiDialog, UiMessage, UiSelect, UiTableWrap, UiTag, label, useToast } from '@/components/ui';
import { METHODS, batchSeverity, loadBanks, loadOus, searchSuppliers, today } from './pay-util';

/** Payment batches plus the "new batch" selection dialog (step 1 of the wizard; review and confirm happen on the batch page). */
export function BatchList() {
  const toast = useToast();
  const navigate = useNavigate();
  const auth = useAuth();

  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [newOpen, setNewOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [ous, setOus] = useState([]);
  const [banks, setBanks] = useState([]);
  const [found, setFound] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [bankId, setBankId] = useState(null);
  const [method, setMethod] = useState('BankTransfer');
  const [paymentDate, setPaymentDate] = useState(() => today());
  const [payThrough, setPayThrough] = useState(() => today());
  const [supplier, setSupplier] = useState(null);

  const load = async () => {
    setLoading(true);
    try {
      setRows((await http.get('/api/ap/payment-batches')).rows);
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load batches', detail: errorText(e) });
    }
    setLoading(false);
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const open = id => navigate('/ap/payment-batches/' + id);

  const setOu = async id => {
    setOuId(id);
    setBanks([]);
    setBankId(null);
    if (id) {
      try {
        const b = await loadBanks(id);
        setBanks(b);
        setBankId(b[0]?.id ?? null);
      } catch (e) {
        setError(errorText(e));
      }
    }
  };

  const openNew = async () => {
    setError('');
    setNewOpen(true);
    if (!ous.length) {
      try {
        const v = await loadOus();
        setOus(v);
        if (v[0]) setOu(v[0].id);
      } catch {
        /* shown empty */
      }
    }
  };

  const search = async q => {
    try {
      setFound(await searchSuppliers(q));
    } catch {
      setFound([]);
    }
  };

  const create = async () => {
    setBusy(true);
    setError('');
    try {
      const r = await http.post('/api/ap/payment-batches', {
        ouId,
        bankAccountId: bankId,
        method,
        paymentDate,
        payThroughDate: payThrough,
        supplierId: supplier?.id ?? null,
      });
      setNewOpen(false);
      open(r.batch.id);
    } catch (e) {
      setError(errorText(e));
    }
    setBusy(false);
  };

  return (
    <div className="p-ap-payments-batch-list">
      <style>{`.p-ap-payments-batch-list tr.clickable { cursor: pointer; }`}</style>
      <PageHeader title="Payment batches" subtitle={`${rows.length} batches`}>
        {auth.can('AP.PAY') && <UiButton icon="plus" label="New batch" onClick={openNew} />}
      </PageHeader>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Status</th>
              <th>Method</th>
              <th>Payment date</th>
              <th>Pay through</th>
              <th>Bank account</th>
              <th>Invoices</th>
              <th>Payments</th>
              <th>File</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="No batches" message="Create a batch to pay many suppliers at once." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr key={r.id} className="clickable" tabIndex={0} onClick={() => open(r.id)} onKeyDown={e => e.key === 'Enter' && open(r.id)}>
                  <td>
                    <b>{r.number}</b>
                  </td>
                  <td>
                    <UiTag value={r.status} severity={batchSeverity(r.status)} />
                  </td>
                  <td>{label(r.method)}</td>
                  <td>{r.paymentDate}</td>
                  <td>{r.payThroughDate}</td>
                  <td>{r.bankAccountName}</td>
                  <td>{r.invoices}</td>
                  <td>{r.payments}</td>
                  <td>{r.fileName}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header="New payment batch"
        visible={newOpen}
        onVisibleChange={setNewOpen}
        width="min(36rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setNewOpen(false)} />
            <UiButton label="Select invoices" icon="check" loading={busy} disabled={!ouId || !bankId || !payThrough} onClick={create} />
          </>
        }
      >
        {error && <UiMessage severity="error">{error}</UiMessage>}
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="nb-ou">Operating unit</label>
            <UiSelect
              inputId="nb-ou"
              options={ous}
              optionLabel="code"
              optionValue="id"
              value={ouId}
              onChange={setOu}
              ariaLabel="Operating unit"
            />
          </div>
          <div className="field">
            <label htmlFor="nb-bank">Bank account</label>
            <UiSelect
              inputId="nb-bank"
              options={banks}
              optionLabel="name"
              optionValue="id"
              value={bankId}
              onChange={setBankId}
              ariaLabel="Bank account"
            />
          </div>
          <div className="field">
            <label htmlFor="nb-method">Method</label>
            <UiSelect inputId="nb-method" options={METHODS} value={method} onChange={setMethod} ariaLabel="Payment method" />
          </div>
          <div className="field">
            <label htmlFor="nb-date">Payment date</label>
            <input id="nb-date" className="ui-input" type="date" value={paymentDate} onChange={e => setPaymentDate(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="nb-through">Pay invoices due through</label>
            <input id="nb-through" className="ui-input" type="date" value={payThrough} onChange={e => setPayThrough(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="nb-sup">Supplier (optional)</label>
            <UiAutocomplete
              inputId="nb-sup"
              value={supplier}
              onChange={v => setSupplier(v && typeof v === 'object' ? v : null)}
              suggestions={found}
              optionLabel="label"
              forceSelection
              completeMethod={search}
              placeholder="All suppliers"
              ariaLabel="Supplier"
            />
          </div>
        </div>
      </UiDialog>
    </div>
  );
}
