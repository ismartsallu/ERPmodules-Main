import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiAutocomplete, UiButton, UiDialog, UiMessage, UiSelect, UiTableWrap, UiTag, useToast } from '@/components/ui';
import { today } from './om-util';

const STATUSES = [
  { label: 'Active', value: true },
  { label: 'Inactive', value: false },
];

/** Price lists (OM-002): generic lists and customer-specific lists. */
export function PriceLists() {
  const navigate = useNavigate();
  const auth = useAuth();
  const toast = useToast();

  const [q, setQ] = useState('');
  const [active, setActive] = useState(null);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [currencies, setCurrencies] = useState([]);
  const [dialog, setDialog] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [found, setFound] = useState([]);
  const [code, setCode] = useState('');
  const [name, setName] = useState('');
  const [currency, setCurrency] = useState('SAR');
  const [customer, setCustomer] = useState(null);
  const [from, setFrom] = useState(() => today());
  const [to, setTo] = useState('');

  const open = r => navigate(`/om/price-lists/${r.id}`);

  const openNew = () => {
    setCode('');
    setName('');
    setTo('');
    setCustomer(null);
    setCurrency('SAR');
    setFrom(today());
    setError('');
    setDialog(true);
  };

  const search = async query => {
    try {
      const r = await http.get('/api/om/lookups/customers', { params: { q: query } });
      setFound(r.map(c => ({ ...c, label: `${c.number} - ${c.name}` })));
    } catch {
      setFound([]);
    }
  };

  const load = useCallback(
    async (nextQ = q, nextActive = active) => {
      const params = {};
      if (nextQ.trim()) params.q = nextQ.trim();
      if (nextActive !== null && nextActive !== undefined) params.active = String(nextActive);
      setLoading(true);
      try {
        setRows(await http.get('/api/om/price-lists', { params }));
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load price lists', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [q, active, toast],
  );

  useEffect(() => {
    load('', null);
    http
      .get('/api/org/currencies')
      .then(v => setCurrencies(v.map(c => c.code)))
      .catch(() => undefined);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const create = async () => {
    setBusy(true);
    setError('');
    try {
      const r = await http.post('/api/om/price-lists', {
        code,
        name,
        currency,
        customerId: customer?.id ?? null,
        effectiveFrom: from,
        effectiveTo: to || null,
      });
      setDialog(false);
      navigate(`/om/price-lists/${r.id}`);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="p-om-price-lists">
      <style>{`.p-om-price-lists tr.clickable { cursor: pointer; }`}</style>
      <PageHeader title="Price Lists" subtitle={`${rows.length} price lists`}>
        {auth.can('OM.PRICE_LIST') && <UiButton icon="plus" label="New price list" onClick={openNew} />}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="pl-q">Search</label>
          <input
            id="pl-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={e => setQ(e.target.value)}
            onKeyDown={e => {
              if (e.key === 'Enter') load();
            }}
            placeholder="Code or name"
            aria-label="Search price lists"
          />
        </div>
        <div className="field">
          <label htmlFor="pl-st">Status</label>
          <UiSelect
            inputId="pl-st"
            options={STATUSES}
            optionLabel="label"
            optionValue="value"
            value={active}
            onChange={v => {
              setActive(v);
              load(q, v);
            }}
            showClear
            placeholder="All"
            ariaLabel="Status"
          />
        </div>
        <UiButton label="Search" icon="search" severity="secondary" outlined onClick={() => load()} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Code</th>
              <th>Name</th>
              <th>Currency</th>
              <th>Customer</th>
              <th>From</th>
              <th>To</th>
              <th className="num">Lines</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="No price lists" message="No price lists match the filters." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr
                  key={r.id}
                  className="clickable"
                  tabIndex={0}
                  onClick={() => open(r)}
                  onKeyDown={e => {
                    if (e.key === 'Enter') open(r);
                  }}
                >
                  <td>
                    <b className="whitespace-nowrap">{r.code}</b>
                  </td>
                  <td>{r.name}</td>
                  <td>{r.currency}</td>
                  <td>{r.customer ?? 'All customers'}</td>
                  <td>{r.effectiveFrom}</td>
                  <td>{r.effectiveTo}</td>
                  <td className="num">{r.lines}</td>
                  <td>
                    <UiTag value={r.isActive ? 'Active' : 'Inactive'} severity={r.isActive ? 'success' : 'secondary'} />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header="New price list"
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(34rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Create" loading={busy} disabled={!code || !name || !from} onClick={create} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field">
            <label htmlFor="npl-code">
              Code<span className="req">*</span>
            </label>
            <input id="npl-code" className="ui-input" value={code} onChange={e => setCode(e.target.value)} maxLength={30} />
          </div>
          <div className="field">
            <label htmlFor="npl-cur">
              Currency<span className="req">*</span>
            </label>
            <UiSelect inputId="npl-cur" options={currencies} value={currency} onChange={setCurrency} ariaLabel="Currency" />
          </div>
          <div className="field span-all">
            <label htmlFor="npl-name">
              Name<span className="req">*</span>
            </label>
            <input id="npl-name" className="ui-input" value={name} onChange={e => setName(e.target.value)} maxLength={150} />
          </div>
          <div className="field span-all">
            <label htmlFor="npl-cust">Customer (leave empty for a general list)</label>
            <UiAutocomplete
              inputId="npl-cust"
              value={customer}
              onChange={v => setCustomer(v && typeof v === 'object' ? v : null)}
              suggestions={found}
              optionLabel="label"
              forceSelection
              completeMethod={search}
              placeholder="Search customer"
              ariaLabel="Customer"
            />
          </div>
          <div className="field">
            <label htmlFor="npl-from">
              Effective from<span className="req">*</span>
            </label>
            <input id="npl-from" className="ui-input" type="date" value={from} onChange={e => setFrom(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="npl-to">Effective to</label>
            <input id="npl-to" className="ui-input" type="date" value={to} onChange={e => setTo(e.target.value)} />
          </div>
        </div>
        {error && <UiMessage severity="error">{error}</UiMessage>}
      </UiDialog>
    </div>
  );
}
