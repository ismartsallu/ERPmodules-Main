import { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiAutocomplete, UiButton, UiCheckbox, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { loadOus, searchSuppliers } from './pay-util';

/** Invoices that can be paid now. Tick the invoices of one supplier site and go to the payment workbench. */
export function Payables() {
  const toast = useToast();
  const navigate = useNavigate();
  const auth = useAuth();

  const [ous, setOus] = useState([]);
  const [ouId, setOuId] = useState(null);
  const [supplier, setSupplierState] = useState(null);
  const [found, setFound] = useState([]);
  const [payThrough, setPayThrough] = useState('');
  const [currency, setCurrency] = useState('');
  const [rows, setRows] = useState([]);
  const [selected, setSelected] = useState([]);
  const [loading, setLoading] = useState(false);

  const total = useMemo(() => rows.filter(r => selected.includes(r.invoiceId)).reduce((s, r) => s + r.openBalance, 0), [rows, selected]);

  const load = async (nextOuId = ouId, nextSupplier = supplier, nextPayThrough = payThrough, nextCurrency = currency) => {
    if (!nextOuId) return;
    const params = { ouId: String(nextOuId) };
    if (nextSupplier?.id) params.supplierId = String(nextSupplier.id);
    if (nextPayThrough) params.payThrough = nextPayThrough;
    if (nextCurrency.trim()) params.currency = nextCurrency.trim();
    setLoading(true);
    setSelected([]);
    try {
      setRows(await http.get('/api/ap/payables', { params }));
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load payables', detail: errorText(e) });
    }
    setLoading(false);
  };

  useEffect(() => {
    loadOus()
      .then(v => {
        setOus(v);
        const firstId = v[0]?.id ?? null;
        setOuId(firstId);
        load(firstId, null, '', '');
      })
      .catch(() => undefined);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const setSupplier = v => {
    const next = v && typeof v === 'object' ? v : null;
    setSupplierState(next);
    load(ouId, next, payThrough, currency);
  };

  const search = async q => {
    try {
      setFound(await searchSuppliers(q));
    } catch {
      setFound([]);
    }
  };

  /** A payment settles one supplier site in one currency: picking a row from another group starts a new selection. */
  const toggle = (r, on) => {
    const same = x => x.supplierId === r.supplierId && x.siteId === r.siteId && x.currency === r.currency;
    setSelected(prev => {
      const keep = rows.filter(x => prev.includes(x.invoiceId) && same(x)).map(x => x.invoiceId);
      return on ? [...keep, r.invoiceId] : keep.filter(id => id !== r.invoiceId);
    });
  };

  const pay = () => {
    const first = rows.find(r => r.invoiceId === selected[0]);
    if (!first) return;
    const params = new URLSearchParams({
      ou: String(first.operatingUnitId),
      supplier: String(first.supplierId),
      site: String(first.siteId),
      inv: selected.join(','),
    });
    navigate(`/ap/payments/new?${params.toString()}`);
  };

  return (
    <div className="p-ap-payments-payables">
      <style>{`.p-ap-payments-payables .muted { font-size: .8rem; }`}</style>
      <PageHeader title="Payables to pay" subtitle={`${rows.length} invoices`}>
        {auth.can('AP.PAY') && <UiButton icon="wallet" label="Pay selected" disabled={!selected.length} onClick={pay} />}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <UiSelect
          options={ous}
          optionLabel="code"
          optionValue="id"
          value={ouId}
          onChange={v => {
            setOuId(v);
            load(v, supplier, payThrough, currency);
          }}
          placeholder="Operating unit"
          ariaLabel="Operating unit"
        />
        <UiAutocomplete
          value={supplier}
          onChange={setSupplier}
          suggestions={found}
          optionLabel="label"
          forceSelection
          completeMethod={search}
          placeholder="Supplier"
          ariaLabel="Supplier"
        />
        <input
          className="ui-input"
          type="date"
          value={payThrough}
          onChange={e => {
            const v = e.target.value;
            setPayThrough(v);
            load(ouId, supplier, v, currency);
          }}
          aria-label="Due through date"
        />
        <input
          className="ui-input w-24"
          value={currency}
          onChange={e => setCurrency(e.target.value)}
          onBlur={() => load()}
          onKeyDown={e => e.key === 'Enter' && load()}
          placeholder="Currency"
          aria-label="Currency"
          maxLength={3}
        />
        <UiButton label="Refresh" icon="search" severity="secondary" outlined onClick={() => load()} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th></th>
              <th>Invoice</th>
              <th>Supplier</th>
              <th>Site</th>
              <th>Due</th>
              <th>Currency</th>
              <th className="num">Open balance</th>
              <th className="num">Discount</th>
              <th className="num">WHT</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={9}>
                  <EmptyState title="Nothing to pay" message="No payable invoices match the filters." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr key={r.invoiceId}>
                  <td>
                    <UiCheckbox binary checked={selected.includes(r.invoiceId)} onChange={v => toggle(r, v)} ariaLabel={`Select ${r.number}`} />
                  </td>
                  <td>
                    <b>{r.number}</b> <span className="muted">{r.supplierInvoiceNumber}</span>
                    {r.type !== 'Standard' && (
                      <>
                        {' '}
                        <UiTag value={r.type} severity="secondary" />
                      </>
                    )}
                  </td>
                  <td>{r.supplierName}</td>
                  <td>{r.siteCode}</td>
                  <td>{r.dueDate}</td>
                  <td>{r.currency}</td>
                  <td className="num">{fmtNumber(r.openBalance, '1.2-2')}</td>
                  <td className="num">
                    {r.discountAmount ? (
                      <>
                        {fmtNumber(r.discountAmount, '1.2-2')} <span className="muted">by {r.discountDate}</span>
                      </>
                    ) : null}
                  </td>
                  <td className="num">{fmtNumber(r.whtAmount, '1.2-2')}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      {selected.length > 0 && (
        <p className="muted">
          {selected.length} selected, total {fmtNumber(total, '1.2-2')}
        </p>
      )}
    </div>
  );
}
