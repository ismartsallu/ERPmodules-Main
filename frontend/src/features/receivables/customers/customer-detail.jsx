import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { ZATCA_KINDS, isKsaVat } from '@/features/receivables/transactions/ar-util';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiButton, UiCheckbox, UiDialog, UiMessage, UiNumber, UiSelect, UiTab, UiTableWrap, UiTabs, UiTag, useToast } from '@/components/ui';

const TYPES = ['Organization', 'Individual'];

const blankForm = () => ({
  name: '',
  nameAr: null,
  type: 'Organization',
  customerClass: null,
  crNumber: null,
  vatNumber: null,
  nationalId: null,
  countryCode: 'SA',
  currency: 'SAR',
  paymentTermId: null,
  creditLimit: null,
  creditHold: false,
  creditHoldReason: null,
  dunningEnabled: true,
  defaultTaxCode: null,
  defaultPriceListId: null,
  invoiceKind: 'Standard',
});

const blankSite = () => ({
  code: '',
  name: '',
  operatingUnitId: 0,
  addressLine1: '',
  addressLine2: null,
  buildingNumber: null,
  additionalNumber: null,
  district: null,
  city: '',
  region: null,
  postalCode: null,
  countryCode: 'SA',
  isBillTo: true,
  isShipTo: true,
  isPrimary: false,
});

const blankContact = () => ({
  siteId: null,
  name: '',
  title: null,
  email: null,
  phone: null,
  isPrimary: false,
});

