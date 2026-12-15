import { useEffect, useMemo, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiAutocomplete, UiButton, UiCheckbox, UiMessage, UiNumber, UiSelect, fmtNumber, useToast } from '@/components/ui';
import { METHODS, calcPortion, loadBanks, loadOus, r2, searchSuppliers, today } from './pay-util';

/** Payment workbench: one manual payment to one supplier site, with WHT and discount previewed per invoice. */
export function PaymentNew() {
  const toast = useToast();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [supplier, setSupplierState] = useState(null);
  const [found, setFound] = useState([]);
  const [banks, setBanks] = useState([]);
  const [bankId, setBankId] = useState(null);
  const [method, setMethod] = useState('BankTransfer');
  const [date, setDate] = useState(() => today());
  const [picks, setPicks] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [siteId, setSiteId] = useState(null);

  const calc = p => calcPortion(p.row, p.amount, date);

  const totals = useMemo(() => {
    const on = picks.filter(p => p.on);
    const c = on.map(p => calcPortion(p.row, p.amount, date));
    return {
      gross: r2(on.reduce((s, p) => s + p.amount, 0)),
      wht: r2(c.reduce((s, x) => s + x.wht, 0)),
      disc: r2(c.reduce((s, x) => s + x.disc, 0)),
      cash: r2(c.reduce((s, x) => s + x.cash, 0)),
    };
  }, [picks, date]);

  const canSave = !!bankId && picks.some(p => p.on) && totals.cash > 0;

  const loadRows = async (ou, supId, preselect, targetSiteId) => {
    try {
      let rows = await http.get('/api/ap/payables', { params: { ouId: String(ou), supplierId: String(supId) } });
      if (targetSiteId) rows = rows.filter(r => r.siteId === targetSiteId);
      setPicks(rows.map(row => ({ row, on: preselect.includes(row.invoiceId), amount: row.openBalance })));
    } catch (e) {
      setError(errorText(e));
    }
  };

  const setOu = async id => {
    setOuId(id);
    setBanks([]);
    setBankId(null);
    setPicks([]);
    if (!id) return;
    try {
      const b = await loadBanks(id);
      setBanks(b);
      setBankId(b[0]?.id ?? null);
    } catch {
      /* no access */
    }
    if (supplier) loadRows(id, supplier.id, [], siteId);
  };

  useEffect(() => {
    const ou = Number(searchParams.get('ou')) || null;
    const sup = Number(searchParams.get('supplier')) || null;
    const inv = (searchParams.get('inv') ?? '').split(',').filter(Boolean).map(Number);
    const site = Number(searchParams.get('site')) || null;
    setSiteId(site);
    loadOus()
      .then(v => {
        setOus(v);
        if (!ou && v[0]) setOu(v[0].id);
      })
      .catch(() => undefined);
    if (ou) {
      setOuId(ou);
      loadBanks(ou)
        .then(b => {
          setBanks(b);
          setBankId(b[0]?.id ?? null);
        })
        .catch(() => undefined);
    }
    if (ou && sup) {
      setSupplierState({ id: sup, label: 'Supplier #' + sup });
      loadRows(ou, sup, inv, site);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const patch = (i, v) => setPicks(a => a.map((x, n) => (n === i ? { ...x, ...v } : x)));

  const search = async q => {
    try {
      setFound(await searchSuppliers(q));
    } catch {
      setFound([]);
    }
  };

  const setSupplier = v => {
    const s = v && typeof v === 'object' ? v : null;
    setSupplierState(s);
    setSiteId(null);
    setPicks([]);
    if (s && ouId) loadRows(ouId, s.id, [], null);
  };

  const save = async () => {
    const on = picks.filter(p => p.on);
    const first = on[0].row;
    if (on.some(p => p.row.siteId !== first.siteId || p.row.currency !== first.currency)) {
      setError('Select invoices of one supplier site and one currency.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      const r = await http.post('/api/ap/payments', {
        bankAccountId: bankId,
        supplierId: first.supplierId,
        siteId: first.siteId,
        method,
        paymentDate: date,
        invoices: on.map(p => ({ invoiceId: p.row.invoiceId, amount: p.amount })),
      });
      toast.add({ severity: 'success', summary: 'Payment created' });
      navigate('/ap/payments/' + r.id);
    } catch (e) {
      setError(errorText(e));
    }
    setBusy(false);
  };

  return (
    <div className="p-ap-payments-new">
      <style>{`
        .p-ap-payments-new .muted { font-size: .8rem; }
        .p-ap-payments-new .totals { margin-inline-start: auto; width: 20rem; max-width: 100%; }
        .p-ap-payments-new .totals div { display: flex; justify-content: space-between; padding: .2rem 0; }
        .p-ap-payments-new .totals .grand { border-top: 1px solid var(--ui-border); font-weight: 700; }
        .p-ap-payments-new .lines { overflow-x: auto; }
      `}</style>
      <PageHeader title="New payment" subtitle="Pay invoices of one supplier site" />
      {error && <UiMessage severity="error">{error}</UiMessage>}
      <div className="surface-card">
        <div className="form-grid">
          <div className="field">
            <label htmlFor="pn-ou">Operating unit</label>
            <UiSelect
              inputId="pn-ou"
              options={ous}
              optionLabel="code"
              optionValue="id"
              value={ouId}
              onChange={setOu}
              ariaLabel="Operating unit"
            />
          </div>
          <div className="field">
            <label htmlFor="pn-sup">Supplier</label>
            <UiAutocomplete
              inputId="pn-sup"
              value={supplier}
              onChange={setSupplier}
              suggestions={found}
              optionLabel="label"
              forceSelection
              completeMethod={search}
              placeholder="Search supplier"
              ariaLabel="Supplier"
            />
          </div>
          <div className="field">
            <label htmlFor="pn-bank">Bank account</label>
            <UiSelect
              inputId="pn-bank"
              options={banks}
              optionLabel="name"
              optionValue="id"
              value={bankId}
              onChange={setBankId}
              ariaLabel="Bank account"
            />
          </div>
          <div className="field">
            <label htmlFor="pn-method">Method</label>
            <UiSelect inputId="pn-method" options={METHODS} value={method} onChange={setMethod} ariaLabel="Payment method" />
          </div>
          <div className="field">
            <label htmlFor="pn-date">Payment date</label>
            <input id="pn-date" className="ui-input" type="date" value={date} onChange={e => setDate(e.target.value)} />
          </div>
        </div>
      </div>
      <div className="surface-card lines">
        <div className="ui-table-wrap">
          <table className="ui-table">
            <thead>
              <tr>
                <th></th>
                <th>Invoice</th>
                <th>Site</th>
                <th>Due</th>
                <th>Cur</th>
                <th className="num">Open</th>
                <th className="num">Pay amount</th>
                <th className="num">WHT</th>
                <th className="num">Discount</th>
                <th className="num">Cash</th>
              </tr>
            </thead>
            <tbody>
              {picks.length === 0 ? (
                <tr>
                  <td colSpan={10} className="muted">
                    Choose an operating unit and supplier to list the payable invoices.
                  </td>
                </tr>
              ) : (
                picks.map((p, i) => {
                  const c = calc(p);
                  return (
                    <tr key={p.row.invoiceId}>
                      <td>
                        <UiCheckbox binary checked={p.on} onChange={v => patch(i, { on: v })} ariaLabel={`Pay ${p.row.number}`} />
                      </td>
                      <td>
                        <b>{p.row.number}</b> <span className="muted">{p.row.supplierInvoiceNumber}</span>
                      </td>
                      <td>{p.row.siteCode}</td>
                      <td>{p.row.dueDate}</td>
                      <td>{p.row.currency}</td>
                      <td className="num">{fmtNumber(p.row.openBalance, '1.2-2')}</td>
                      <td className="num">
                        <UiNumber
                          value={p.amount}
                          onChange={v => patch(i, { amount: v ?? 0 })}
                          maxFractionDigits={2}
                          disabled={!p.on}
                          ariaLabel="Amount to pay"
                        />
                      </td>
                      <td className="num">{fmtNumber(c.wht, '1.2-2')}</td>
                      <td className="num">{fmtNumber(c.disc, '1.2-2')}</td>
                      <td className="num">{fmtNumber(c.cash, '1.2-2')}</td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
        <div className="totals">
          <div>
            <span>Gross</span>
            <span>{fmtNumber(totals.gross, '1.2-2')}</span>
          </div>
          <div>
            <span>WHT withheld</span>
            <span>{fmtNumber(totals.wht, '1.2-2')}</span>
          </div>
          <div>
            <span>Discount taken</span>
            <span>{fmtNumber(totals.disc, '1.2-2')}</span>
          </div>
          <div className="grand">
            <span>Cash to pay</span>
            <span>{fmtNumber(totals.cash, '1.2-2')}</span>
          </div>
        </div>
        <UiButton icon="wallet" label="Create payment" loading={busy} disabled={!canSave} onClick={save} />
      </div>
    </div>
  );
}
