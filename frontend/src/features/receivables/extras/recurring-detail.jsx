import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiAutocomplete, UiButton, UiMessage, UiNumber, UiSelect, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { recurringSeverity } from './recurring-list';

const FREQUENCIES = [
  { label: 'Monthly', value: 'Monthly' },
  { label: 'Quarterly', value: 'Quarterly' },
  { label: 'Semi-annual', value: 'SemiAnnual' },
  { label: 'Yearly', value: 'Yearly' },
];

const blank = () => ({ type: 'Misc', description: '', quantity: 1, unitPrice: null, taxCode: null });

/** Recurring billing template: header, lines, schedule, generated invoices; pause / resume / end and Generate now. */
export function RecurringDetail() {
  const toast = useToast();
  const { id: paramId } = useParams();
  const navigate = useNavigate();
  const auth = useAuth();
  const id = paramId ? Number(paramId) : null;

  const [detail, setDetail] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [ous, setOus] = useState([]);
  const [terms, setTerms] = useState([]);
  const [currencies, setCurrencies] = useState([]);
  const [vatCodes, setVatCodes] = useState(['VAT15', 'VAT0', 'EXEMPT']);
  const [ouId, setOuId] = useState(null);
  const [customer, setCustomer] = useState(null);
  const [found, setFound] = useState([]);
  const [sites, setSites] = useState([]);
  const [lines, setLines] = useState([blank()]);

  const [name, setName] = useState('');
  const [contractReference, setContractReference] = useState('');
  const [description, setDescription] = useState('');
  const [currency, setCurrency] = useState(null);
  const [paymentTermId, setPaymentTermId] = useState(null);
  const [siteId, setSiteId] = useState(null);
  const [frequency, setFrequency] = useState('Monthly');
  const [startDate, setStartDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [endDate, setEndDate] = useState('');
  const [maxOccurrences, setMaxOccurrences] = useState(null);

  const billSites = useMemo(() => sites.filter(s => s.isBillTo), [sites]);
  const net = useMemo(() => lines.reduce((a, l) => a + (l.quantity ?? 0) * (l.unitPrice ?? 0), 0), [lines]);
  const editable = useMemo(() => detail?.status !== 'Ended' && auth.can('AR.TXN_ENTER'), [detail, auth]);
  /** Once invoices exist the identity of the contract (unit, customer, schedule) is fixed. */
  const locked = useMemo(() => !editable || (detail?.generatedCount ?? 0) > 0, [editable, detail]);

  const loadSites = useCallback(async (c, ou) => {
    if (!c) return;
    setSites(await http.get(`/api/ar/customers/${c.id}/sites/options`, { params: ou ? { ouId: String(ou) } : {} }));
  }, []);

  const setCustomerVal = useCallback(
    async (v, ou) => {
      const c = v && typeof v === 'object' ? v : null;
      setCustomer(c);
      setSites([]);
      setSiteId(null);
      if (c) await loadSites(c, ou);
    },
    [loadSites],
  );

  const load = useCallback(
    async targetId => {
      try {
        const d = await http.get('/api/ar/recurring/' + targetId);
        setDetail(d);
        breadcrumbService.setDetail(d.name);
        setOuId(d.ouId);
        setName(d.name);
        setContractReference(d.contractReference ?? '');
        setDescription(d.description ?? '');
        setCurrency(d.currency);
        setPaymentTermId(d.paymentTermId);
        setFrequency(d.frequency);
        setStartDate(d.startDate);
        setEndDate(d.endDate ?? '');
        setMaxOccurrences(d.maxOccurrences);
        setLines(d.lines.map(l => ({ type: l.type, description: l.description, quantity: l.quantity, unitPrice: l.unitPrice, taxCode: l.taxCode })));
        await setCustomerVal(
          { id: d.customerId, number: d.customerNumber, name: d.customerName, label: `${d.customerNumber} - ${d.customerName}` },
          d.ouId,
        );
        setSiteId(d.billToSiteId);
      } catch (e) {
        setError(errorText(e));
      }
    },
    [setCustomerVal],
  );

  useEffect(() => {
    const get = (url, set) => http.get(url).then(set).catch(() => {});
    get('/api/org/operating-units', v => {
      setOus(v);
      if (!paramId && v.length === 1) setOuId(v[0].id);
    });
    get('/api/org/currencies', v => setCurrencies(v.map(c => c.code)));
    get('/api/po/payment-terms', setTerms);
    get('/api/tax/codes', v => {
      const c = v.filter(x => x.taxType === 'Vat').map(x => x.code);
      if (c.length) setVatCodes(c);
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (id) {
      load(id);
    } else {
      setDetail(null);
      setError('');
      setLines([blank()]);
      setName('');
      setContractReference('');
      setDescription('');
      setCurrency(null);
      setPaymentTermId(null);
      setSiteId(null);
      setCustomer(null);
      setSites([]);
      setFrequency('Monthly');
      setStartDate(new Date().toISOString().slice(0, 10));
      setEndDate('');
      setMaxOccurrences(null);
      breadcrumbService.setDetail(null);
    }
  }, [id, load]);

  const patch = (i, p) => setLines(ls => ls.map((l, n) => (n === i ? { ...l, ...p } : l)));
  const add = () => setLines(ls => [...ls, blank()]);
  const remove = i => setLines(ls => (ls.length > 1 ? ls.filter((_, n) => n !== i) : ls));

  const setOu = nextOuId => {
    setOuId(nextOuId);
    if (customer) loadSites(customer, nextOuId);
  };

  const search = async q => {
    try {
      const r = await http.get('/api/ar/customers/options', { params: { q, take: '15' } });
      setFound(r.map(c => ({ ...c, label: `${c.number} - ${c.name}` })));
    } catch {
      setFound([]);
    }
  };

  const save = async () => {
    setError('');
    if (!name.trim() || !customer || !ouId) {
      setError('Name, operating unit and customer are required.');
      return;
    }
    const body = {
      name: name.trim(),
      contractReference: contractReference.trim() || null,
      operatingUnitId: ouId,
      customerId: customer.id,
      billToSiteId: siteId,
      currency,
      paymentTermId,
      frequency,
      startDate,
      endDate: endDate || null,
      maxOccurrences,
      description: description.trim() || null,
      lines: lines.map(l => ({
        type: l.type,
        description: l.description,
        quantity: l.quantity ?? 0,
        unitPrice: l.unitPrice ?? 0,
        taxCode: l.taxCode,
      })),
    };
    setBusy(true);
    try {
      const r = await (id ? http.put('/api/ar/recurring/' + id, body) : http.post('/api/ar/recurring', body));
      toast.add({ severity: 'success', summary: 'Template saved' });
      if (id) await load(id);
      else navigate('/ar/recurring/' + r.id);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const action = async a => {
    setBusy(true);
    try {
      await http.post(`/api/ar/recurring/${id}/${a}`, {});
      await load(id);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const generateNow = async () => {
    setBusy(true);
    try {
      const g = await http.post('/api/ar/recurring/generate', {
        asOf: new Date().toISOString().slice(0, 10),
        templateId: id,
      });
      const err = g.results.find(r => r.error)?.error;
      toast.add({
        severity: err ? 'error' : 'success',
        summary: `${g.created} invoice(s) generated`,
        detail: err ?? undefined,
        life: err ? 8000 : 3000,
      });
      await load(id);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="p-ar-extras-recurring-detail">
      <style>{`
        .p-ar-extras-recurring-detail .bar { display: flex; flex-wrap: wrap; gap: .5rem; margin-top: 1rem; }
        .p-ar-extras-recurring-detail .min-desc { min-width: 14rem; }
        .p-ar-extras-recurring-detail .min-num { min-width: 7rem; }
      `}</style>
      <PageHeader title={id ? (detail?.name ?? 'Recurring template') : 'New recurring template'} subtitle={detail?.customerName ?? ''}>
        {detail && <UiTag value={detail.status} severity={recurringSeverity(detail.status)} />}
      </PageHeader>
      {error && <UiMessage severity="error">{error}</UiMessage>}
      {detail?.status === 'Ended' && (
        <UiMessage severity="info">This template has ended and can no longer be changed.</UiMessage>
      )}

      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="rt-name">
              Name<span className="req">*</span>
            </label>
            <input
              id="rt-name"
              className="ui-input"
              maxLength={150}
              value={name}
              onChange={e => setName(e.target.value)}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="rt-contract">Contract reference</label>
            <input
              id="rt-contract"
              className="ui-input"
              maxLength={100}
              value={contractReference}
              onChange={e => setContractReference(e.target.value)}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="rt-ou">
              Operating unit<span className="req">*</span>
            </label>
            <UiSelect
              inputId="rt-ou"
              options={ous}
              optionLabel="code"
              optionValue="id"
              value={ouId}
              onChange={setOu}
              disabled={locked}
              ariaLabel="Operating unit"
            />
          </div>
          <div className="field">
            <label htmlFor="rt-cust">
              Customer<span className="req">*</span>
            </label>
            <UiAutocomplete
              inputId="rt-cust"
              value={customer}
              onChange={v => setCustomerVal(v, ouId)}
              suggestions={found}
              optionLabel="label"
              forceSelection
              completeMethod={search}
              disabled={locked}
              placeholder="Search customer"
              ariaLabel="Customer"
            />
          </div>
          <div className="field">
            <label htmlFor="rt-site">Bill-to site</label>
            <UiSelect
              inputId="rt-site"
              options={billSites}
              optionLabel="code"
              optionValue="id"
              value={siteId}
              onChange={setSiteId}
              disabled={!editable}
              placeholder="Customer primary"
              ariaLabel="Bill-to site"
            />
          </div>
          <div className="field">
            <label htmlFor="rt-term">Payment term</label>
            <UiSelect
              inputId="rt-term"
              options={terms}
              optionLabel="name"
              optionValue="id"
              value={paymentTermId}
              onChange={setPaymentTermId}
              showClear
              disabled={!editable}
              placeholder="Customer default"
              ariaLabel="Payment term"
            />
          </div>
          <div className="field">
            <label htmlFor="rt-cur">Currency</label>
            <UiSelect
              inputId="rt-cur"
              options={currencies}
              value={currency}
              onChange={setCurrency}
              showClear
              disabled={locked}
              placeholder="Customer currency"
              ariaLabel="Currency"
            />
          </div>
          <div className="field">
            <label htmlFor="rt-freq">Frequency</label>
            <UiSelect
              inputId="rt-freq"
              options={FREQUENCIES}
              optionLabel="label"
              optionValue="value"
              value={frequency}
              onChange={setFrequency}
              disabled={locked}
              ariaLabel="Frequency"
            />
          </div>
          <div className="field">
            <label htmlFor="rt-start">
              First run date<span className="req">*</span>
            </label>
            <input
              id="rt-start"
              className="ui-input"
              type="date"
              value={startDate}
              onChange={e => setStartDate(e.target.value)}
              disabled={locked}
            />
          </div>
          <div className="field">
            <label htmlFor="rt-end">End date</label>
            <input
              id="rt-end"
              className="ui-input"
              type="date"
              value={endDate}
              onChange={e => setEndDate(e.target.value)}
              disabled={!editable}
            />
          </div>
          <div className="field">
            <label htmlFor="rt-max">Maximum invoices</label>
            <UiNumber
              inputId="rt-max"
              value={maxOccurrences}
              onChange={setMaxOccurrences}
              min={1}
              maxFractionDigits={0}
              disabled={!editable}
              ariaLabel="Maximum invoices"
            />
          </div>
          <div className="field span-all">
            <label htmlFor="rt-desc">Description</label>
            <input
              id="rt-desc"
              className="ui-input"
              maxLength={500}
              value={description}
              onChange={e => setDescription(e.target.value)}
              disabled={!editable}
            />
          </div>
        </div>
      </div>

      <div className="surface-card mt-4">
        <h3 className="card-title">Lines</h3>
        <UiTableWrap maxHeight="none">
          <table className="ui-table">
            <thead>
              <tr>
                <th>#</th>
                <th>Description</th>
                <th className="num">Qty</th>
                <th className="num">Unit price</th>
                <th>Tax code</th>
                <th className="num">Net</th>
                <th className="actions"></th>
              </tr>
            </thead>
            <tbody>
              {lines.length === 0 ? (
                <tr>
                  <td colSpan={7} className="text-muted">
                    Add a line.
                  </td>
                </tr>
              ) : (
                lines.map((l, i) => (
                  <tr key={i}>
                    <td>{i + 1}</td>
                    <td className="min-desc">
                      <input
                        className="ui-input"
                        maxLength={500}
                        value={l.description}
                        onChange={e => patch(i, { description: e.target.value })}
                        disabled={!editable}
                        aria-label="Line description"
                      />
                    </td>
                    <td className="num min-num">
                      <UiNumber
                        value={l.quantity}
                        onChange={v => patch(i, { quantity: v })}
                        min={0}
                        maxFractionDigits={4}
                        disabled={!editable}
                        ariaLabel="Quantity"
                      />
                    </td>
                    <td className="num min-num">
                      <UiNumber
                        value={l.unitPrice}
                        onChange={v => patch(i, { unitPrice: v })}
                        min={0}
                        maxFractionDigits={6}
                        disabled={!editable}
                        ariaLabel="Unit price"
                      />
                    </td>
                    <td>
                      <UiSelect
                        options={vatCodes}
                        value={l.taxCode}
                        onChange={v => patch(i, { taxCode: v })}
                        showClear
                        placeholder="Default"
                        disabled={!editable}
                        ariaLabel="Tax code"
                      />
                    </td>
                    <td className="num">{fmtNumber((l.quantity ?? 0) * (l.unitPrice ?? 0), '1.2-2')}</td>
                    <td className="actions">
                      {editable && (
                        <UiButton icon="trash" text severity="danger" ariaLabel="Remove line" onClick={() => remove(i)} />
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
            <tfoot>
              <tr>
                <td colSpan={5} className="num">
                  <b>Net per invoice (before VAT)</b>
                </td>
                <td className="num">
                  <b>{fmtNumber(net, '1.2-2')}</b>
                </td>
                <td></td>
              </tr>
            </tfoot>
          </table>
        </UiTableWrap>
        {editable && (
          <div className="bar">
            <UiButton icon="plus" label="Add line" size="small" outlined onClick={add} />
          </div>
        )}
      </div>

      {auth.can('AR.TXN_ENTER') && (
        <div className="bar">
          {editable && <UiButton label="Save" icon="save" loading={busy} onClick={save} />}
          {detail && (
            <>
              {detail.status === 'Active' && (
                <>
                  <UiButton label="Generate now" icon="play" severity="success" loading={busy} onClick={generateNow} />
                  <UiButton label="Pause" icon="pause" severity="secondary" outlined loading={busy} onClick={() => action('pause')} />
                </>
              )}
              {detail.status === 'Paused' && (
                <UiButton label="Resume" icon="play" severity="secondary" outlined loading={busy} onClick={() => action('resume')} />
              )}
              {detail.status !== 'Ended' && (
                <UiButton label="End template" icon="ban" severity="danger" outlined loading={busy} onClick={() => action('end')} />
              )}
            </>
          )}
        </div>
      )}

      {detail && (
        <div className="surface-card mt-4">
          <h3 className="card-title">Schedule</h3>
          <p>
            Next run: <b>{detail.status === 'Ended' ? 'none (ended)' : detail.nextRunDate}</b>. Generated {detail.generatedCount}
            {detail.maxOccurrences ? ' of ' + detail.maxOccurrences : ''} invoice(s).
          </p>
          <h3 className="card-title">Generated invoices</h3>
          <UiTableWrap maxHeight="none">
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Invoice</th>
                  <th>Date</th>
                  <th>Due</th>
                  <th>Description</th>
                  <th className="num">Amount</th>
                  <th className="num">Due amount</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {detail.history.length === 0 ? (
                  <tr>
                    <td colSpan={7} className="text-muted">
                      No invoices generated yet.
                    </td>
                  </tr>
                ) : (
                  detail.history.map(h => (
                    <tr key={h.id}>
                      <td>
                        <Link to={`/ar/transactions/${h.id}`}>{h.number}</Link>
                      </td>
                      <td>{h.transactionDate}</td>
                      <td>{h.dueDate ?? ''}</td>
                      <td>{h.description ?? ''}</td>
                      <td className="num">
                        {h.currency} {fmtNumber(h.amount, '1.2-2')}
                      </td>
                      <td className="num">{fmtNumber(h.amountDue, '1.2-2')}</td>
                      <td>
                        <UiTag value={h.dueStatus} />
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </div>
      )}
    </div>
  );
}
