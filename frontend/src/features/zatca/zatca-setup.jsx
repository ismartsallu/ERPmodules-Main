import { useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import {
  EmptyState,
  PageHeader,
  UiButton,
  UiDialog,
  UiMessage,
  UiSelect,
  UiSwitch,
  UiTableWrap,
  UiTag,
  fmtDate,
  humanize,
  useToast,
} from '@/components/ui';

const STEPS = [
  { status: 'New', label: 'Generate CSR' },
  { status: 'CsrGenerated', label: 'Enter OTP and request compliance CSID' },
  { status: 'ComplianceIssued', label: 'Run compliance checks' },
  { status: 'ComplianceChecked', label: 'Request production CSID' },
  { status: 'Active', label: 'Active' },
];

const ENVS = ['Sandbox', 'Simulation', 'Production'];

export const deviceSeverity = s =>
  s === 'Active' ? 'success' : s === 'Revoked' ? 'danger' : s === 'New' ? 'secondary' : 'info';

/** Seller details per legal entity, EGS devices and the onboarding stepper (CSR, compliance CSID, compliance checks, production CSID). */
export function ZatcaSetupPage() {
  const toast = useToast();
  const auth = useAuth();

  const [entities, setEntities] = useState([]);
  const [leId, setLeId] = useState(null);
  const [setup, setSetup] = useState(null);
  const [devices, setDevices] = useState([]);
  const [dev, setDev] = useState(null);
  const [checks, setChecks] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [newOpen, setNewOpen] = useState(false);
  const [dlgOpen, setDlgOpen] = useState(false);
  const [otp, setOtp] = useState('');
  const [nd, setNd] = useState({ name: '', organizationUnit: '', invoiceTypes: '1100', commonName: '' });

  const idx = d => Math.max(0, STEPS.findIndex(s => s.status === d.status));

  const pick = async id => {
    setLeId(id);
    if (!id) return;
    setLoading(true);
    try {
      setSetup(await http.get('/api/zatca/setup', { params: { legalEntityId: String(id) } }));
      setDevices(await http.get('/api/zatca/devices', { params: { legalEntityId: String(id) } }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load ZATCA setup', detail: errorText(e) });
    }
    setLoading(false);
  };

  useEffect(() => {
    http
      .get('/api/org/legal-entities')
      .then(v => {
        setEntities(v);
        if (v.length) pick(v[0].id);
      })
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load legal entities', detail: errorText(e) }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const patchSetup = patch => setSetup(s => (s ? { ...s, ...patch } : s));

  const save = async () => {
    if (!setup) return;
    setBusy(true);
    try {
      await http.put('/api/zatca/setup', setup);
      toast.add({ severity: 'success', summary: 'ZATCA setup saved' });
      await pick(setup.legalEntityId);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not save', detail: errorText(e) });
    }
    setBusy(false);
  };

  const openNew = () => {
    setNd({ name: '', organizationUnit: '', invoiceTypes: '1100', commonName: '' });
    setNewOpen(true);
  };

  const create = async () => {
    setBusy(true);
    try {
      await http.post('/api/zatca/devices', {
        legalEntityId: leId,
        ...nd,
        commonName: nd.commonName || null,
      });
      setNewOpen(false);
      await pick(leId);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not create the device', detail: errorText(e) });
    }
    setBusy(false);
  };

  const open = d => {
    setDev(d);
    setChecks([]);
    setError('');
    setOtp('');
    setDlgOpen(true);
  };

  const run = async (d, step, body = null) => {
    setBusy(true);
    setError('');
    try {
      setDev(await http.post(`/api/zatca/devices/${d.id}/${step}`, body));
      await pick(leId);
    } catch (e) {
      setError(errorText(e));
    }
    setBusy(false);
  };

  const check = async d => {
    setBusy(true);
    setError('');
    try {
      const r = await http.post(`/api/zatca/devices/${d.id}/compliance-check`, null);
      setDev(r.device);
      setChecks(r.results);
      if (r.results.some(c => !c.passed)) {
        setError('Some compliance checks failed. Fix the setup and run them again.');
      }
      await pick(leId);
    } catch (e) {
      setError(errorText(e));
    }
    setBusy(false);
  };

  return (
    <>
      <PageHeader title="ZATCA setup" subtitle="FATOORA phase 2 seller details and EGS devices" />
      <section className="toolbar" aria-label="Legal entity">
        <div className="field">
          <label htmlFor="zs-le">Legal entity</label>
          <UiSelect
            inputId="zs-le"
            options={entities}
            optionLabel="name"
            optionValue="id"
            value={leId}
            onChange={pick}
            placeholder="Select legal entity"
            ariaLabel="Legal entity"
          />
        </div>
      </section>

      {setup && (
        <>
          <div className="surface-card">
            <h3 className="card-title">Seller</h3>
            <p className="text-muted">
              Name, VAT and CR come from the legal entity: {setup.legalEntityName} / VAT {setup.vatNumber ?? '-'} / CR{' '}
              {setup.crNumber ?? '-'}.
            </p>
            <div className="form-grid cols-3">
              <div className="field">
                <label htmlFor="zs-ar">
                  Seller name (Arabic)<span className="req">*</span>
                </label>
                <input
                  id="zs-ar"
                  className="ui-input"
                  dir="rtl"
                  value={setup.sellerNameAr ?? ''}
                  onChange={e => patchSetup({ sellerNameAr: e.target.value })}
                  maxLength={200}
                />
              </div>
              <div className="field">
                <label htmlFor="zs-st">
                  Street<span className="req">*</span>
                </label>
                <input
                  id="zs-st"
                  className="ui-input"
                  value={setup.streetName ?? ''}
                  onChange={e => patchSetup({ streetName: e.target.value })}
                  maxLength={200}
                />
              </div>
              <div className="field">
                <label htmlFor="zs-bn">
                  Building number (4 digits)<span className="req">*</span>
                </label>
                <input
                  id="zs-bn"
                  className="ui-input"
                  value={setup.buildingNumber ?? ''}
                  onChange={e => patchSetup({ buildingNumber: e.target.value })}
                  maxLength={4}
                />
              </div>
              <div className="field">
                <label htmlFor="zs-an">Additional number</label>
                <input
                  id="zs-an"
                  className="ui-input"
                  value={setup.additionalNumber ?? ''}
                  onChange={e => patchSetup({ additionalNumber: e.target.value })}
                  maxLength={10}
                />
              </div>
              <div className="field">
                <label htmlFor="zs-di">
                  District<span className="req">*</span>
                </label>
                <input
                  id="zs-di"
                  className="ui-input"
                  value={setup.district ?? ''}
                  onChange={e => patchSetup({ district: e.target.value })}
                  maxLength={100}
                />
              </div>
              <div className="field">
                <label htmlFor="zs-ci">
                  City<span className="req">*</span>
                </label>
                <input
                  id="zs-ci"
                  className="ui-input"
                  value={setup.city ?? ''}
                  onChange={e => patchSetup({ city: e.target.value })}
                  maxLength={100}
                />
              </div>
              <div className="field">
                <label htmlFor="zs-pc">
                  Postal code (5 digits)<span className="req">*</span>
                </label>
                <input
                  id="zs-pc"
                  className="ui-input"
                  value={setup.postalCode ?? ''}
                  onChange={e => patchSetup({ postalCode: e.target.value })}
                  maxLength={5}
                />
              </div>
              <div className="field">
                <label htmlFor="zs-rg">Region</label>
                <input
                  id="zs-rg"
                  className="ui-input"
                  value={setup.region ?? ''}
                  onChange={e => patchSetup({ region: e.target.value })}
                  maxLength={100}
                />
              </div>
              <div className="field">
                <label htmlFor="zs-bc">
                  Business category<span className="req">*</span>
                </label>
                <input
                  id="zs-bc"
                  className="ui-input"
                  value={setup.businessCategory ?? ''}
                  onChange={e => patchSetup({ businessCategory: e.target.value })}
                  maxLength={100}
                />
              </div>
              <div className="field">
                <label htmlFor="zs-env">Environment</label>
                <UiSelect
                  inputId="zs-env"
                  options={ENVS}
                  value={setup.environment}
                  onChange={v => patchSetup({ environment: v })}
                  ariaLabel="Environment"
                />
              </div>
              <div className="field">
                <label htmlFor="zs-en">E-invoicing enabled</label>
                <UiSwitch
                  inputId="zs-en"
                  checked={setup.isEnabled}
                  onChange={v => patchSetup({ isEnabled: v })}
                  ariaLabel="E-invoicing enabled"
                />
                <small className="hint">Off: AR completes invoices without e-invoicing (before go-live).</small>
              </div>
            </div>
            {auth.can('ZATCA.MANAGE') && (
              <div className="form-actions">
                <UiButton label="Save setup" loading={busy} onClick={save} />
              </div>
            )}
          </div>

          <div className="surface-card mt-4">
            <div className="flex items-center justify-between">
              <h3 className="card-title">Devices (EGS units)</h3>
              {auth.can('ZATCA.MANAGE') && setup.exists && (
                <UiButton icon="plus" label="New device" severity="secondary" outlined onClick={openNew} />
              )}
            </div>
            {!setup.exists && <UiMessage severity="info">Save the seller setup before adding devices.</UiMessage>}
            <UiTableWrap loading={loading}>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Name</th>
                    <th>Branch (OU)</th>
                    <th>Types</th>
                    <th>Status</th>
                    <th>Certificate expires</th>
                    <th className="num">Last ICV</th>
                    <th></th>
                  </tr>
                </thead>
                <tbody>
                  {devices.length === 0 ? (
                    <tr>
                      <td colSpan={7}>
                        <EmptyState title="No devices" message="Add an EGS device to start onboarding." />
                      </td>
                    </tr>
                  ) : (
                    devices.map(d => (
                      <tr key={d.id}>
                        <td>
                          <b>{d.name}</b>
                          <div className="text-muted text-xs">{d.serialNumber}</div>
                        </td>
                        <td>{d.organizationUnit}</td>
                        <td>{d.invoiceTypes}</td>
                        <td>
                          <UiTag value={d.status} severity={deviceSeverity(d.status)} />
                        </td>
                        <td>{d.certificateExpiresAt ? fmtDate(d.certificateExpiresAt, 'yyyy-MM-dd') : '-'}</td>
                        <td className="num">{d.lastIcv}</td>
                        <td className="num">
                          {d.status !== 'Revoked' && (
                            <UiButton label="Onboarding" severity="secondary" outlined onClick={() => open(d)} />
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </div>
        </>
      )}

      <UiDialog
        header="New device"
        visible={newOpen}
        onVisibleChange={setNewOpen}
        width="min(34rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setNewOpen(false)} />
            <UiButton
              label="Create"
              loading={busy}
              disabled={!nd.name || !nd.organizationUnit}
              onClick={create}
            />
          </>
        }
      >
        <div className="form-grid">
          <div className="field">
            <label htmlFor="nd-n">
              Name<span className="req">*</span>
            </label>
            <input
              id="nd-n"
              className="ui-input"
              value={nd.name}
              onChange={e => setNd(prev => ({ ...prev, name: e.target.value }))}
              maxLength={100}
            />
          </div>
          <div className="field">
            <label htmlFor="nd-ou">
              Branch name (CSR OU)<span className="req">*</span>
            </label>
            <input
              id="nd-ou"
              className="ui-input"
              value={nd.organizationUnit}
              onChange={e => setNd(prev => ({ ...prev, organizationUnit: e.target.value }))}
              maxLength={200}
            />
          </div>
          <div className="field">
            <label htmlFor="nd-t">Invoice types</label>
            <input
              id="nd-t"
              className="ui-input"
              value={nd.invoiceTypes}
              onChange={e => setNd(prev => ({ ...prev, invoiceTypes: e.target.value }))}
              maxLength={4}
            />
            <small className="hint">1100 = standard and simplified.</small>
          </div>
          <div className="field">
            <label htmlFor="nd-cn">Common name</label>
            <input
              id="nd-cn"
              className="ui-input"
              value={nd.commonName}
              onChange={e => setNd(prev => ({ ...prev, commonName: e.target.value }))}
              maxLength={200}
            />
          </div>
        </div>
      </UiDialog>

      <UiDialog
        header={`Onboarding: ${dev?.name ?? ''}`}
        visible={dlgOpen}
        onVisibleChange={setDlgOpen}
        width="min(46rem, 95vw)"
      >
        {dev && (
          <>
            <ol className="list-none p-0 m-0" aria-label="Onboarding steps">
              {STEPS.map((st, i) => (
                <li
                  key={st.status}
                  className="flex items-center gap-2 py-1"
                  aria-current={idx(dev) === i ? 'step' : undefined}
                >
                  <UiTag
                    value={i < idx(dev) || dev.status === 'Active' ? 'Done' : idx(dev) === i ? 'Current' : 'Pending'}
                    severity={
                      i < idx(dev) || dev.status === 'Active' ? 'success' : idx(dev) === i ? 'info' : 'secondary'
                    }
                  />
                  <span>
                    {i + 1}. {st.label}
                  </span>
                </li>
              ))}
            </ol>
            {error && <UiMessage severity="error">{error}</UiMessage>}
            <div className="mt-3">
              {dev.status === 'New' && (
                <UiButton label="Generate CSR" loading={busy} onClick={() => run(dev, 'csr')} />
              )}
              {dev.status === 'CsrGenerated' && (
                <>
                  <div className="form-grid">
                    <div className="field">
                      <label htmlFor="ob-otp">
                        OTP from the FATOORA portal<span className="req">*</span>
                      </label>
                      <input
                        id="ob-otp"
                        className="ui-input"
                        value={otp}
                        onChange={e => setOtp(e.target.value)}
                        maxLength={20}
                        autoComplete="off"
                      />
                    </div>
                  </div>
                  <div className="form-actions">
                    <UiButton
                      label="Request compliance CSID"
                      loading={busy}
                      disabled={!otp.trim()}
                      onClick={() => run(dev, 'compliance', { otp })}
                    />
                  </div>
                </>
              )}
              {dev.status === 'ComplianceIssued' && (
                <UiButton label="Run compliance checks" loading={busy} onClick={() => check(dev)} />
              )}
              {dev.status === 'ComplianceChecked' && (
                <UiButton label="Request production CSID" loading={busy} onClick={() => run(dev, 'production')} />
              )}
              {dev.status === 'Active' && (
                <UiMessage severity="success">
                  Active. Certificate expires{' '}
                  {dev.certificateExpiresAt ? fmtDate(dev.certificateExpiresAt, 'yyyy-MM-dd') : '-'}.
                </UiMessage>
              )}
            </div>
            {checks.length > 0 && (
              <UiTableWrap>
                <table className="ui-table">
                  <thead>
                    <tr>
                      <th>Sample document</th>
                      <th>Kind</th>
                      <th>HTTP</th>
                      <th>Result</th>
                      <th>Messages</th>
                    </tr>
                  </thead>
                  <tbody>
                    {checks.map((c, i) => (
                      <tr key={`${c.document}-${i}`}>
                        <td>{c.document}</td>
                        <td>{humanize(c.kind)}</td>
                        <td>{humanize(c.httpStatus)}</td>
                        <td>
                          <UiTag value={c.passed ? 'Passed' : 'Failed'} severity={c.passed ? 'success' : 'danger'} />
                        </td>
                        <td className="text-xs">{c.errors || c.warnings || ''}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </UiTableWrap>
            )}
          </>
        )}
      </UiDialog>
    </>
  );
}
