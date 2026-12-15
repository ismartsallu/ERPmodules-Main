import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { loadOus, searchSuppliers, today } from '@/features/payables/payments/pay-util';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiAutocomplete, UiButton, UiCheckbox, UiMessage, UiSelect, UiTableWrap, UiTag, dt, fmtNumber, label, useToast } from '@/components/ui';

const GROUPINGS = [
  { label: 'Receipt (GRN)', value: 'Receipt' },
  { label: 'Supplier site', value: 'SupplierSite' },
];

/**
 * Receipt-to-invoice import (pay on receipt): bills goods received against standard POs as three-way-matched AP invoices at the PO price and tax.
 * Preview with the parameters, then run; every run (also the nightly one for pay-on-receipt sites) is kept with its results.
 */
export function ReceiptImportPage() {
  const toast = useToast();
  const [p, setP] = useState(() => ({
    operatingUnitId: null,
    receiptFrom: '',
    receiptTo: '',
    groupBy: 'Receipt',
    invoiceDate: '',
    glDate: today(),
    validate: true,
    payOnReceiptOnly: false,
  }));
  const [supplier, setSupplier] = useState(null);
  const [ous, setOus] = useState([]);
  const [suppliers, setSuppliers] = useState([]);
  const [candidates, setCandidates] = useState(null);
  const [detail, setDetail] = useState(null);
  const [runs, setRuns] = useState([]);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');

  const previewTotal = useMemo(() => (candidates ?? []).reduce((s, c) => s + c.amount, 0), [candidates]);

  const loadRuns = async () => {
    setRuns(await http.get('/api/ap/receipt-import/runs').catch(() => []));
  };

  useEffect(() => {
    loadOus()
      .then(o => setOus(o))
      .catch(() => {});
    loadRuns();
  }, []);

  const findSuppliers = async q => {
    setSuppliers(await searchSuppliers(q).catch(() => []));
  };

  const sev = s =>
    s === 'Completed' || s === 'Validated'
      ? 'success'
      : s === 'Error' || s === 'CompletedWithErrors'
        ? 'danger'
        : s === 'OnHold' || s === 'Draft'
          ? 'warn'
          : 'secondary';

  const body = () => ({
    ...p,
    supplierId: supplier?.id ?? null,
    receiptFrom: p.receiptFrom || null,
    receiptTo: p.receiptTo || null,
    invoiceDate: p.invoiceDate || null,
    glDate: p.glDate || null,
  });

  const preview = async () => {
    setError('');
    setBusy('preview');
    setDetail(null);
    try {
      setCandidates(await http.post('/api/ap/receipt-import/preview', body()));
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy('');
    }
  };

  const run = async () => {
    setError('');
    setBusy('run');
    try {
      const d = await http.post('/api/ap/receipt-import/runs', body());
      setDetail(d);
      setCandidates(null);
      toast.add({
        severity: d.run.errors ? 'warn' : 'success',
        summary: `Run ${d.run.number}`,
        detail: `${d.run.invoicesCreated} invoices created, ${d.run.errors} errors.`,
      });
      await loadRuns();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy('');
    }
  };

  const open = async id => {
    try {
      setDetail(await http.get(`/api/ap/receipt-import/runs/${id}`));
      setCandidates(null);
    } catch (e) {
      setError(errorText(e));
    }
  };

  const setField = (k, v) => setP(prev => ({ ...prev, [k]: v }));

  return (
    <div className="p-ap-invoices-receipt-import">
      <style>{`.p-ap-invoices-receipt-import .muted { font-size: .8rem; color: var(--ui-text-muted); } .p-ap-invoices-receipt-import tr.clickable { cursor: pointer; }`}</style>
      <PageHeader title="Receipt invoice import" subtitle="Create AP invoices from goods receipts (GRN) without a supplier invoice" />

      <section className="surface-card">
        <h3 className="card-title">Parameters</h3>
        <div className="form-grid">
          <div className="field">
            <label htmlFor="ri-ou">Operating unit</label>
            <UiSelect
              inputId="ri-ou"
              options={ous}
              optionLabel="code"
              optionValue="id"
              value={p.operatingUnitId}
              onChange={v => setField('operatingUnitId', v)}
              showClear
              placeholder="All my operating units"
            />
          </div>
          <div className="field">
            <label htmlFor="ri-sup">Supplier</label>
            <UiAutocomplete
              inputId="ri-sup"
              value={supplier}
              onChange={v => setSupplier(v && typeof v === 'object' ? v : null)}
              suggestions={suppliers}
              optionLabel="label"
              forceSelection
              completeMethod={findSuppliers}
              placeholder="All suppliers"
              ariaLabel="Supplier"
            />
          </div>
          <div className="field">
            <label htmlFor="ri-from">Receipt date from</label>
            <input className="ui-input" id="ri-from" type="date" value={p.receiptFrom} onChange={e => setField('receiptFrom', e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="ri-to">Receipt date to</label>
            <input className="ui-input" id="ri-to" type="date" value={p.receiptTo} onChange={e => setField('receiptTo', e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="ri-group">One invoice per</label>
            <UiSelect
              inputId="ri-group"
              options={GROUPINGS}
              optionLabel="label"
              optionValue="value"
              value={p.groupBy}
              onChange={v => setField('groupBy', v)}
            />
          </div>
          <div className="field">
            <label htmlFor="ri-inv">Invoice date</label>
            <input className="ui-input" id="ri-inv" type="date" value={p.invoiceDate} onChange={e => setField('invoiceDate', e.target.value)} />
            <small className="muted">Empty = the receipt date</small>
          </div>
          <div className="field">
            <label htmlFor="ri-gl">GL date</label>
            <input className="ui-input" id="ri-gl" type="date" value={p.glDate} onChange={e => setField('glDate', e.target.value)} />
          </div>
          <div className="field check">
            <UiCheckbox inputId="ri-val" binary checked={p.validate} onChange={v => setField('validate', v)} />
            <label htmlFor="ri-val">Validate the invoices</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="ri-por" binary checked={p.payOnReceiptOnly} onChange={v => setField('payOnReceiptOnly', v)} />
            <label htmlFor="ri-por">Only pay-on-receipt supplier sites</label>
          </div>
        </div>
        <div className="toolbar mt-3">
          <UiButton label="Preview" icon="search" severity="secondary" loading={busy === 'preview'} onClick={preview} />
          <UiButton label="Run import" icon="play" loading={busy === 'run'} disabled={!!busy} onClick={run} />
        </div>
        <p className="muted mb-0">
          Each delivered receipt line is billed once at the PO price and tax code; quantities already invoiced, by hand or by an earlier run, are left
          out. Pay-on-receipt sites (set on the supplier site) are also imported automatically every night.
        </p>
        {error && <UiMessage severity="error">{error}</UiMessage>}
      </section>

      {candidates && (
        <section className="surface-card">
          <h3 className="card-title">
            Preview: {candidates.length} receipt line{candidates.length === 1 ? '' : 's'} · {fmtNumber(previewTotal, '1.2-2')} before VAT
          </h3>
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Receipt</th>
                  <th>Date</th>
                  <th>Supplier</th>
                  <th>PO / line</th>
                  <th>Description</th>
                  <th className="num">Qty</th>
                  <th className="num">Price</th>
                  <th className="num">Amount</th>
                </tr>
              </thead>
              <tbody>
                {candidates.length === 0 ? (
                  <tr>
                    <td colSpan={8}>
                      <EmptyState title="Nothing to import" message="No delivered receipt lines are waiting for an invoice with these parameters." />
                    </td>
                  </tr>
                ) : (
                  candidates.map(x => (
                    <tr key={x.transactionId}>
                      <td>{x.receiptNumber}</td>
                      <td>{x.receiptDate}</td>
                      <td>{x.supplierName}</td>
                      <td>
                        {x.poNumber} / {x.poLineNumber}
                      </td>
                      <td>{x.description}</td>
                      <td className="num">{fmtNumber(x.quantity, '1.0-4')}</td>
                      <td className="num">{fmtNumber(x.unitPrice, '1.2-4')}</td>
                      <td className="num">
                        {x.currency} {fmtNumber(x.amount, '1.2-2')}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </section>
      )}

      {detail && (
        <section className="surface-card">
          <h3 className="card-title">
            Run {detail.run.number}: <UiTag value={detail.run.status} severity={sev(detail.run.status)} /> · {detail.run.invoicesCreated} invoices,{' '}
            {detail.run.errors} errors
          </h3>
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Supplier</th>
                  <th>Receipts</th>
                  <th className="num">Lines</th>
                  <th className="num">Amount</th>
                  <th>Invoice</th>
                  <th>Status</th>
                  <th>Message</th>
                </tr>
              </thead>
              <tbody>
                {detail.results.length === 0 ? (
                  <tr>
                    <td colSpan={7}>
                      <EmptyState title="Nothing was imported" message="No receipt lines matched the parameters." />
                    </td>
                  </tr>
                ) : (
                  detail.results.map(r => (
                    <tr key={r.id}>
                      <td>{r.supplierName}</td>
                      <td>{r.receipts}</td>
                      <td className="num">{r.lines}</td>
                      <td className="num">
                        {r.currency} {fmtNumber(r.amount, '1.2-2')}
                      </td>
                      <td>
                        {r.invoiceId && (
                          <>
                            <Link to={`/ap/invoices/${r.invoiceId}`}>{r.invoiceNumber}</Link>{' '}
                            <span className="muted">{r.supplierInvoiceNumber}</span>
                          </>
                        )}
                      </td>
                      <td>
                        <UiTag value={label(r.status)} severity={sev(r.status)} />
                      </td>
                      <td>{r.message ?? ''}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </section>
      )}

      <section className="surface-card">
        <h3 className="card-title">Import runs</h3>
        <UiTableWrap>
          <table className="ui-table">
            <thead>
              <tr>
                <th>Run</th>
                <th>Started</th>
                <th>Type</th>
                <th>Receipts</th>
                <th>Per</th>
                <th>Status</th>
                <th className="num">Invoices</th>
                <th className="num">Errors</th>
                <th className="num">Total</th>
              </tr>
            </thead>
            <tbody>
              {runs.length === 0 ? (
                <tr>
                  <td colSpan={9}>
                    <EmptyState title="No runs yet" />
                  </td>
                </tr>
              ) : (
                runs.map(r => (
                  <tr key={r.id} className="clickable" tabIndex={0} onClick={() => open(r.id)} onKeyDown={e => e.key === 'Enter' && open(r.id)}>
                    <td>{r.number}</td>
                    <td>{dt(r.createdAt)}</td>
                    <td>{r.automatic ? 'Nightly' : 'Manual'}</td>
                    <td>{r.receiptFrom || r.receiptTo ? `${r.receiptFrom ?? '…'} to ${r.receiptTo ?? '…'}` : 'Any date'}</td>
                    <td>{label(r.groupBy)}</td>
                    <td>
                      <UiTag value={label(r.status)} severity={sev(r.status)} />
                    </td>
                    <td className="num">{r.invoicesCreated}</td>
                    <td className="num">{r.errors}</td>
                    <td className="num">{fmtNumber(r.totalAmount, '1.2-2')}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </UiTableWrap>
      </section>
    </div>
  );
}
