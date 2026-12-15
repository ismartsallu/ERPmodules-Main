import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { ApAccountPicker } from '@/features/payables/invoices/ap-account-picker';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { ApprovalHistory } from '@/components/erp/approval-history';
import {
  EmptyState,
  PageHeader,
  UiAutocomplete,
  UiButton,
  UiCheckbox,
  UiDialog,
  UiMessage,
  UiSelect,
  UiTab,
  UiTableWrap,
  UiTabs,
  UiTag,
  useToast,
} from '@/components/ui';
import { isValidIban, maskAccount, normaliseIban } from './iban';
import { SUPPLIER_TYPES, isKsaVat, statusLabel, statusSeverity } from './supplier-model';

const FIELD_LABELS = {
  Name: 'Name',
  NameAr: 'Arabic name',
  VatNumber: 'VAT number',
  CrNumber: 'CR number',
  WhtApplicable: 'WHT applicable',
  WhtTaxCodeId: 'WHT tax code',
  PaymentTermId: 'Payment term',
  AddressLine1: 'Address line 1',
  AddressLine2: 'Address line 2',
  City: 'City',
  Region: 'Region',
  PostalCode: 'Postal code',
  CountryCode: 'Country',
};

const changeLines = r => {
  const c = JSON.parse(r.changesJson);
  return Object.entries(c).map(([k, v]) => ({ field: FIELD_LABELS[k] ?? k, old: v.old ?? '-', new: v.new ?? '-' }));
};

const blankForm = () => ({
  name: '',
  nameAr: null,
  type: 'Local',
  crNumber: null,
  vatNumber: null,
  countryCode: 'SA',
  classification: null,
  paymentTermId: null,
  currency: 'SAR',
  whtApplicable: false,
  whtTaxCodeId: null,
});

const formOf = s => ({
  name: s.name,
  nameAr: s.nameAr,
  type: s.type,
  crNumber: s.crNumber,
  vatNumber: s.vatNumber,
  countryCode: s.countryCode,
  classification: s.classification,
  paymentTermId: s.paymentTermId,
  currency: s.currency,
  whtApplicable: s.whtApplicable,
  whtTaxCodeId: s.whtTaxCodeId,
});

const blankSite = () => ({
  id: 0,
  code: '',
  name: '',
  operatingUnitId: null,
  addressLine1: '',
  addressLine2: null,
  city: '',
  region: null,
  postalCode: null,
  countryCode: 'SA',
  isPurchasing: true,
  isPay: false,
  liabilityAccountId: null,
  payOnReceipt: false,
});

const blankContact = () => ({ siteId: null, name: '', title: null, email: null, phone: null, isPrimary: false });
const blankBank = () => ({ siteId: null, bankName: '', accountName: '', accountNumber: '', iban: '', swiftCode: null, currency: 'SAR', isPrimary: false });
const blankAsl = () => ({ siteId: null, orgId: null, status: 'Approved', notes: null });

const yes = v => (v ? 'Yes' : 'No');
const TYPE_OPTS = SUPPLIER_TYPES.map(v => ({ label: v, value: v }));
const ASL_STATUSES = [
  { label: 'Approved', value: 'Approved' },
  { label: 'Debarred', value: 'Debarred' },
];
const ASL_KINDS = [
  { label: 'Item', value: 'Item' },
  { label: 'Category', value: 'Category' },
];

/**
 * Supplier workbench: create or edit one supplier. Header card with master data and status actions; tabs for
 * sites, contacts, bank accounts (approval-controlled) and the approved supplier list.
 */