/** Customer workbench: master data form, sites (Saudi national address, bill-to / ship-to) and contacts. */
export function CustomerDetail() {
  const toast = useToast();
  const { id: paramId } = useParams();
  const navigate = useNavigate();
  const auth = useAuth();
  const canManage = auth.can('AR.CUSTOMER');

  const id = paramId ? Number(paramId) : null;
  const [tab, setTab] = useState('sites');
  const [detail, setDetail] = useState(null);
  const [form, setForm] = useState(blankForm);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [dlgError, setDlgError] = useState('');
  const [classes, setClasses] = useState([]);
  const [terms, setTerms] = useState([]);
  const [currencies, setCurrencies] = useState(['SAR']);
  const [vatCodes, setVatCodes] = useState([]);
  const [ous, setOus] = useState([]);

  const [siteOpen, setSiteOpen] = useState(false);
  const [siteEditId, setSiteEditId] = useState(null);
  const [siteForm, setSiteForm] = useState(blankSite);

  const [contactOpen, setContactOpen] = useState(false);
  const [contactEditId, setContactEditId] = useState(null);
  const [contactForm, setContactForm] = useState(blankContact);

  const siteOpts = useMemo(
    () => (detail?.sites ?? []).filter(s => s.isActive).map(s => ({ label: `${s.code} - ${s.name}`, value: s.id })),
    [detail],
  );

  const vatBad = useMemo(() => !!form.vatNumber && !isKsaVat(form.vatNumber), [form.vatNumber]);
  const vatHint = useMemo(() => {
    if (vatBad) return 'A VAT number is 15 digits, starting and ending with 3.';
    return form.type === 'Organization' && form.invoiceKind === 'Standard' && !form.vatNumber
      ? 'Required for Standard (B2B) invoices.'
      : '15 digits, starting and ending with 3.';
  }, [vatBad, form.type, form.invoiceKind, form.vatNumber]);

  const apply = useCallback(d => {
    setDetail(d);
    const { id: _id, number, isActive: _isActive, ...f } = d.customer;
    setForm(f);
    breadcrumbService.setDetail(number);
  }, []);

  const load = useCallback(
    async targetId => {
      if (!targetId) return;
      try {
        apply(await http.get('/api/ar/customers/' + targetId));
      } catch (e) {
        setError(errorText(e));
      }
    },
    [apply],
  );

  useEffect(() => {
    const get = (url, set) => http.get(url).then(set).catch(() => {});
    get('/api/common/lookups/CUSTOMER_CLASS', v => setClasses(v.map(x => ({ label: x.meaning, value: x.code }))));
    get('/api/po/payment-terms', v => setTerms(v.map(t => ({ label: t.name, value: t.id }))));
    get('/api/org/currencies', v => setCurrencies(v.map(c => c.code)));
    get('/api/tax/codes', v => setVatCodes(v.filter(x => x.taxType === 'Vat').map(x => x.code)));
    get('/api/org/operating-units', v => setOus(v));
  }, []);

  useEffect(() => {
    if (id) {
      load(id);
    } else {
      setDetail(null);
      setForm(blankForm());
      setError('');
      breadcrumbService.setDetail(null);
    }
  }, [id, load]);

  const ouCode = ouId => ous.find(o => o.id === ouId)?.code ?? String(ouId);
  const siteCode = siteId => (siteId === null ? '' : detail?.sites.find(s => s.id === siteId)?.code ?? '');

  const patchForm = (k, v) => setForm(prev => ({ ...prev, [k]: v }));
  const patchSite = (k, v) => setSiteForm(prev => ({ ...prev, [k]: v }));
  const patchContact = (k, v) => setContactForm(prev => ({ ...prev, [k]: v }));

  const save = async () => {
    if (!form.name.trim()) {
      setError('Enter the customer name.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      if (id) {
        await http.put('/api/ar/customers/' + id, form);
        await load(id);
        toast.add({ severity: 'success', summary: 'Customer saved' });
      } else {
        const c = await http.post('/api/ar/customers', form);
        toast.add({ severity: 'success', summary: 'Customer created', detail: c.number });
        navigate('/ar/customers/' + c.id);
      }
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const toggleActive = async () => {
    if (!detail) return;
    try {
      await http.post(`/api/ar/customers/${detail.customer.id}/${detail.customer.isActive ? 'deactivate' : 'reactivate'}`, {});
      await load(id);
    } catch (e) {
      setError(errorText(e));
    }
  };

  const deactivate = async (kind, itemId) => {
    try {
      await http.post(`/api/ar/customers/${id}/${kind}/${itemId}/deactivate`, {});
      await load(id);
    } catch (e) {
      setError(errorText(e));
    }
  };

  const openSite = s => {
    setSiteEditId(s?.id ?? null);
    setDlgError('');
    const ou = ous.length === 1 ? ous[0].id : 0;
    setSiteForm(s ? { ...s } : { ...blankSite(), operatingUnitId: ou });
    setSiteOpen(true);
  };

  const saveSite = async () => {
    setBusy(true);
    setDlgError('');
    try {
      const url = `/api/ar/customers/${id}/sites`;
      await (siteEditId ? http.put(`${url}/${siteEditId}`, siteForm) : http.post(url, siteForm));
      setSiteOpen(false);
      await load(id);
    } catch (e) {
      setDlgError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const openContact = c => {
    setContactEditId(c?.id ?? null);
    setDlgError('');
    setContactForm(c ? { ...c } : blankContact());
    setContactOpen(true);
  };

  const saveContact = async () => {
    setBusy(true);
    setDlgError('');
    try {
      const url = `/api/ar/customers/${id}/contacts`;
      await (contactEditId ? http.put(`${url}/${contactEditId}`, contactForm) : http.post(url, contactForm));
      setContactOpen(false);
      await load(id);
    } catch (e) {
      setDlgError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="p-ar-customers-detail">
      <style>{`
        .p-ar-customers-detail .hint { font-size: .8rem; color: var(--ui-text-muted); margin-top: .25rem; }
        .p-ar-customers-detail .hint.bad { color: var(--ui-danger-text); }
        .p-ar-customers-detail .mono { font-family: monospace; }
        .p-ar-customers-detail .rtl { direction: rtl; }
      `}</style>
      <PageHeader title={detail ? detail.customer.number : 'New customer'} subtitle={detail?.customer.name ?? ''}>
        {detail && (
          <>
            <UiTag
              value={detail.customer.isActive ? 'Active' : 'Inactive'}
              severity={detail.customer.isActive ? 'success' : 'secondary'}
            />
            {detail.customer.creditHold && <UiTag value="Credit hold" severity="danger" />}
          </>
        )}
        {canManage && (
          <>
            <UiButton icon="save" label="Save" loading={busy} onClick={save} />
            {detail && (
              <UiButton
                label={detail.customer.isActive ? 'Deactivate' : 'Reactivate'}
                icon={detail.customer.isActive ? 'ban' : 'replay'}
                severity="secondary"
                outlined
                onClick={toggleActive}
              />
            )}
          </>
        )}
      </PageHeader>

      {error && <UiMessage severity="error">{error}</UiMessage>}

      <section className="surface-card" aria-label="Customer master data">
        <div className="form-grid cols-3">
          <div className="field">
            <label htmlFor="cu-name">
              Name<span className="req">*</span>
            </label>
            <input
              id="cu-name"
              className="ui-input"
              maxLength={200}
              value={form.name ?? ''}
              onChange={e => patchForm('name', e.target.value)}
              disabled={!canManage}
            />
          </div>
          <div className="field">
            <label htmlFor="cu-nameAr">Arabic name</label>
            <input
              id="cu-nameAr"
              className="ui-input rtl"
              dir="rtl"
              lang="ar"
              maxLength={200}
              value={form.nameAr ?? ''}
              onChange={e => patchForm('nameAr', e.target.value || null)}
              disabled={!canManage}
            />
          </div>
          <div className="field">
            <label htmlFor="cu-type">Type</label>
            <UiSelect
              inputId="cu-type"
              options={TYPES}
              value={form.type}
              onChange={v => patchForm('type', v)}
              disabled={!canManage}
              ariaLabel="Customer type"
            />
          </div>
          <div className="field">
            <label htmlFor="cu-class">Class</label>
            <UiSelect
              inputId="cu-class"
              options={classes}
              optionLabel="label"
              optionValue="value"
              value={form.customerClass}
              onChange={v => patchForm('customerClass', v)}
              showClear
              disabled={!canManage}
              placeholder="None"
              ariaLabel="Customer class"
            />
          </div>
          <div className="field">
            <label htmlFor="cu-vat">VAT number</label>
            <input
              id="cu-vat"
              className="ui-input mono"
              maxLength={15}
              value={form.vatNumber ?? ''}
              onChange={e => patchForm('vatNumber', e.target.value || null)}
              disabled={!canManage}
              aria-describedby="cu-vat-hint"
            />
            <div id="cu-vat-hint" className={`hint ${vatBad ? 'bad' : ''}`.trim()}>
              {vatHint}
            </div>
          </div>
          <div className="field">
            <label htmlFor="cu-cr">CR number</label>
            <input
              id="cu-cr"
              className="ui-input mono"
              maxLength={30}
              value={form.crNumber ?? ''}
              onChange={e => patchForm('crNumber', e.target.value || null)}
              disabled={!canManage}
            />
          </div>
          <div className="field">
            <label htmlFor="cu-nid">National ID</label>
            <input
              id="cu-nid"
              className="ui-input mono"
              maxLength={30}
              value={form.nationalId ?? ''}
              onChange={e => patchForm('nationalId', e.target.value || null)}
              disabled={!canManage}
            />
            <small className="hint">Individuals: ZATCA buyer id when there is no VAT number.</small>
          </div>
          <div className="field">
            <label htmlFor="cu-country">Country (ISO)</label>
            <input
              id="cu-country"
              className="ui-input mono"
              maxLength={2}
              value={form.countryCode ?? ''}
              onChange={e => patchForm('countryCode', e.target.value)}
              disabled={!canManage}
            />
          </div>
          <div className="field">
            <label htmlFor="cu-cur">Currency</label>
            <UiSelect
              inputId="cu-cur"
              options={currencies}
              value={form.currency}
              onChange={v => patchForm('currency', v)}
              filter
              disabled={!canManage}
              ariaLabel="Currency"
            />
          </div>
          <div className="field">
            <label htmlFor="cu-term">Payment term</label>
            <UiSelect
              inputId="cu-term"
              options={terms}
              optionLabel="label"
              optionValue="value"
              value={form.paymentTermId}
              onChange={v => patchForm('paymentTermId', v)}
              showClear
              disabled={!canManage}
              placeholder="AR setup default"
              ariaLabel="Payment term"
            />
          </div>
          <div className="field">
            <label htmlFor="cu-kind">E-invoice kind</label>
            <UiSelect
              inputId="cu-kind"
              options={ZATCA_KINDS}
              optionLabel="label"
              optionValue="value"
              value={form.invoiceKind}
              onChange={v => patchForm('invoiceKind', v)}
              disabled={!canManage}
              ariaLabel="E-invoice kind"
            />
          </div>
          <div className="field">
            <label htmlFor="cu-tax">Default tax code</label>
            <UiSelect
              inputId="cu-tax"
              options={vatCodes}
              value={form.defaultTaxCode}
              onChange={v => patchForm('defaultTaxCode', v)}
              showClear
              disabled={!canManage}
              placeholder="Standard VAT"
              ariaLabel="Default tax code"
            />
          </div>
          <div className="field">
            <label htmlFor="cu-limit">Credit limit (SAR)</label>
            <UiNumber
              inputId="cu-limit"
              value={form.creditLimit}
              onChange={v => patchForm('creditLimit', v)}
              min={0}
              maxFractionDigits={2}
              disabled={!canManage}
              ariaLabel="Credit limit"
            />
            <small className="hint">Empty = no limit.</small>
          </div>
          <div className="field check">
            <UiCheckbox
              inputId="cu-hold"
              binary
              checked={!!form.creditHold}
              onChange={v => patchForm('creditHold', v)}
              disabled={!canManage}
            />
            <label htmlFor="cu-hold">Credit hold</label>
          </div>
          {form.creditHold && (
            <div className="field">
              <label htmlFor="cu-hold-r">Credit hold reason</label>
              <input
                id="cu-hold-r"
                className="ui-input"
                maxLength={500}
                value={form.creditHoldReason ?? ''}
                onChange={e => patchForm('creditHoldReason', e.target.value || null)}
                disabled={!canManage}
              />
            </div>
          )}
          <div className="field check">
            <UiCheckbox
              inputId="cu-dun"
              binary
              checked={!!form.dunningEnabled}
              onChange={v => patchForm('dunningEnabled', v)}
              disabled={!canManage}
            />
            <label htmlFor="cu-dun">Dunning enabled</label>
          </div>
        </div>
      </section>

      {detail && (
        <UiTabs value={tab} onValueChange={setTab}>
          <UiTab value="sites" label="Sites">
            <div className="mb-3">
              {canManage && <UiButton icon="plus" label="Add site" onClick={() => openSite()} />}
            </div>
            <UiTableWrap maxHeight="none">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Code</th>
                    <th>Name</th>
                    <th>Operating unit</th>
                    <th>Address</th>
                    <th>Use</th>
                    <th>Status</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {detail.sites.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="muted">
                        No sites yet. An invoice needs an active bill-to site in its operating unit.
                      </td>
                    </tr>
                  ) : (
                    detail.sites.map(s => (
                      <tr key={s.id}>
                        <td>
                          <b className="whitespace-nowrap">{s.code}</b>
                        </td>
                        <td>{s.name}</td>
                        <td>{ouCode(s.operatingUnitId)}</td>
                        <td>
                          {s.buildingNumber} {s.addressLine1}, {s.district} {s.city} {s.postalCode}
                        </td>
                        <td>
                          {s.isBillTo && <UiTag value="Bill-to" severity="info" />}{' '}
                          {s.isShipTo && <UiTag value="Ship-to" severity="info" />}{' '}
                          {s.isPrimary && <UiTag value="Primary" severity="success" />}
                        </td>
                        <td>
                          <UiTag value={s.isActive ? 'Active' : 'Inactive'} severity={s.isActive ? 'success' : 'secondary'} />
                        </td>
                        <td className="actions">
                          {canManage && s.isActive && (
                            <>
                              <UiButton label="Edit" size="small" text onClick={() => openSite(s)} />
                              <UiButton
                                label="Deactivate"
                                size="small"
                                text
                                severity="danger"
                                onClick={() => deactivate('sites', s.id)}
                              />
                            </>
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>
          <UiTab value="contacts" label="Contacts">
            <div className="mb-3">
              {canManage && <UiButton icon="plus" label="Add contact" onClick={() => openContact()} />}
            </div>
            <UiTableWrap maxHeight="none">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Name</th>
                    <th>Title</th>
                    <th>Email</th>
                    <th>Phone</th>
                    <th>Site</th>
                    <th>Status</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {detail.contacts.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="muted">
                        No contacts yet.
                      </td>
                    </tr>
                  ) : (
                    detail.contacts.map(c => (
                      <tr key={c.id}>
                        <td>
                          <b>{c.name}</b> {c.isPrimary && <UiTag value="Primary" severity="success" />}
                        </td>
                        <td>{c.title}</td>
                        <td>{c.email}</td>
                        <td>{c.phone}</td>
                        <td>{siteCode(c.siteId)}</td>
                        <td>
                          <UiTag value={c.isActive ? 'Active' : 'Inactive'} severity={c.isActive ? 'success' : 'secondary'} />
                        </td>
                        <td className="actions">
                          {canManage && c.isActive && (
                            <>
                              <UiButton label="Edit" size="small" text onClick={() => openContact(c)} />
                              <UiButton
                                label="Deactivate"
                                size="small"
                                text
                                severity="danger"
                                onClick={() => deactivate('contacts', c.id)}
                              />
                            </>
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>
        </UiTabs>
      )}

      <UiDialog
        header={siteEditId ? 'Edit site' : 'New site'}
        visible={siteOpen}
        onVisibleChange={setSiteOpen}
        width="min(46rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setSiteOpen(false)} />
            <UiButton label="Save" loading={busy} onClick={saveSite} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field">
            <label htmlFor="st-code">
              Code<span className="req">*</span>
            </label>
            <input
              id="st-code"
              className="ui-input mono"
              maxLength={30}
              value={siteForm.code ?? ''}
              onChange={e => patchSite('code', e.target.value)}
              disabled={!!siteEditId}
            />
          </div>
          <div className="field">
            <label htmlFor="st-name">
              Name<span className="req">*</span>
            </label>
            <input
              id="st-name"
              className="ui-input"
              maxLength={200}
              value={siteForm.name ?? ''}
              onChange={e => patchSite('name', e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="st-ou">
              Operating unit<span className="req">*</span>
            </label>
            <UiSelect
              inputId="st-ou"
              options={ous}
              optionLabel="code"
              optionValue="id"
              value={siteForm.operatingUnitId}
              onChange={v => patchSite('operatingUnitId', v)}
              ariaLabel="Operating unit"
            />
          </div>
          <div className="field">
            <label htmlFor="st-country">Country (ISO)</label>
            <input
              id="st-country"
              className="ui-input mono"
              maxLength={2}
              value={siteForm.countryCode ?? ''}
              onChange={e => patchSite('countryCode', e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="st-a1">
              Street<span className="req">*</span>
            </label>
            <input
              id="st-a1"
              className="ui-input"
              maxLength={200}
              value={siteForm.addressLine1 ?? ''}
              onChange={e => patchSite('addressLine1', e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="st-a2">Address line 2</label>
            <input
              id="st-a2"
              className="ui-input"
              maxLength={200}
              value={siteForm.addressLine2 ?? ''}
              onChange={e => patchSite('addressLine2', e.target.value || null)}
            />
          </div>
          <div className="field">
            <label htmlFor="st-bld">Building number</label>
            <input
              id="st-bld"
              className="ui-input mono"
              maxLength={4}
              value={siteForm.buildingNumber ?? ''}
              onChange={e => patchSite('buildingNumber', e.target.value || null)}
            />
            <small className="hint">4 digits</small>
          </div>
          <div className="field">
            <label htmlFor="st-add">Additional number</label>
            <input
              id="st-add"
              className="ui-input mono"
              maxLength={4}
              value={siteForm.additionalNumber ?? ''}
              onChange={e => patchSite('additionalNumber', e.target.value || null)}
            />
          </div>
          <div className="field">
            <label htmlFor="st-dis">District</label>
            <input
              id="st-dis"
              className="ui-input"
              maxLength={100}
              value={siteForm.district ?? ''}
              onChange={e => patchSite('district', e.target.value || null)}
            />
          </div>
          <div className="field">
            <label htmlFor="st-city">
              City<span className="req">*</span>
            </label>
            <input
              id="st-city"
              className="ui-input"
              maxLength={100}
              value={siteForm.city ?? ''}
              onChange={e => patchSite('city', e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="st-reg">Region</label>
            <input
              id="st-reg"
              className="ui-input"
              maxLength={100}
              value={siteForm.region ?? ''}
              onChange={e => patchSite('region', e.target.value || null)}
            />
          </div>
          <div className="field">
            <label htmlFor="st-pc">Postal code</label>
            <input
              id="st-pc"
              className="ui-input mono"
              maxLength={5}
              value={siteForm.postalCode ?? ''}
              onChange={e => patchSite('postalCode', e.target.value || null)}
            />
            <small className="hint">5 digits</small>
          </div>
          <div className="field check">
            <UiCheckbox
              inputId="st-bill"
              binary
              checked={!!siteForm.isBillTo}
              onChange={v => patchSite('isBillTo', v)}
            />
            <label htmlFor="st-bill">Bill-to site</label>
          </div>
          <div className="field check">
            <UiCheckbox
              inputId="st-ship"
              binary
              checked={!!siteForm.isShipTo}
              onChange={v => patchSite('isShipTo', v)}
            />
            <label htmlFor="st-ship">Ship-to site</label>
          </div>
          <div className="field check">
            <UiCheckbox
              inputId="st-prim"
              binary
              checked={!!siteForm.isPrimary}
              onChange={v => patchSite('isPrimary', v)}
            />
            <label htmlFor="st-prim">Primary site</label>
          </div>
        </div>
        {dlgError && <UiMessage severity="error">{dlgError}</UiMessage>}
      </UiDialog>

      <UiDialog
        header={contactEditId ? 'Edit contact' : 'New contact'}
        visible={contactOpen}
        onVisibleChange={setContactOpen}
        width="min(32rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setContactOpen(false)} />
            <UiButton label="Save" loading={busy} onClick={saveContact} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="ct-name">
              Name<span className="req">*</span>
            </label>
            <input
              id="ct-name"
              className="ui-input"
              maxLength={150}
              value={contactForm.name ?? ''}
              onChange={e => patchContact('name', e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="ct-title">Title</label>
            <input
              id="ct-title"
              className="ui-input"
              maxLength={100}
              value={contactForm.title ?? ''}
              onChange={e => patchContact('title', e.target.value || null)}
            />
          </div>
          <div className="field">
            <label htmlFor="ct-email">Email</label>
            <input
              id="ct-email"
              className="ui-input"
              type="email"
              maxLength={200}
              value={contactForm.email ?? ''}
              onChange={e => patchContact('email', e.target.value || null)}
            />
          </div>
          <div className="field">
            <label htmlFor="ct-phone">Phone</label>
            <input
              id="ct-phone"
              className="ui-input"
              maxLength={30}
              value={contactForm.phone ?? ''}
              onChange={e => patchContact('phone', e.target.value || null)}
            />
          </div>
          <div className="field">
            <label htmlFor="ct-site">Site</label>
            <UiSelect
              inputId="ct-site"
              options={siteOpts}
              optionLabel="label"
              optionValue="value"
              value={contactForm.siteId}
              onChange={v => patchContact('siteId', v)}
              showClear
              placeholder="Whole customer"
              ariaLabel="Site"
            />
          </div>
          <div className="field check">
            <UiCheckbox
              inputId="ct-prim"
              binary
              checked={!!contactForm.isPrimary}
              onChange={v => patchContact('isPrimary', v)}
            />
            <label htmlFor="ct-prim">Primary contact</label>
          </div>
        </div>
        {dlgError && <UiMessage severity="error">{dlgError}</UiMessage>}
      </UiDialog>
    </div>
  );
}
