import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import {
  EmptyState,
  PageHeader,
  UiAutocomplete,
  UiButton,
  UiCheckbox,
  UiDialog,
  UiMessage,
  UiNumber,
  UiSelect,
  UiTableWrap,
  UiTag,
  fmtNumber,
  useToast,
} from '@/components/ui';
import { today } from './om-util';

/** Automatic percentage discounts (OM-002): the narrowest matching discount applies when an order line is priced. */
export function Discounts() {
  const auth = useAuth();
  const toast = useToast();
  const canEdit = auth.can('OM.PRICE_LIST');

  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [dialog, setDialog] = useState(false);
  const [editing, setEditing] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [customers, setCustomers] = useState([]);
  const [items, setItems] = useState([]);
  const [categories, setCategories] = useState([]);

  const [code, setCode] = useState('');
  const [name, setName] = useState('');
  const [percent, setPercent] = useState(null);
  const [customer, setCustomer] = useState(null);
  const [item, setItem] = useState(null);
  const [categoryId, setCategoryId] = useState(null);
  const [from, setFrom] = useState(() => today());
  const [to, setTo] = useState('');
  const [isActive, setIsActive] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setRows(await http.get('/api/om/discounts'));
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load discounts', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    load();
    http
      .get('/api/inv/category-sets')
      .then(async sets => {
        const inv = sets.find(s => s.code === 'INV') ?? sets[0];
        if (inv) setCategories(await http.get(`/api/inv/category-sets/${inv.id}/categories`));
      })
      .catch(() => undefined);
  }, [load]);

  const searchCustomers = async q => {
    try {
      const list = await http.get('/api/om/lookups/customers', { params: { q } });
      setCustomers(list.map(c => ({ ...c, label: `${c.number} - ${c.name}` })));
    } catch {
      setCustomers([]);
    }
  };

  const searchItems = async q => {
    try {
      const res = await http.get('/api/inv/items', { params: { q, pageSize: '15' } });
      setItems(res.rows.map(x => ({ ...x, label: `${x.code} - ${x.description}` })));
    } catch {
      setItems([]);
    }
  };

  const open = r => {
    setEditing(r);
    setError('');
    setCode(r?.code ?? '');
    setName(r?.name ?? '');
    setPercent(r?.percent ?? null);
    setCategoryId(r?.categoryId ?? null);
    setCustomer(
      r?.customerId
        ? {
            id: r.customerId,
            number: '',
            name: r.customer ?? '',
            currency: '',
            creditHold: false,
            creditLimit: null,
            defaultPriceListId: null,
            paymentTermId: null,
            label: r.customer ?? '',
          }
        : null,
    );
    setItem(r?.itemId ? { id: r.itemId, code: r.itemCode ?? '', label: r.itemCode ?? '' } : null);
    setFrom(r?.effectiveFrom ?? today());
    setTo(r?.effectiveTo ?? '');
    setIsActive(r?.isActive ?? true);
    setDialog(true);
  };

  const save = async () => {
    setBusy(true);
    setError('');
    const body = {
      code,
      name,
      customerId: customer?.id ?? null,
      itemId: item?.id ?? null,
      categoryId,
      percent,
      effectiveFrom: from,
      effectiveTo: to || null,
      isActive,
    };
    try {
      await (editing ? http.put(`/api/om/discounts/${editing.id}`, body) : http.post('/api/om/discounts', body));
      setDialog(false);
      await load();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Discounts" subtitle={`${rows.length} discounts`}>
        {canEdit && <UiButton icon="plus" label="New discount" onClick={() => open(null)} />}
      </PageHeader>
      <p className="text-muted mb-3">
        Precedence: customer + item, customer + category, customer, item, category. The highest percentage wins within the same level.
      </p>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Code</th>
              <th>Name</th>
              <th>Customer</th>
              <th>Item</th>
              <th>Category</th>
              <th className="num">%</th>
              <th>From</th>
              <th>To</th>
              <th>Status</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={10}>
                  <EmptyState title="No discounts" message="No discounts are defined yet." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr key={r.id}>
                  <td>
                    <b className="whitespace-nowrap">{r.code}</b>
                  </td>
                  <td>{r.name}</td>
                  <td>{r.customer ?? 'Any'}</td>
                  <td>{r.itemCode ?? 'Any'}</td>
                  <td>{r.category ?? 'Any'}</td>
                  <td className="num">{fmtNumber(r.percent, '1.0-2')}</td>
                  <td>{r.effectiveFrom}</td>
                  <td>{r.effectiveTo}</td>
                  <td>
                    <UiTag value={r.isActive ? 'Active' : 'Inactive'} severity={r.isActive ? 'success' : 'secondary'} />
                  </td>
                  <td className="actions">
                    {canEdit && (
                      <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit discount" onClick={() => open(r)} />
                    )}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={editing ? 'Edit discount' : 'New discount'}
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(36rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Save" loading={busy} disabled={!code || !name || !percent || !from} onClick={save} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field">
            <label htmlFor="dc-code">
              Code<span className="req">*</span>
            </label>
            <input id="dc-code" className="ui-input" value={code} onChange={e => setCode(e.target.value)} maxLength={30} />
          </div>
          <div className="field">
            <label htmlFor="dc-pct">
              Discount %<span className="req">*</span>
            </label>
            <UiNumber
              inputId="dc-pct"
              value={percent}
              onChange={setPercent}
              min={0}
              max={100}
              maxFractionDigits={2}
              ariaLabel="Discount percent"
            />
          </div>
          <div className="field span-all">
            <label htmlFor="dc-name">
              Name<span className="req">*</span>
            </label>
            <input id="dc-name" className="ui-input" value={name} onChange={e => setName(e.target.value)} maxLength={150} />
          </div>
          <div className="field span-all">
            <label htmlFor="dc-cust">Customer</label>
            <UiAutocomplete
              inputId="dc-cust"
              value={customer}
              onChange={v => setCustomer(v && typeof v === 'object' ? v : null)}
              suggestions={customers}
              optionLabel="label"
              forceSelection
              completeMethod={searchCustomers}
              placeholder="Any customer"
              ariaLabel="Customer"
            />
          </div>
          <div className="field">
            <label htmlFor="dc-item">Item</label>
            <UiAutocomplete
              inputId="dc-item"
              value={item}
              onChange={v => setItem(v && typeof v === 'object' ? v : null)}
              suggestions={items}
              optionLabel="label"
              forceSelection
              completeMethod={searchItems}
              placeholder="Any item"
              ariaLabel="Item"
            />
          </div>
          <div className="field">
            <label htmlFor="dc-cat">Item category</label>
            <UiSelect
              inputId="dc-cat"
              options={categories}
              optionLabel="code"
              optionValue="id"
              value={categoryId}
              onChange={setCategoryId}
              showClear
              filter
              placeholder="Any category"
              ariaLabel="Item category"
            />
          </div>
          <div className="field">
            <label htmlFor="dc-from">
              Effective from<span className="req">*</span>
            </label>
            <input id="dc-from" className="ui-input" type="date" value={from} onChange={e => setFrom(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="dc-to">Effective to</label>
            <input id="dc-to" className="ui-input" type="date" value={to} onChange={e => setTo(e.target.value)} />
          </div>
          <div className="field check">
            <UiCheckbox inputId="dc-act" checked={isActive} onChange={setIsActive} binary />
            <label htmlFor="dc-act">Active</label>
          </div>
        </div>
        {error && <UiMessage severity="error">{error}</UiMessage>}
      </UiDialog>
    </>
  );
}
