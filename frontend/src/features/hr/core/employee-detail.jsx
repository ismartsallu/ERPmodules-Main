import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { Attachments } from '@/features/admin/files/attachments';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiButton, UiCheckbox, UiDialog, UiMessage, UiSelect, UiTab, UiTableWrap, UiTabs, UiTag, humanize, label as fmtLabel, useToast } from '@/components/ui';
import { employeeSeverity } from './employee-list';

const DOC_TYPES = ['NationalId', 'Iqama', 'Passport', 'Visa', 'WorkPermit', 'Contract', 'Other'];
const REASONS = ['Resignation', 'EmployerTermination', 'ContractEnd', 'Article80', 'Retirement', 'Death', 'Other'];

/** Employee record: profile, documents, bank accounts, assets and checklists, with the hire/terminate actions. */
export function EmployeeDetail() {
  const { id: routeId } = useParams();
  const id = Number(routeId);
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();

  const [tab, setTab] = useState('profile');
  const [emp, setEmp] = useState(null);
  const [docs, setDocs] = useState([]);
  const [banks, setBanks] = useState([]);
  const [assets, setAssets] = useState([]);
  const [checklists, setChecklists] = useState([]);
  const [revealed, setRevealed] = useState({});
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const [termDialog, setTermDialog] = useState(false);
  const [docDialog, setDocDialog] = useState(false);
  const [bankDialog, setBankDialog] = useState(false);
  const [assetDialog, setAssetDialog] = useState(false);
  const [scans, setScans] = useState(null);

  const [term, setTerm] = useState({ date: null, reason: null });
  const [doc, setDoc] = useState({});
  const [bank, setBank] = useState({});
  const [asset, setAsset] = useState({});

  const today = new Date().toISOString().slice(0, 10);
  const canSalary = auth.can('HR.SALARY_VIEW');

  const facts = !emp
    ? []
    : [
        ['Arabic name', emp.fullNameAr],
        ['Status', emp.status],
        ['Nationality', emp.nationality],
        ['National ID / Iqama', emp.nationalId],
        ['Gender', emp.gender],
        ['Date of birth', emp.dateOfBirth],
        ['Email', emp.email],
        ['Mobile', emp.mobile],
        ['Hire date', emp.hireDate],
        ['Probation end', emp.probationEndDate],
        ['Contract', emp.contractType + (emp.contractEndDate ? ' until ' + emp.contractEndDate : '')],
        ['GOSI type', emp.gosiType],
        ['GOSI number', emp.gosiNumber],
        ['Pay method', emp.payMethod],
        ['Cost centre', emp.costCentre],
        ['Termination date', emp.terminationDate],
        ['Termination reason', humanize(emp.terminationReason)],
      ];

  const expired = d => !!d.expiryDate && d.expiryDate < today;
  const fail = useCallback((summary, e) => toast.add({ severity: 'error', summary, detail: errorText(e) }), [toast]);

  const loadDocs = useCallback(async () => setDocs(await http.get(`/api/hr/employees/${id}/documents`).catch(() => [])), [id]);
  const loadBanks = useCallback(async () => setBanks(await http.get(`/api/hr/employees/${id}/bank-accounts`).catch(() => [])), [id]);
  const loadAssets = useCallback(async () => setAssets(await http.get(`/api/hr/employees/${id}/assets`).catch(() => [])), [id]);
  const loadChecklists = useCallback(async () => setChecklists(await http.get(`/api/hr/employees/${id}/checklists`).catch(() => [])), [id]);

  const reload = useCallback(async () => {
    try {
      const e = await http.get(`/api/hr/employees/${id}`);
      setEmp(e);
      breadcrumbService.setDetail(e.employeeNumber);
    } catch (e) {
      setError(errorText(e));
      return;
    }
    await Promise.all([loadDocs(), loadAssets(), loadChecklists(), canSalary ? loadBanks() : Promise.resolve()]);
  }, [id, canSalary, loadDocs, loadAssets, loadChecklists, loadBanks]);

  useEffect(() => {
    reload();
  }, [reload]);

  const runAction = async (summary, call, after, closeDlg) => {
    setBusy(true);
    try {
      await call();
      closeDlg?.(false);
      toast.add({ severity: 'success', summary });
      await after();
    } catch (e) {
      fail('Action failed', e);
    } finally {
      setBusy(false);
    }
  };

  const terminate = () => {
    if (!term.date || !term.reason) {
      fail('Missing data', 'Last working day and reason are required.');
      return;
    }
    runAction(
      'Employee terminated',
      () => http.post(`/api/hr/employees/${id}/terminate`, { terminationDate: term.date, reason: term.reason }),
      reload,
      setTermDialog,
    );
  };

  const openDoc = d => {
    setDoc(d ? { ...d } : { docType: 'Iqama', alertDaysBefore: 60 });
    setDocDialog(true);
  };
  const saveDoc = () => {
    const body = { ...doc, issueDate: doc.issueDate || null, expiryDate: doc.expiryDate || null };
    const docId = doc.id;
    runAction('Document saved', () => (docId ? http.put(`/api/hr/documents/${docId}`, body) : http.post(`/api/hr/employees/${id}/documents`, body)), loadDocs, setDocDialog);
  };
  const deleteDoc = d => {
    if (window.confirm(`Delete document ${d.number}?`)) runAction('Document deleted', () => http.delete(`/api/hr/documents/${d.id}`), loadDocs);
  };

  const openBank = () => {
    setBank({ isPrimary: true });
    setBankDialog(true);
  };
  const saveBank = () =>
    runAction('Bank account added', () => http.post(`/api/hr/employees/${id}/bank-accounts`, bank), loadBanks, setBankDialog);
  const deactivateBank = b =>
    runAction('Bank account deactivated', () => http.post(`/api/hr/employees/${id}/bank-accounts/${b.id}/deactivate`, {}), loadBanks);
  const reveal = async b => {
    try {
      const r = await http.get(`/api/hr/employees/${id}/bank-accounts/${b.id}/reveal`);
      setRevealed(m => ({ ...m, [b.id]: r.iban }));
    } catch (e) {
      fail('Could not reveal IBAN', e);
    }
  };

  const openAsset = () => {
    setAsset({ assignedOn: today });
    setAssetDialog(true);
  };
  const saveAsset = () => runAction('Asset assigned', () => http.post(`/api/hr/employees/${id}/assets`, asset), loadAssets, setAssetDialog);
  const returnAsset = a => runAction('Asset returned', () => http.post(`/api/hr/assets/${a.id}/return`, {}), loadAssets);

  const openChecklist = () => runAction('Onboarding opened', () => http.post(`/api/hr/employees/${id}/checklists`, {}), loadChecklists);
  const resolve = (t, action) => runAction('Task updated', () => http.post(`/api/hr/checklist-tasks/${t.id}/${action}`, {}), loadChecklists);
  const completeChecklist = c => runAction('Checklist completed', () => http.post(`/api/hr/checklists/${c.id}/complete`, {}), loadChecklists);

  return (
    <>
      <style>{`
        dl.ed-facts { display: grid; grid-template-columns: repeat(auto-fill, minmax(15rem, 1fr)); gap: .75rem 1.5rem; margin: 0; }
        dl.ed-facts dt { color: var(--ui-text-muted); font-size: .8rem; }
        dl.ed-facts dd { margin: 0; }
      `}</style>
      <PageHeader title={emp?.fullName ?? 'Employee'} subtitle={emp ? `${emp.employeeNumber} · ${emp.jobTitle}` : ''}>
        {emp && (
          <>
            <UiTag value={emp.status} severity={employeeSeverity(emp.status)} />
            {auth.can('HR.MANAGE') && (
              <UiButton icon="pencil" label="Edit" severity="secondary" outlined onClick={() => navigate(`/hr/employees/${id}/edit`)} />
            )}
            {auth.can('HR.TERMINATE') && emp.status !== 'Terminated' && (
              <UiButton icon="ban" label="Terminate" severity="danger" outlined onClick={() => setTermDialog(true)} />
            )}
          </>
        )}
      </PageHeader>
      {error && <UiMessage severity="error">{error}</UiMessage>}
      {emp?.terminationDate && emp.status !== 'Terminated' && (
        <UiMessage severity="warn">Termination is scheduled for {emp.terminationDate}.</UiMessage>
      )}

      <UiTabs value={tab} onValueChange={setTab}>
        <UiTab value="profile" label="Profile">
          {emp && (
            <div className="surface-card">
              <dl className="ed-facts">
                {facts.map(([k, v]) => (
                  <div key={k}>
                    <dt>{k}</dt>
                    <dd>{v ?? '–'}</dd>
                  </div>
                ))}
              </dl>
            </div>
          )}
        </UiTab>

        <UiTab value="docs" label="Documents">
          {auth.can('HR.MANAGE') && (
            <div className="section-head">
              <span></span>
              <UiButton icon="plus" label="Add document" size="small" onClick={() => openDoc()} />
            </div>
          )}
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Type</th>
                  <th>Number</th>
                  <th>Issued</th>
                  <th>Expires</th>
                  <th>Alert (days)</th>
                  <th className="actions"></th>
                </tr>
              </thead>
              <tbody>
                {docs.map(d => (
                  <tr key={d.id}>
                    <td>{fmtLabel(d.docType)}</td>
                    <td>{d.number}</td>
                    <td>{d.issueDate}</td>
                    <td>
                      {d.expiryDate} {expired(d) && <UiTag value="Expired" severity="danger" />}
                    </td>
                    <td>{d.alertDaysBefore}</td>
                    <td className="actions">
                      <UiButton icon="file" text severity="secondary" ariaLabel="Scans" onClick={() => setScans(d)} />
                      {auth.can('HR.MANAGE') && (
                        <>
                          <UiButton icon="pencil" text severity="secondary" ariaLabel="Edit document" onClick={() => openDoc(d)} />
                          <UiButton icon="trash" text severity="danger" ariaLabel="Delete document" onClick={() => deleteDoc(d)} />
                        </>
                      )}
                    </td>
                  </tr>
                ))}
                {!docs.length && (
                  <tr>
                    <td colSpan={6}>No documents.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </UiTab>

        {canSalary && (
          <UiTab value="bank" label="Bank">
            {auth.can('HR.MANAGE') && (
              <div className="section-head">
                <span></span>
                <UiButton icon="plus" label="Add bank account" size="small" onClick={openBank} />
              </div>
            )}
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Bank</th>
                    <th>IBAN</th>
                    <th>Primary</th>
                    <th>Status</th>
                    <th className="actions"></th>
                  </tr>
                </thead>
                <tbody>
                  {banks.map(b => (
                    <tr key={b.id}>
                      <td>
                        {b.bankName} ({b.bankCode})
                      </td>
                      <td>{revealed[b.id] ?? b.ibanMasked}</td>
                      <td>{b.isPrimary ? 'Yes' : ''}</td>
                      <td><UiTag value={b.isActive ? 'Active' : 'Inactive'} severity={b.isActive ? 'success' : 'secondary'} /></td>
                      <td className="actions">
                        <UiButton icon="eye" text severity="secondary" ariaLabel="Reveal IBAN" onClick={() => reveal(b)} />
                        {b.isActive && auth.can('HR.MANAGE') && (
                          <UiButton icon="ban" text severity="danger" ariaLabel="Deactivate account" onClick={() => deactivateBank(b)} />
                        )}
                      </td>
                    </tr>
                  ))}
                  {!banks.length && (
                    <tr>
                      <td colSpan={5}>No bank accounts.</td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </UiTab>
        )}

        <UiTab value="assets" label="Assets">
          {auth.can('HR.MANAGE') && (
            <div className="section-head">
              <span></span>
              <UiButton icon="plus" label="Assign asset" size="small" onClick={openAsset} />
            </div>
          )}
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Asset</th>
                  <th>Serial</th>
                  <th>Assigned</th>
                  <th>Returned</th>
                  <th className="actions"></th>
                </tr>
              </thead>
              <tbody>
                {assets.map(a => (
                  <tr key={a.id}>
                    <td>{a.description}</td>
                    <td>{a.serialNumber}</td>
                    <td>{a.assignedOn}</td>
                    <td>{a.returnedOn ?? <UiTag value="With employee" severity="warn" />}</td>
                    <td className="actions">
                      {!a.returnedOn && auth.can('HR.MANAGE') && <UiButton label="Return" size="small" outlined onClick={() => returnAsset(a)} />}
                    </td>
                  </tr>
                ))}
                {!assets.length && (
                  <tr>
                    <td colSpan={5}>No assets assigned.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </UiTab>

        <UiTab value="checklists" label="Checklists">
          {auth.can('HR.MANAGE') && (
            <div className="section-head">
              <span></span>
              <UiButton icon="plus" label="Open onboarding" size="small" outlined onClick={openChecklist} />
            </div>
          )}
          {checklists.map(c => (
            <div key={c.id} className="surface-card">
              <div className="section-head">
                <h3 className="card-title">{fmtLabel(c.kind)}</h3>
                <UiTag value={c.status} severity={c.status === 'Open' ? 'info' : c.status === 'Completed' ? 'success' : 'secondary'} />
              </div>
              <UiTableWrap>
                <table className="ui-table">
                  <thead>
                    <tr>
                      <th>#</th>
                      <th>Task</th>
                      <th>Due</th>
                      <th>Status</th>
                      <th className="actions"></th>
                    </tr>
                  </thead>
                  <tbody>
                    {c.tasks.map(t => (
                      <tr key={t.id}>
                        <td>{t.seq}</td>
                        <td>
                          {t.title} {t.requiresAcknowledgement && <UiTag value="Employee acknowledges" severity="secondary" />}
                        </td>
                        <td>{t.dueDate}</td>
                        <td>{fmtLabel(t.status)}</td>
                        <td className="actions">
                          {t.status === 'Pending' && c.status === 'Open' && auth.can('HR.MANAGE') && (
                            <>
                              {!t.requiresAcknowledgement && <UiButton label="Done" size="small" onClick={() => resolve(t, 'complete')} />}
                              <UiButton label="N/A" size="small" severity="secondary" outlined onClick={() => resolve(t, 'not-applicable')} />
                            </>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </UiTableWrap>
              {c.status === 'Open' && auth.can('HR.MANAGE') && (
                <div className="form-actions">
                  <UiButton label="Complete checklist" size="small" severity="secondary" outlined onClick={() => completeChecklist(c)} />
                </div>
              )}
            </div>
          ))}
          {!checklists.length && <p className="text-muted">No checklists.</p>}
        </UiTab>
      </UiTabs>

      <UiDialog
        header="Terminate employee"
        visible={termDialog}
        onVisibleChange={setTermDialog}
        width="min(460px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setTermDialog(false)} />
            <UiButton label="Terminate" severity="danger" loading={busy} onClick={terminate} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="t-date">Last working day<span className="req">*</span></label>
            <input id="t-date" className="ui-input" type="date" value={term.date ?? ''} onChange={e => setTerm(t => ({ ...t, date: e.target.value || null }))} />
          </div>
          <div className="field">
            <label htmlFor="t-reason">Reason<span className="req">*</span></label>
            <UiSelect inputId="t-reason" options={REASONS} value={term.reason} onChange={v => setTerm(t => ({ ...t, reason: v }))} ariaLabel="Termination reason" />
          </div>
          <small className="hint">Opens the offboarding checklist. The employee becomes inactive after the last working day.</small>
        </div>
      </UiDialog>

      <UiDialog
        header={`${doc.id ? 'Edit' : 'Add'} document`}
        visible={docDialog}
        onVisibleChange={setDocDialog}
        width="min(520px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDocDialog(false)} />
            <UiButton label="Save" loading={busy} onClick={saveDoc} />
          </>
        }
      >
        <div className="form-grid cols-2">
          <div className="field">
            <label htmlFor="d-type">Type<span className="req">*</span></label>
            <UiSelect inputId="d-type" options={DOC_TYPES} value={doc.docType ?? 'Iqama'} onChange={v => setDoc(d => ({ ...d, docType: v }))} ariaLabel="Document type" />
          </div>
          <div className="field">
            <label htmlFor="d-no">Number<span className="req">*</span></label>
            <input id="d-no" className="ui-input" value={doc.number ?? ''} onChange={e => setDoc(d => ({ ...d, number: e.target.value }))} maxLength={50} />
          </div>
          <div className="field">
            <label htmlFor="d-iss">Issue date</label>
            <input id="d-iss" className="ui-input" type="date" value={doc.issueDate ?? ''} onChange={e => setDoc(d => ({ ...d, issueDate: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="d-exp">Expiry date</label>
            <input id="d-exp" className="ui-input" type="date" value={doc.expiryDate ?? ''} onChange={e => setDoc(d => ({ ...d, expiryDate: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="d-place">Issue place</label>
            <input id="d-place" className="ui-input" value={doc.issuePlace ?? ''} onChange={e => setDoc(d => ({ ...d, issuePlace: e.target.value }))} maxLength={100} />
          </div>
          <div className="field">
            <label htmlFor="d-alert">Alert days before expiry</label>
            <input
              id="d-alert"
              className="ui-input"
              type="number"
              min={0}
              max={365}
              value={doc.alertDaysBefore ?? 60}
              onChange={e => setDoc(d => ({ ...d, alertDaysBefore: Number(e.target.value) }))}
            />
          </div>
          <div className="field span-all">
            <label htmlFor="d-notes">Notes</label>
            <input id="d-notes" className="ui-input" value={doc.notes ?? ''} onChange={e => setDoc(d => ({ ...d, notes: e.target.value }))} maxLength={500} />
          </div>
        </div>
      </UiDialog>

      <UiDialog
        header="Add bank account"
        visible={bankDialog}
        onVisibleChange={setBankDialog}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setBankDialog(false)} />
            <UiButton label="Save" loading={busy} onClick={saveBank} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="b-code">Bank code<span className="req">*</span></label>
            <input id="b-code" className="ui-input" value={bank.bankCode ?? ''} onChange={e => setBank(b => ({ ...b, bankCode: e.target.value }))} maxLength={20} placeholder="RJHI" />
          </div>
          <div className="field">
            <label htmlFor="b-name">Bank name<span className="req">*</span></label>
            <input id="b-name" className="ui-input" value={bank.bankName ?? ''} onChange={e => setBank(b => ({ ...b, bankName: e.target.value }))} maxLength={100} />
          </div>
          <div className="field">
            <label htmlFor="b-iban">IBAN<span className="req">*</span></label>
            <input id="b-iban" className="ui-input" value={bank.iban ?? ''} onChange={e => setBank(b => ({ ...b, iban: e.target.value }))} maxLength={40} placeholder="SA…" autoComplete="off" />
            <small className="hint">Saudi IBAN: SA and 22 digits.</small>
          </div>
          <div className="field check">
            <UiCheckbox inputId="b-primary" binary checked={!!bank.isPrimary} onChange={v => setBank(b => ({ ...b, isPrimary: v }))} />
            <label htmlFor="b-primary">Primary salary account</label>
          </div>
        </div>
      </UiDialog>

      <UiDialog
        header="Assign asset"
        visible={assetDialog}
        onVisibleChange={setAssetDialog}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setAssetDialog(false)} />
            <UiButton label="Assign" loading={busy} onClick={saveAsset} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="a-desc">Description<span className="req">*</span></label>
            <input id="a-desc" className="ui-input" value={asset.description ?? ''} onChange={e => setAsset(a => ({ ...a, description: e.target.value }))} maxLength={200} />
          </div>
          <div className="field">
            <label htmlFor="a-sn">Serial number</label>
            <input id="a-sn" className="ui-input" value={asset.serialNumber ?? ''} onChange={e => setAsset(a => ({ ...a, serialNumber: e.target.value }))} maxLength={100} />
          </div>
          <div className="field">
            <label htmlFor="a-date">Assigned on</label>
            <input id="a-date" className="ui-input" type="date" value={asset.assignedOn ?? ''} onChange={e => setAsset(a => ({ ...a, assignedOn: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="a-cond">Condition</label>
            <input id="a-cond" className="ui-input" value={asset.condition ?? ''} onChange={e => setAsset(a => ({ ...a, condition: e.target.value }))} maxLength={200} />
          </div>
        </div>
      </UiDialog>

      <UiDialog
        header={`Scans: ${scans?.number ?? ''}`}
        visible={!!scans}
        onVisibleChange={v => !v && setScans(null)}
        width="min(720px, 95vw)"
      >
        {scans && <Attachments entityType="EmployeeDocument" entityId={scans.id} />}
      </UiDialog>
    </>
  );
}