export function SupplierDetail() {
  const { id } = useParams();
  const navigate = useNavigate();
  const toast = useToast();
  const canManage = useAuth().can('PO.SUPPLIER_MANAGE');

  const supplierId = id && id !== 'new' ? Number(id) : null;
  const isNew = supplierId === null;

  const [detail, setDetail] = useState(null);
  const [loading, setLoading] = useState(false);
  const [loadError, setLoadError] = useState('');
  const [busy, setBusy] = useState(false);
  const [form, setForm] = useState(blankForm);
  const [duplicates, setDuplicates] = useState(null);
  const [tab, setTab] = useState('sites');
  const [changeRequests, setChangeRequests] = useState([]);
  const [revealed, setRevealed] = useState({});

  const [terms, setTerms] = useState([]);
  const [currencies, setCurrencies] = useState([]);
  const [whtCodes, setWhtCodes] = useState([]);
  const [ous, setOus] = useState([]);
  const [orgs, setOrgs] = useState([]);

  const [asl, setAsl] = useState([]);
  const [itemCodes, setItemCodes] = useState({});
  const [catCodes, setCatCodes] = useState({});
  const [catSets, setCatSets] = useState([]);
  const [aslCatOpts, setAslCatOpts] = useState([]);
  const [itemHits, setItemHits] = useState([]);

  const [askOpen, setAskOpen] = useState(false);
  const [ask, setAsk] = useState(null);
  const [askReason, setAskReason] = useState('');
  const [askError, setAskError] = useState('');
  const [dlgError, setDlgError] = useState('');

  const [siteOpen, setSiteOpen] = useState(false);
  const [siteEditId, setSiteEditId] = useState(null);
  const [siteForm, setSiteForm] = useState(blankSite);

  const [contactOpen, setContactOpen] = useState(false);
  const [contactEditId, setContactEditId] = useState(null);
  const [contactForm, setContactForm] = useState(blankContact);

  const [bankOpen, setBankOpen] = useState(false);
  const [bankForm, setBankForm] = useState(blankBank);

  const [aslOpen, setAslOpen] = useState(false);
  const [aslEditId, setAslEditId] = useState(null);
  const [aslKind, setAslKind] = useState('Item');
  const [aslItem, setAslItem] = useState(null);
  const [aslSet, setAslSet] = useState(null);
  const [aslCategoryId, setAslCategoryId] = useState(null);
  const [aslForm, setAslForm] = useState(blankAsl);

  const activeContacts = (detail?.contacts ?? []).filter(c => c.isActive);
  const siteOpts = (detail?.sites ?? []).filter(s => s.isActive).map(s => ({ label: `${s.code} - ${s.name}`, value: s.id }));

  const ouName = uid => ous.find(o => o.value === uid)?.label ?? `#${uid}`;
  const orgName = oid => (oid == null ? 'All' : orgs.find(o => o.value === oid)?.label ?? `#${oid}`);
  const siteCode = sid => (sid == null ? 'Whole supplier' : detail?.sites.find(s => s.id === sid)?.code ?? `#${sid}`);
  const aslLabel = a =>
    a.itemId != null ? `Item ${itemCodes[a.itemId] ?? '#' + a.itemId}` : `Category ${catCodes[a.categoryId] ?? '#' + a.categoryId}`;

  const vatHint = () => {
    if (form.type !== 'Local') return 'Foreign and other suppliers can leave the VAT number blank.';
    return isKsaVat(form.vatNumber) ? 'Valid KSA VAT number.' : 'Local suppliers need a 15-digit KSA VAT number, starting and ending with 3.';
  };
  const vatBad = form.type === 'Local' && !isKsaVat(form.vatNumber);
  const ibanBad = !!bankForm.iban.trim() && !isValidIban(bankForm.iban);

  const errorOut = (e, summary) => toast.add({ severity: 'error', summary, detail: errorText(e) });

  const loadAllCategoryCodes = useCallback(async () => {
    const sets = await http.get('/api/inv/category-sets').catch(() => []);
    setCatSets(sets.map(s => ({ label: `${s.code} - ${s.name}`, value: s.id })));
    const lists = await Promise.all(sets.map(s => http.get(`/api/inv/category-sets/${s.id}/categories`).catch(() => [])));
    const codes = {};
    for (const c of lists.flat()) codes[c.id] = c.code;
    setCatCodes(codes);
  }, []);

  const loadAsl = useCallback(
    async sid => {
      const rows = await http.get('/api/po/asl', { params: { supplierId: String(sid) } }).catch(() => []);
      setAsl(rows);
      const itemIds = [...new Set(rows.map(r => r.itemId).filter(x => x != null))];
      const codes = {};
      await Promise.all(
        itemIds.map(iid =>
          http
            .get(`/api/inv/items/${iid}`)
            .then(r => {
              if (r.item?.code) codes[iid] = r.item.code;
            })
            .catch(() => {}),
        ),
      );
      setItemCodes(m => ({ ...m, ...codes }));
      if (rows.some(r => r.categoryId != null)) await loadAllCategoryCodes();
    },
    [loadAllCategoryCodes],
  );

  const reload = useCallback(async () => {
    if (supplierId === null) return;
    setLoading(true);
    setLoadError('');
    try {
      const d = await http.get(`/api/po/suppliers/${supplierId}`);
      setDetail(d);
      breadcrumbService.setDetail(d.supplier.number);
      setRevealed({});
      setForm(formOf(d.supplier));
      setChangeRequests(await http.get(`/api/po/suppliers/${supplierId}/change-requests`).catch(() => []));
      await loadAsl(supplierId);
    } catch (e) {
      setLoadError(errorText(e));
    } finally {
      setLoading(false);
    }
  }, [supplierId, loadAsl]);

  useEffect(() => {
    http.get('/api/po/payment-terms').then(t => setTerms(t.filter(x => x.isActive).map(x => ({ label: `${x.code} - ${x.name}`, value: x.id })))).catch(() => {});
    http.get('/api/org/currencies').then(c => setCurrencies(c.map(x => ({ label: x.code, value: x.code })))).catch(() => {});
    http.get('/api/tax/codes').then(c => setWhtCodes(c.filter(x => x.taxType === 'Wht' && x.isActive).map(x => ({ label: `${x.code} - ${x.name}`, value: x.id })))).catch(() => {});
    http.get('/api/org/operating-units').then(o => setOus(o.filter(x => x.isActive).map(x => ({ label: `${x.code} - ${x.name}`, value: x.id })))).catch(() => {});
    http.get('/api/inv/orgs').then(o => setOrgs(o.map(x => ({ label: `${x.code} - ${x.name}`, value: x.id })))).catch(() => {});
  }, []);

  useEffect(() => {
    if (supplierId !== null) reload();
    else {
      setDetail(null);
      setForm(blankForm());
    }
  }, [supplierId, reload]);

  const toggleReveal = async b => {
    if (supplierId === null) return;
    if (revealed[b.id]) {
      setRevealed(({ [b.id]: _ignored, ...rest }) => rest);
      return;
    }
    try {
      const v = await http.get(`/api/po/suppliers/${supplierId}/bank-accounts/${b.id}/reveal`);
      setRevealed(r => ({ ...r, [b.id]: v }));
    } catch (e) {
      errorOut(e, 'Could not show bank numbers');
    }
  };

  const save = async () => {
    if (!form.name.trim()) {
      toast.add({ severity: 'error', summary: 'Name is required' });
      return;
    }
    if (vatBad) {
      toast.add({ severity: 'error', summary: 'Check the VAT number', detail: vatHint() });
      return;
    }
    setBusy(true);
    try {
      if (supplierId === null) {
        const created = await http.post('/api/po/suppliers', form);
        toast.add({ severity: 'success', summary: 'Supplier created', detail: created.number });
        navigate(`/po/suppliers/${created.id}`, { replace: true });
      } else {
        await http.put(`/api/po/suppliers/${supplierId}`, form);
        const d = await http.get(`/api/po/suppliers/${supplierId}`);
        await reload();
        const pending = (d?.pendingChanges?.length ?? 0) > 0;
        toast.add({ severity: 'success', summary: 'Saved', detail: pending ? 'Sensitive changes are waiting for approval.' : undefined });
      }
    } catch (e) {
      errorOut(e, 'Save failed');
    } finally {
      setBusy(false);
    }
  };

  const checkDuplicates = async () => {
    try {
      const params = {};
      if (form.name.trim()) params.name = form.name.trim();
      if (form.vatNumber?.trim()) params.vatNumber = form.vatNumber.trim();
      if (form.crNumber?.trim()) params.crNumber = form.crNumber.trim();
      setDuplicates(await http.get('/api/po/suppliers/duplicates', { params }));
    } catch (e) {
      errorOut(e, 'Duplicate check failed');
    }
  };

  const submit = async () => {
    setBusy(true);
    try {
      await http.post(`/api/po/suppliers/${supplierId}/submit`, {});
      toast.add({ severity: 'success', summary: 'Submitted for approval' });
      await reload();
    } catch (e) {
      errorOut(e, 'Submit failed');
    } finally {
      setBusy(false);
    }
  };

  const release = async () => {
    setBusy(true);
    try {
      await http.post(`/api/po/suppliers/${supplierId}/release`, {});
      toast.add({ severity: 'success', summary: 'Hold released' });
      await reload();
    } catch (e) {
      errorOut(e, 'Release failed');
    } finally {
      setBusy(false);
    }
  };

  const openAsk = a => {
    setAskReason('');
    setAskError('');
    setAsk(a);
    setAskOpen(true);
  };

  const holdAsk = () =>
    openAsk({
      title: 'Put supplier on hold',
      text: 'No purchase orders or payments until the hold is released.',
      label: 'Hold',
      severity: 'primary',
      reason: true,
      run: r => http.post(`/api/po/suppliers/${supplierId}/hold`, { reason: r }),
    });
  const blacklistAsk = () =>
    openAsk({
      title: 'Blacklist supplier',
      text: 'A blacklisted supplier cannot be used for purchasing or payment. Use this only for serious cause.',
      label: 'Blacklist',
      severity: 'danger',
      reason: true,
      run: r => http.post(`/api/po/suppliers/${supplierId}/blacklist`, { reason: r }),
    });
  const deactivateAsk = () =>
    openAsk({
      title: 'Deactivate supplier',
      text: 'The supplier becomes inactive. It can be reactivated later.',
      label: 'Deactivate',
      severity: 'danger',
      reason: false,
      run: () => http.post(`/api/po/suppliers/${supplierId}/deactivate`, {}),
    });
  const reactivateAsk = () =>
    openAsk({
      title: 'Reactivate supplier',
      text: 'The supplier becomes active again.',
      label: 'Reactivate',
      severity: 'primary',
      reason: false,
      run: () => http.post(`/api/po/suppliers/${supplierId}/reactivate`, {}),
    });
  const deactivateSiteAsk = s =>
    openAsk({
      title: 'Deactivate site',
      text: `Site ${s.code} stops being offered for new orders.`,
      label: 'Deactivate',
      severity: 'danger',
      reason: false,
      run: () => http.post(`/api/po/suppliers/${supplierId}/sites/${s.id}/deactivate`, {}),
    });
  const deactivateContactAsk = c =>
    openAsk({
      title: 'Deactivate contact',
      text: `${c.name} is removed from the active contacts.`,
      label: 'Deactivate',
      severity: 'danger',
      reason: false,
      run: () => http.post(`/api/po/suppliers/${supplierId}/contacts/${c.id}/deactivate`, {}),
    });
  const deactivateBankAsk = b =>
    openAsk({
      title: 'Deactivate bank account',
      text: `${b.bankName} ${maskAccount(b.ibanLast4)} will not be used for payments. Add the replacement account separately; it needs approval.`,
      label: 'Deactivate',
      severity: 'danger',
      reason: false,
      run: () => http.post(`/api/po/suppliers/${supplierId}/bank-accounts/${b.id}/deactivate`, {}),
    });
  const removeAslAsk = a =>
    openAsk({
      title: 'Remove approved list entry',
      text: `${aslLabel(a)} is removed from the approved list.`,
      label: 'Remove',
      severity: 'danger',
      reason: false,
      run: () => http.delete(`/api/po/asl/${a.id}`),
    });

  const confirmAsk = async () => {
    if (!ask) return;
    const reason = askReason.trim();
    if (ask.reason && !reason) {
      setAskError('Enter a reason.');
      return;
    }
    setBusy(true);
    try {
      await ask.run(reason);
      setAskOpen(false);
      toast.add({ severity: 'success', summary: 'Done' });
      await reload();
    } catch (e) {
      setAskError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const openSite = s => {
    setDlgError('');
    setSiteEditId(s?.id ?? null);
    setSiteForm(s ? { ...s, addressLine2: s.addressLine2, region: s.region, postalCode: s.postalCode } : blankSite());
    setSiteOpen(true);
  };

  const saveSite = async e => {
    e?.preventDefault?.();
    if (siteForm.operatingUnitId == null) {
      setDlgError('Pick an operating unit.');
      return;
    }
    setBusy(true);
    setDlgError('');
    try {
      const url = `/api/po/suppliers/${supplierId}/sites` + (siteEditId ? `/${siteEditId}` : '');
      const body = { ...siteForm, code: siteForm.code.trim(), countryCode: siteForm.countryCode.trim().toUpperCase() };
      await (siteEditId ? http.put(url, body) : http.post(url, body));
      setSiteOpen(false);
      toast.add({ severity: 'success', summary: 'Site saved' });
      await reload();
    } catch (err) {
      setDlgError(errorText(err));
    } finally {
      setBusy(false);
    }
  };

  const openContact = c => {
    setDlgError('');
    setContactEditId(c?.id ?? null);
    setContactForm(c ? { siteId: c.siteId, name: c.name, title: c.title, email: c.email, phone: c.phone, isPrimary: c.isPrimary } : blankContact());
    setContactOpen(true);
  };

  const saveContact = async e => {
    e?.preventDefault?.();
    if (!contactForm.name.trim()) {
      setDlgError('Name is required.');
      return;
    }
    setBusy(true);
    setDlgError('');
    try {
      const url = `/api/po/suppliers/${supplierId}/contacts` + (contactEditId ? `/${contactEditId}` : '');
      const body = {
        ...contactForm,
        name: contactForm.name.trim(),
        title: contactForm.title || null,
        email: contactForm.email || null,
        phone: contactForm.phone || null,
      };
      await (contactEditId ? http.put(url, body) : http.post(url, body));
      setContactOpen(false);
      toast.add({ severity: 'success', summary: 'Contact saved' });
      await reload();
    } catch (err) {
      setDlgError(errorText(err));
    } finally {
      setBusy(false);
    }
  };

  const openBank = () => {
    setDlgError('');
    setBankForm(blankBank());
    setBankOpen(true);
  };

  const saveBank = async e => {
    e?.preventDefault?.();
    if (!isValidIban(bankForm.iban)) {
      setDlgError('Check the IBAN.');
      return;
    }
    setBusy(true);
    setDlgError('');
    try {
      await http.post(`/api/po/suppliers/${supplierId}/bank-accounts`, { ...bankForm, iban: normaliseIban(bankForm.iban) });
      setBankOpen(false);
      toast.add({
        severity: 'success',
        summary: 'Bank account saved',
        detail: detail?.supplier.status === 'Active' ? 'Waiting for approval.' : undefined,
      });
      await reload();
    } catch (err) {
      setDlgError(errorText(err));
    } finally {
      setBusy(false);
    }
  };

  const searchItems = async q => {
    const query = q.trim();
    if (!query) {
      setItemHits([]);
      return;
    }
    try {
      const r = await http.get('/api/inv/items', { params: { q: query, pageSize: '20' } });
      setItemHits(r.rows ?? []);
    } catch {
      setItemHits([]);
    }
  };

  const loadCategories = setId => {
    setAslCategoryId(null);
    if (setId == null) {
      setAslCatOpts([]);
      return;
    }
    http
      .get(`/api/inv/category-sets/${setId}/categories`)
      .then(cs => setAslCatOpts(cs.filter(c => c.isActive).map(c => ({ label: c.code, value: c.id }))))
      .catch(() => setAslCatOpts([]));
  };

  const openAsl = a => {
    setDlgError('');
    setAslEditId(a?.id ?? null);
    setAslForm(a ? { siteId: a.siteId, orgId: a.orgId, status: a.status, notes: a.notes } : blankAsl());
    const nextKind = a?.itemId != null || !a ? 'Item' : 'Category';
    setAslKind(nextKind);
    setAslItem(a?.itemId != null ? { id: a.itemId, code: itemCodes[a.itemId] ?? '#' + a.itemId } : null);
    setAslSet(null);
    setAslCategoryId(a?.categoryId ?? null);
    setAslCatOpts([]);
    if (nextKind === 'Category' && catSets.length === 0) loadAllCategoryCodes();
    setAslOpen(true);
  };

  const saveAsl = async e => {
    e?.preventDefault?.();
    const itemId = aslKind === 'Item' ? aslItem?.id ?? null : null;
    const categoryId = aslKind === 'Category' ? aslCategoryId : null;
    if ((itemId == null) === (categoryId == null)) {
      setDlgError('Pick one item or one category.');
      return;
    }
    const body = {
      supplierId,
      siteId: aslForm.siteId,
      itemId,
      categoryId,
      orgId: aslForm.orgId,
      status: aslForm.status,
      notes: aslForm.notes || null,
    };
    setBusy(true);
    setDlgError('');
    try {
      await (aslEditId ? http.put(`/api/po/asl/${aslEditId}`, body) : http.post('/api/po/asl', body));
      setAslOpen(false);
      toast.add({ severity: 'success', summary: 'Approved list saved' });
      await reload();
    } catch (err) {
      setDlgError(errorText(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <style>{`
        .sd-hint { font-size: .8rem; color: var(--ui-text-muted); margin-top: .25rem; }
        .sd-hint.bad { color: var(--ui-danger-text); }
        .sd-mono { font-family: monospace; }
        .sd-note { margin: .5rem 0 0; }
        .sd-dupes { margin: .5rem 0 0; padding-inline-start: 1.25rem; }
        .sd-rtl { direction: rtl; }
      `}</style>

      <PageHeader title={detail ? detail.supplier.number : 'New supplier'} subtitle={detail?.supplier.name ?? ''}>
        {detail && (
          <>
            <UiTag severity={statusSeverity(detail.supplier.status)} value={statusLabel(detail.supplier.status)} />
            {detail.supplier.onHold && <UiTag severity="warn" value="On hold" />}
          </>
        )}
        {canManage && !busy && (
          <>
            {isNew && <UiButton icon="search" label="Check duplicates" severity="secondary" outlined onClick={checkDuplicates} />}
            <UiButton icon="save" label="Save" loading={busy} onClick={save} />
            {detail && (
              <>
                {detail.supplier.status === 'Draft' && <UiButton icon="check-circle" label="Submit for approval" severity="success" onClick={submit} />}
                {detail.supplier.status !== 'Blacklisted' && detail.supplier.status !== 'Inactive' && (
                  <>
                    {detail.supplier.onHold ? (
                      <UiButton icon="replay" label="Release hold" severity="secondary" outlined onClick={release} />
                    ) : (
                      <UiButton icon="hourglass" label="Hold" severity="warn" outlined onClick={holdAsk} />
                    )}
                    <UiButton icon="ban" label="Blacklist" severity="danger" outlined onClick={blacklistAsk} />
                  </>
                )}
                {detail.supplier.status === 'Inactive' ? (
                  <UiButton icon="replay" label="Reactivate" severity="success" outlined onClick={reactivateAsk} />
                ) : (
                  detail.supplier.status !== 'Blacklisted' && (
                    <UiButton icon="ban" label="Deactivate" severity="secondary" outlined onClick={deactivateAsk} />
                  )
                )}
              </>
            )}
          </>
        )}
      </PageHeader>

      {loadError && <UiMessage severity="error">{loadError}</UiMessage>}
      {loading && (
        <p className="muted" role="status">
          Loading supplier...
        </p>
      )}

      {duplicates && (
        <div className="surface-card" role="region" aria-label="Possible duplicates">
          {duplicates.length ? (
            <>
              <strong>Possible duplicates: {duplicates.length}</strong>
              <ul className="sd-dupes">
                {duplicates.map(m => (
                  <li key={m.id}>
                    <a href={'/po/suppliers/' + m.id}>{m.number}</a> {m.name}{' '}
                    <span className="muted">
                      VAT {m.vatNumber ?? '-'}, CR {m.crNumber ?? '-'}, {statusLabel(m.status)}
                    </span>
                  </li>
                ))}
              </ul>
              <span className="sd-hint">Review these before saving a new supplier.</span>
            </>
          ) : (
            <span>No possible duplicates found.</span>
          )}
        </div>
      )}

      {(detail?.pendingChanges ?? []).map(r => (
        <UiMessage key={r.id} severity="warn">
          <strong>Pending change{r.siteId ? ' (site address)' : ''}</strong>, waiting for approval:
          {changeLines(r).map(l => (
            <div key={l.field}>
              {l.field}: {l.old} → <strong>{l.new}</strong>
            </div>
          ))}
        </UiMessage>
      ))}

      <section className="surface-card" aria-label="Supplier master data">
        <div className="form-grid">
          <div className="field">
            <label htmlFor="sName">Name</label>
            <input className="ui-input" id="sName" maxLength={150} required value={form.name} onChange={e => setForm(f => ({ ...f, name: e.target.value }))} disabled={!canManage} />
          </div>
          <div className="field">
            <label htmlFor="sNameAr">Arabic name</label>
            <input
              className="ui-input sd-rtl"
              id="sNameAr"
              dir="rtl"
              lang="ar"
              maxLength={150}
              value={form.nameAr ?? ''}
              onChange={e => setForm(f => ({ ...f, nameAr: e.target.value || null }))}
              disabled={!canManage}
            />
          </div>
          <div className="field">
            <label htmlFor="sType">Type</label>
            <UiSelect inputId="sType" optionLabel="label" optionValue="value" options={TYPE_OPTS} value={form.type} onChange={v => setForm(f => ({ ...f, type: v }))} disabled={!canManage} />
          </div>
          <div className="field">
            <label htmlFor="sVat">VAT number</label>
            <input
              className="ui-input sd-mono"
              id="sVat"
              maxLength={15}
              value={form.vatNumber ?? ''}
              onChange={e => setForm(f => ({ ...f, vatNumber: e.target.value || null }))}
              disabled={!canManage}
              aria-describedby="vatHint"
            />
            <div id="vatHint" className={`sd-hint ${vatBad ? 'bad' : ''}`.trim()}>
              {vatHint()}
            </div>
          </div>
          <div className="field">
            <label htmlFor="sCr">CR number</label>
            <input
              className="ui-input sd-mono"
              id="sCr"
              maxLength={20}
              value={form.crNumber ?? ''}
              onChange={e => setForm(f => ({ ...f, crNumber: e.target.value || null }))}
              disabled={!canManage}
            />
          </div>
          <div className="field">
            <label htmlFor="sCountry">Country (ISO)</label>
            <input
              className="ui-input sd-mono"
              id="sCountry"
              maxLength={2}
              value={form.countryCode}
              onChange={e => setForm(f => ({ ...f, countryCode: e.target.value }))}
              disabled={!canManage}
            />
          </div>
          <div className="field">
            <label htmlFor="sClass">Classification</label>
            <input
              className="ui-input"
              id="sClass"
              maxLength={30}
              value={form.classification ?? ''}
              onChange={e => setForm(f => ({ ...f, classification: e.target.value || null }))}
              disabled={!canManage}
            />
          </div>
          <div className="field">
            <label htmlFor="sTerms">Payment term</label>
            <UiSelect
              inputId="sTerms"
              optionLabel="label"
              optionValue="value"
              options={terms}
              value={form.paymentTermId}
              onChange={v => setForm(f => ({ ...f, paymentTermId: v }))}
              showClear
              filter
              disabled={!canManage}
              placeholder="None"
            />
          </div>
          <div className="field">
            <label htmlFor="sCur">Currency</label>
            <UiSelect
              inputId="sCur"
              optionLabel="label"
              optionValue="value"
              options={currencies}
              value={form.currency}
              onChange={v => setForm(f => ({ ...f, currency: v }))}
              filter
              disabled={!canManage}
            />
          </div>
          <div className="field check">
            <UiCheckbox inputId="sWht" binary checked={form.whtApplicable} onChange={v => setForm(f => ({ ...f, whtApplicable: v }))} disabled={!canManage} />
            <label htmlFor="sWht">WHT applicable</label>
          </div>
          {form.whtApplicable && (
            <div className="field">
              <label htmlFor="sWhtCode">WHT tax code</label>
              <UiSelect
                inputId="sWhtCode"
                optionLabel="label"
                optionValue="value"
                options={whtCodes}
                value={form.whtTaxCodeId}
                onChange={v => setForm(f => ({ ...f, whtTaxCodeId: v }))}
                filter
                disabled={!canManage}
                placeholder="Select WHT code"
              />
            </div>
          )}
        </div>
      </section>

      {detail && (
        <UiTabs value={tab} onValueChange={setTab}>
          <UiTab value="sites" label="Sites">
            <div className="mb-3">{canManage && <UiButton icon="plus" label="Add site" onClick={() => openSite()} />}</div>
            <UiTableWrap maxHeight="none">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Code</th>
                    <th>Name</th>
                    <th>Operating unit</th>
                    <th>City</th>
                    <th>Purchasing</th>
                    <th>Pay</th>
                    <th>Active</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {detail.sites.map(s => (
                    <tr key={s.id}>
                      <td className="sd-mono">{s.code}</td>
                      <td>{s.name}</td>
                      <td>{ouName(s.operatingUnitId)}</td>
                      <td>{s.city}</td>
                      <td>{yes(s.isPurchasing)}</td>
                      <td>{yes(s.isPay)}</td>
                      <td>
                        <UiTag severity={s.isActive ? 'success' : 'secondary'} value={s.isActive ? 'Active' : 'Inactive'} />
                      </td>
                      <td className="actions">
                        {canManage && s.isActive && (
                          <>
                            <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit site" onClick={() => openSite(s)} />
                            <UiButton icon="ban" text severity="danger" ariaLabel="Deactivate site" onClick={() => deactivateSiteAsk(s)} />
                          </>
                        )}
                      </td>
                    </tr>
                  ))}
                  {!detail.sites.length && (
                    <tr>
                      <td colSpan={8}>
                        <EmptyState title="No sites yet" message="Add a site for each operating unit that buys from this supplier." />
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>

          <UiTab value="contacts" label="Contacts">
            <div className="mb-3">{canManage && <UiButton icon="plus" label="Add contact" onClick={() => openContact()} />}</div>
            <UiTableWrap maxHeight="none">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Name</th>
                    <th>Title</th>
                    <th>Email</th>
                    <th>Phone</th>
                    <th>Site</th>
                    <th>Primary</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {activeContacts.map(c => (
                    <tr key={c.id}>
                      <td>{c.name}</td>
                      <td>{c.title ?? ''}</td>
                      <td>{c.email ?? ''}</td>
                      <td>{c.phone ?? ''}</td>
                      <td>{siteCode(c.siteId)}</td>
                      <td>{yes(c.isPrimary)}</td>
                      <td className="actions">
                        {canManage && (
                          <>
                            <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit contact" onClick={() => openContact(c)} />
                            <UiButton icon="ban" text severity="danger" ariaLabel="Deactivate contact" onClick={() => deactivateContactAsk(c)} />
                          </>
                        )}
                      </td>
                    </tr>
                  ))}
                  {!activeContacts.length && (
                    <tr>
                      <td colSpan={7}>
                        <EmptyState title="No contacts yet" />
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>

          <UiTab value="banks" label="Bank accounts">
            <p className="muted sd-note">
              Bank details are approved before they are used. On an active supplier a new account waits for approval and stays inactive until then. Account numbers are masked.
            </p>
            <div className="mb-3">{canManage && <UiButton icon="plus" label="Add bank account" onClick={openBank} />}</div>
            <UiTableWrap maxHeight="none">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Bank</th>
                    <th>Account name</th>
                    <th>Account</th>
                    <th>IBAN</th>
                    <th>Currency</th>
                    <th>Status</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {detail.bankAccounts.map(b => (
                    <tr key={b.id}>
                      <td>
                        {b.bankName}
                        {b.isPrimary && <span className="muted"> · primary</span>}
                      </td>
                      <td>{b.accountName}</td>
                      <td className="sd-mono">{revealed[b.id]?.accountNumber ?? maskAccount(b.last4)}</td>
                      <td className="sd-mono">
                        {revealed[b.id]?.iban ?? maskAccount(b.ibanLast4)}
                        {canManage && (
                          <UiButton
                            icon={revealed[b.id] ? 'eye-slash' : 'eye'}
                            text
                            ariaLabel={`${revealed[b.id] ? 'Hide' : 'Show'} full bank numbers`}
                            onClick={() => toggleReveal(b)}
                          />
                        )}
                      </td>
                      <td>{b.currency}</td>
                      <td>
                        {b.status === 'PendingApproval' ? (
                          <>
                            <UiTag severity="warn" value="Pending approval" />
                            <div className="sd-hint">Waiting for approval. Not used for payments yet.</div>
                          </>
                        ) : (
                          <UiTag severity={b.status === 'Active' ? 'success' : 'secondary'} value={b.status} />
                        )}
                      </td>
                      <td className="actions">
                        {canManage && b.status !== 'Inactive' && (
                          <UiButton icon="ban" text severity="danger" ariaLabel="Deactivate bank account" onClick={() => deactivateBankAsk(b)} />
                        )}
                      </td>
                    </tr>
                  ))}
                  {!detail.bankAccounts.length && (
                    <tr>
                      <td colSpan={7}>
                        <EmptyState title="No bank accounts" message="Add a bank account before paying this supplier by bank transfer." />
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>

          <UiTab value="approvals" label="Approvals">
            <ApprovalHistory documentType="SUPPLIER" documentId={detail.supplier.id} version={detail.supplier.status} />
          </UiTab>

          <UiTab value="changes" label="Change requests">
            <UiTableWrap maxHeight="none">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Requested</th>
                    <th>Applies to</th>
                    <th>Changes</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {changeRequests.map(r => (
                    <tr key={r.id}>
                      <td>{r.requestedAt.slice(0, 10)}</td>
                      <td>{r.siteId ? 'Site address' : 'Supplier'}</td>
                      <td>
                        {changeLines(r).map(l => (
                          <div key={l.field}>
                            {l.field}: <span className="muted">{l.old}</span> → {l.new}
                          </div>
                        ))}
                      </td>
                      <td>
                        <UiTag severity={r.status === 'Approved' ? 'success' : r.status === 'Pending' ? 'warn' : 'danger'} value={r.status} />
                      </td>
                    </tr>
                  ))}
                  {!changeRequests.length && (
                    <tr>
                      <td colSpan={4}>
                        <EmptyState
                          title="No change requests"
                          message="Changes to name, VAT, CR, WHT, payment term or site addresses of an active supplier are approved before they apply."
                        />
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>

          <UiTab value="asl" label="Approved items">
            <div className="mb-3">{canManage && <UiButton icon="plus" label="Add entry" onClick={() => openAsl()} />}</div>
            <UiTableWrap maxHeight="none">
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Item or category</th>
                    <th>Organisation</th>
                    <th>Site</th>
                    <th>Status</th>
                    <th>Notes</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {asl.map(a => (
                    <tr key={a.id}>
                      <td>{aslLabel(a)}</td>
                      <td>{orgName(a.orgId)}</td>
                      <td>{siteCode(a.siteId)}</td>
                      <td>
                        <UiTag severity={a.status === 'Approved' ? 'success' : 'danger'} value={a.status} />
                      </td>
                      <td>{a.notes ?? ''}</td>
                      <td className="actions">
                        {canManage && (
                          <>
                            <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit approved list entry" onClick={() => openAsl(a)} />
                            <UiButton icon="trash" text severity="danger" ariaLabel="Remove approved list entry" onClick={() => removeAslAsk(a)} />
                          </>
                        )}
                      </td>
                    </tr>
                  ))}
                  {!asl.length && (
                    <tr>
                      <td colSpan={6}>
                        <EmptyState title="Nothing on the approved list" message="Items bought from this supplier are not checked until they are added here." />
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>
        </UiTabs>
      )}

      {!isNew && !detail && !loading && !loadError && <EmptyState title="Supplier not found" />}

      <UiDialog
        header={ask?.title ?? ''}
        visible={askOpen}
        onVisibleChange={setAskOpen}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setAskOpen(false)} />
            <UiButton label={ask?.label ?? 'Confirm'} severity={ask?.severity ?? 'primary'} loading={busy} onClick={confirmAsk} />
          </>
        }
      >
        <p>{ask?.text}</p>
        {ask?.reason && (
          <div className="field">
            <label htmlFor="askReason">Reason (required)</label>
            <textarea className="ui-textarea" id="askReason" rows={3} maxLength={500} value={askReason} onChange={e => setAskReason(e.target.value)} />
          </div>
        )}
        {askError && (
          <p className="sd-hint bad" role="alert">
            {askError}
          </p>
        )}
      </UiDialog>

      <UiDialog
        header={siteEditId ? 'Edit site' : 'New site'}
        visible={siteOpen}
        onVisibleChange={setSiteOpen}
        width="min(640px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setSiteOpen(false)} />
            <UiButton label="Save" loading={busy} onClick={saveSite} />
          </>
        }
      >
        <form className="form-grid" id="siteForm" onSubmit={saveSite}>
          <div className="field">
            <label htmlFor="stCode">Code</label>
            <input className="ui-input sd-mono" id="stCode" maxLength={15} required value={siteForm.code} onChange={e => setSiteForm(f => ({ ...f, code: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="stName">Name</label>
            <input className="ui-input" id="stName" maxLength={150} required value={siteForm.name} onChange={e => setSiteForm(f => ({ ...f, name: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="stOu">Operating unit</label>
            <UiSelect
              inputId="stOu"
              optionLabel="label"
              optionValue="value"
              options={ous}
              value={siteForm.operatingUnitId}
              onChange={v => setSiteForm(f => ({ ...f, operatingUnitId: v }))}
              filter
              placeholder="Select unit"
            />
          </div>
          <div className="field">
            <label htmlFor="stCountry">Country (ISO)</label>
            <input className="ui-input sd-mono" id="stCountry" maxLength={2} required value={siteForm.countryCode} onChange={e => setSiteForm(f => ({ ...f, countryCode: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="stA1">Address line 1</label>
            <input className="ui-input" id="stA1" maxLength={200} required value={siteForm.addressLine1} onChange={e => setSiteForm(f => ({ ...f, addressLine1: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="stA2">Address line 2</label>
            <input className="ui-input" id="stA2" maxLength={200} value={siteForm.addressLine2 ?? ''} onChange={e => setSiteForm(f => ({ ...f, addressLine2: e.target.value || null }))} />
          </div>
          <div className="field">
            <label htmlFor="stCity">City</label>
            <input className="ui-input" id="stCity" maxLength={100} required value={siteForm.city} onChange={e => setSiteForm(f => ({ ...f, city: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="stRegion">Region</label>
            <input className="ui-input" id="stRegion" maxLength={100} value={siteForm.region ?? ''} onChange={e => setSiteForm(f => ({ ...f, region: e.target.value || null }))} />
          </div>
          <div className="field">
            <label htmlFor="stPostal">Postal code</label>
            <input className="ui-input" id="stPostal" maxLength={20} value={siteForm.postalCode ?? ''} onChange={e => setSiteForm(f => ({ ...f, postalCode: e.target.value || null }))} />
          </div>
          <div className="field check">
            <UiCheckbox inputId="stBuy" binary checked={siteForm.isPurchasing} onChange={v => setSiteForm(f => ({ ...f, isPurchasing: v }))} />
            <label htmlFor="stBuy">Purchasing site</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="stPay" binary checked={siteForm.isPay} onChange={v => setSiteForm(f => ({ ...f, isPay: v }))} />
            <label htmlFor="stPay">Pay site</label>
          </div>
          <div className="field check">
            <UiCheckbox inputId="stPor" binary checked={siteForm.payOnReceipt} onChange={v => setSiteForm(f => ({ ...f, payOnReceipt: v }))} disabled={!siteForm.isPay} />
            <label htmlFor="stPor">Pay on receipt (receipts are invoiced automatically every night)</label>
          </div>
          <div className="field col-span-full">
            <label htmlFor="stLiab">Liability account</label>
            <ApAccountPicker
              inputId="stLiab"
              ariaLabel="Liability account"
              ouId={siteForm.operatingUnitId}
              value={siteForm.liabilityAccountId}
              onChange={v => setSiteForm(f => ({ ...f, liabilityAccountId: v }))}
            />
            <small className="muted">AP invoices of this site credit this account. Leave empty to use the AP setup account of the operating unit.</small>
          </div>
        </form>
        {dlgError && (
          <p className="sd-hint bad" role="alert">
            {dlgError}
          </p>
        )}
      </UiDialog>

      <UiDialog
        header={contactEditId ? 'Edit contact' : 'New contact'}
        visible={contactOpen}
        onVisibleChange={setContactOpen}
        width="min(520px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setContactOpen(false)} />
            <UiButton label="Save" loading={busy} onClick={saveContact} />
          </>
        }
      >
        <form className="form-grid cols-1" id="contactForm" onSubmit={saveContact}>
          <div className="field">
            <label htmlFor="cName">Name</label>
            <input className="ui-input" id="cName" maxLength={150} required value={contactForm.name} onChange={e => setContactForm(f => ({ ...f, name: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="cTitle">Title</label>
            <input className="ui-input" id="cTitle" maxLength={100} value={contactForm.title ?? ''} onChange={e => setContactForm(f => ({ ...f, title: e.target.value || null }))} />
          </div>
          <div className="field">
            <label htmlFor="cEmail">Email</label>
            <input className="ui-input" id="cEmail" type="email" maxLength={254} value={contactForm.email ?? ''} onChange={e => setContactForm(f => ({ ...f, email: e.target.value || null }))} />
          </div>
          <div className="field">
            <label htmlFor="cPhone">Phone</label>
            <input className="ui-input" id="cPhone" maxLength={30} value={contactForm.phone ?? ''} onChange={e => setContactForm(f => ({ ...f, phone: e.target.value || null }))} />
          </div>
          <div className="field">
            <label htmlFor="cSite">Site</label>
            <UiSelect
              inputId="cSite"
              optionLabel="label"
              optionValue="value"
              options={siteOpts}
              value={contactForm.siteId}
              onChange={v => setContactForm(f => ({ ...f, siteId: v }))}
              showClear
              placeholder="Whole supplier"
            />
          </div>
          <div className="field check">
            <UiCheckbox inputId="cPrimary" binary checked={contactForm.isPrimary} onChange={v => setContactForm(f => ({ ...f, isPrimary: v }))} />
            <label htmlFor="cPrimary">Primary contact</label>
          </div>
        </form>
        {dlgError && (
          <p className="sd-hint bad" role="alert">
            {dlgError}
          </p>
        )}
      </UiDialog>

      <UiDialog
        header="New bank account"
        visible={bankOpen}
        onVisibleChange={setBankOpen}
        width="min(560px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setBankOpen(false)} />
            <UiButton label="Save" disabled={ibanBad || !bankForm.iban} loading={busy} onClick={saveBank} />
          </>
        }
      >
        <form className="form-grid cols-1" id="bankForm" onSubmit={saveBank}>
          <div className="field">
            <label htmlFor="bBank">Bank name</label>
            <input className="ui-input" id="bBank" maxLength={150} required value={bankForm.bankName} onChange={e => setBankForm(f => ({ ...f, bankName: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="bAcc">Account name</label>
            <input className="ui-input" id="bAcc" maxLength={150} required value={bankForm.accountName} onChange={e => setBankForm(f => ({ ...f, accountName: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="bNum">Account number</label>
            <input
              className="ui-input sd-mono"
              id="bNum"
              maxLength={34}
              required
              value={bankForm.accountNumber}
              onChange={e => setBankForm(f => ({ ...f, accountNumber: e.target.value }))}
              autoComplete="off"
            />
          </div>
          <div className="field">
            <label htmlFor="bIban">IBAN</label>
            <input
              className="ui-input sd-mono"
              id="bIban"
              maxLength={40}
              required
              value={bankForm.iban}
              onChange={e => setBankForm(f => ({ ...f, iban: e.target.value }))}
              autoComplete="off"
              aria-describedby="ibanHint"
            />
            <div id="ibanHint" className={`sd-hint ${ibanBad ? 'bad' : ''}`.trim()}>
              {ibanBad ? 'Check the IBAN: the country layout or check digits are wrong.' : 'Saudi IBANs are SA followed by 22 digits.'}
            </div>
          </div>
          <div className="field">
            <label htmlFor="bSwift">SWIFT code</label>
            <input className="ui-input sd-mono" id="bSwift" maxLength={11} value={bankForm.swiftCode ?? ''} onChange={e => setBankForm(f => ({ ...f, swiftCode: e.target.value || null }))} />
          </div>
          <div className="field">
            <label htmlFor="bCur">Currency</label>
            <UiSelect inputId="bCur" optionLabel="label" optionValue="value" options={currencies} value={bankForm.currency} onChange={v => setBankForm(f => ({ ...f, currency: v }))} />
          </div>
          <div className="field">
            <label htmlFor="bSite">Site</label>
            <UiSelect
              inputId="bSite"
              optionLabel="label"
              optionValue="value"
              options={siteOpts}
              value={bankForm.siteId}
              onChange={v => setBankForm(f => ({ ...f, siteId: v }))}
              showClear
              placeholder="Whole supplier"
            />
          </div>
          <div className="field check">
            <UiCheckbox inputId="bPrimary" binary checked={bankForm.isPrimary} onChange={v => setBankForm(f => ({ ...f, isPrimary: v }))} />
            <label htmlFor="bPrimary">Primary account</label>
          </div>
        </form>
        <p className="sd-hint">On an active supplier this account needs approval before it is used. Saving sends it for approval.</p>
        {dlgError && (
          <p className="sd-hint bad" role="alert">
            {dlgError}
          </p>
        )}
      </UiDialog>

      <UiDialog
        header={aslEditId ? 'Edit approved list entry' : 'New approved list entry'}
        visible={aslOpen}
        onVisibleChange={setAslOpen}
        width="min(560px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setAslOpen(false)} />
            <UiButton label="Save" loading={busy} onClick={saveAsl} />
          </>
        }
      >
        <form className="form-grid cols-1" id="aslForm" onSubmit={saveAsl}>
          {!aslEditId && (
            <div className="field">
              <label htmlFor="aKind">Applies to</label>
              <UiSelect inputId="aKind" optionLabel="label" optionValue="value" options={ASL_KINDS} value={aslKind} onChange={setAslKind} />
            </div>
          )}
          {aslKind === 'Item' ? (
            <div className="field">
              <label htmlFor="aItem">Item</label>
              <UiAutocomplete
                inputId="aItem"
                ariaLabel="Item"
                value={aslItem}
                onChange={setAslItem}
                suggestions={itemHits}
                optionLabel="code"
                forceSelection
                completeMethod={searchItems}
                placeholder="Type an item code or description"
              />
            </div>
          ) : (
            <>
              <div className="field">
                <label htmlFor="aSet">Category set</label>
                <UiSelect
                  inputId="aSet"
                  optionLabel="label"
                  optionValue="value"
                  options={catSets}
                  value={aslSet}
                  onChange={v => {
                    setAslSet(v);
                    loadCategories(v);
                  }}
                  placeholder="Select set"
                />
              </div>
              <div className="field">
                <label htmlFor="aCat">Category</label>
                <UiSelect
                  inputId="aCat"
                  optionLabel="label"
                  optionValue="value"
                  options={aslCatOpts}
                  value={aslCategoryId}
                  onChange={setAslCategoryId}
                  filter
                  placeholder="Select category"
                />
              </div>
            </>
          )}
          <div className="field">
            <label htmlFor="aOrg">Organisation</label>
            <UiSelect
              inputId="aOrg"
              optionLabel="label"
              optionValue="value"
              options={orgs}
              value={aslForm.orgId}
              onChange={v => setAslForm(f => ({ ...f, orgId: v }))}
              showClear
              placeholder="All organisations"
            />
          </div>
          <div className="field">
            <label htmlFor="aSite">Site</label>
            <UiSelect
              inputId="aSite"
              optionLabel="label"
              optionValue="value"
              options={siteOpts}
              value={aslForm.siteId}
              onChange={v => setAslForm(f => ({ ...f, siteId: v }))}
              showClear
              placeholder="Whole supplier"
            />
          </div>
          <div className="field">
            <label htmlFor="aStatus">Status</label>
            <UiSelect
              inputId="aStatus"
              optionLabel="label"
              optionValue="value"
              options={ASL_STATUSES}
              value={aslForm.status}
              onChange={v => setAslForm(f => ({ ...f, status: v }))}
            />
          </div>
          <div className="field">
            <label htmlFor="aNotes">Notes</label>
            <input className="ui-input" id="aNotes" maxLength={500} value={aslForm.notes ?? ''} onChange={e => setAslForm(f => ({ ...f, notes: e.target.value || null }))} />
          </div>
        </form>
        {dlgError && (
          <p className="sd-hint bad" role="alert">
            {dlgError}
          </p>
        )}
      </UiDialog>
    </>
  );
}
