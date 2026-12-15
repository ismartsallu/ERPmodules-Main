import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiButton, UiMessage, UiSelect, useToast } from '@/components/ui';

const GENDERS = ['Male', 'Female'];
const STATUSES = ['Active', 'Suspended'];
const CONTRACT_TYPES = ['Unlimited', 'Limited'];
const PAY_METHODS = ['Bank', 'Cash'];

/** Create / edit an employee (master data, employment, organisation). */
export function EmployeeForm() {
  const { id: routeId } = useParams();
  const id = Number(routeId) || 0;
  const navigate = useNavigate();
  const toast = useToast();

  const [m, setM] = useState({ nationality: 'SA', status: 'Active', contractType: 'Unlimited', payMethod: 'Bank' });
  const [departments, setDepartments] = useState([]);
  const [jobs, setJobs] = useState([]);
  const [grades, setGrades] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [users, setUsers] = useState([]);
  const [ous, setOus] = useState([]);
  const [locations, setLocations] = useState([]);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    http.get('/api/hr/departments').then(setDepartments).catch(() => {});
    http.get('/api/hr/jobs').then(setJobs).catch(() => {});
    http.get('/api/hr/grades').then(setGrades).catch(() => {});
    http.get('/api/hr/employees').then(setEmployees).catch(() => {});
    http.get('/api/platform/users/lookup').then(setUsers).catch(() => {});
    http.get('/api/org/operating-units').then(setOus).catch(() => {});
    http.get('/api/org/locations').then(setLocations).catch(() => {});
  }, []);

  useEffect(() => {
    if (!id) {
      setM({ nationality: 'SA', status: 'Active', contractType: 'Unlimited', payMethod: 'Bank' });
      return;
    }
    http
      .get('/api/hr/employees/' + id)
      .then(e => {
        setM(e);
        breadcrumbService.setDetail(e.employeeNumber);
      })
      .catch(e => setError(errorText(e)));
  }, [id]);

  const patch = (key, val) => setM(prev => ({ ...prev, [key]: val }));
  const cancel = () => navigate(id ? '/hr/employees/' + id : '/hr/employees');

  const save = async () => {
    const body = Object.fromEntries(Object.entries(m).map(([k, v]) => [k, v === '' ? null : v]));
    body.isActive = body.status === 'Active';
    if (body.status === 'Terminated') delete body.status;
    setSaving(true);
    setError('');
    try {
      const e = await (id ? http.put('/api/hr/employees/' + id, body) : http.post('/api/hr/employees', body));
      toast.add({ severity: 'success', summary: 'Saved' });
      navigate('/hr/employees/' + e.id);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <PageHeader title={id ? 'Edit employee' : 'New employee'} subtitle="Personal, employment and organisation details" />
      {error && <UiMessage severity="error">{error}</UiMessage>}
      <div className="surface-card">
        <div className="form-grid cols-3">
          <div className="form-section">Identity</div>
          <div className="field">
            <label htmlFor="e-no">Employee number<span className="req">*</span></label>
            <input id="e-no" className="ui-input" value={m.employeeNumber ?? ''} onChange={e => patch('employeeNumber', e.target.value)} maxLength={30} />
          </div>
          <div className="field">
            <label htmlFor="e-name">Full name<span className="req">*</span></label>
            <input id="e-name" className="ui-input" value={m.fullName ?? ''} onChange={e => patch('fullName', e.target.value)} maxLength={150} />
          </div>
          <div className="field">
            <label htmlFor="e-name-ar">Arabic name</label>
            <input id="e-name-ar" className="ui-input" dir="rtl" value={m.fullNameAr ?? ''} onChange={e => patch('fullNameAr', e.target.value)} maxLength={150} />
          </div>
          <div className="field">
            <label htmlFor="e-gender">Gender</label>
            <UiSelect inputId="e-gender" options={GENDERS} value={m.gender ?? null} onChange={v => patch('gender', v)} showClear placeholder="Select" ariaLabel="Gender" />
          </div>
          <div className="field">
            <label htmlFor="e-dob">Date of birth</label>
            <input id="e-dob" className="ui-input" type="date" value={m.dateOfBirth ?? ''} onChange={e => patch('dateOfBirth', e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="e-nat">Nationality (ISO 2)<span className="req">*</span></label>
            <input id="e-nat" className="ui-input" value={m.nationality ?? ''} onChange={e => patch('nationality', e.target.value)} maxLength={2} />
            <small className="hint">SA = Saudi. GOSI type follows the nationality.</small>
          </div>
          <div className="field">
            <label htmlFor="e-nid">National ID / Iqama</label>
            <input id="e-nid" className="ui-input" value={m.nationalId ?? ''} onChange={e => patch('nationalId', e.target.value)} maxLength={10} inputMode="numeric" />
            <small className="hint">10 digits: Saudi IDs start with 1, Iqama numbers with 2.</small>
          </div>
          <div className="field">
            <label htmlFor="e-email">Email</label>
            <input id="e-email" className="ui-input" type="email" value={m.email ?? ''} onChange={e => patch('email', e.target.value)} maxLength={200} />
          </div>
          <div className="field">
            <label htmlFor="e-mobile">Mobile</label>
            <input id="e-mobile" className="ui-input" value={m.mobile ?? ''} onChange={e => patch('mobile', e.target.value)} maxLength={30} />
          </div>

          <div className="form-section">Employment</div>
          <div className="field">
            <label htmlFor="e-title">Job title</label>
            <input id="e-title" className="ui-input" value={m.jobTitle ?? ''} onChange={e => patch('jobTitle', e.target.value)} maxLength={100} />
            <small className="hint">Defaults to the job name.</small>
          </div>
          <div className="field">
            <label htmlFor="e-job">Job</label>
            <UiSelect inputId="e-job" options={jobs} optionLabel="name" optionValue="id" value={m.jobId ?? null} onChange={v => patch('jobId', v)} showClear filter placeholder="Select" ariaLabel="Job" />
          </div>
          <div className="field">
            <label htmlFor="e-grade">Grade</label>
            <UiSelect inputId="e-grade" options={grades} optionLabel="name" optionValue="id" value={m.gradeId ?? null} onChange={v => patch('gradeId', v)} showClear placeholder="Select" ariaLabel="Grade" />
          </div>
          <div className="field">
            <label htmlFor="e-hire">Hire date</label>
            <input id="e-hire" className="ui-input" type="date" value={m.hireDate ?? ''} onChange={e => patch('hireDate', e.target.value)} />
            {!id && <small className="hint">A hire date opens the onboarding checklist.</small>}
          </div>
          <div className="field">
            <label htmlFor="e-prob">Probation end</label>
            <input id="e-prob" className="ui-input" type="date" value={m.probationEndDate ?? ''} onChange={e => patch('probationEndDate', e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="e-status">Status</label>
            <UiSelect inputId="e-status" options={STATUSES} value={m.status ?? 'Active'} onChange={v => patch('status', v)} ariaLabel="Status" />
          </div>
          <div className="field">
            <label htmlFor="e-ctype">Contract type</label>
            <UiSelect inputId="e-ctype" options={CONTRACT_TYPES} value={m.contractType ?? 'Unlimited'} onChange={v => patch('contractType', v)} ariaLabel="Contract type" />
          </div>
          {m.contractType === 'Limited' && (
            <div className="field">
              <label htmlFor="e-cend">Contract end<span className="req">*</span></label>
              <input id="e-cend" className="ui-input" type="date" value={m.contractEndDate ?? ''} onChange={e => patch('contractEndDate', e.target.value)} />
            </div>
          )}
          <div className="field">
            <label htmlFor="e-pay">Pay method</label>
            <UiSelect inputId="e-pay" options={PAY_METHODS} value={m.payMethod ?? 'Bank'} onChange={v => patch('payMethod', v)} ariaLabel="Pay method" />
          </div>
          <div className="field">
            <label htmlFor="e-gosi">GOSI number</label>
            <input id="e-gosi" className="ui-input" value={m.gosiNumber ?? ''} onChange={e => patch('gosiNumber', e.target.value)} maxLength={20} />
          </div>

          <div className="form-section">Organisation</div>
          <div className="field">
            <label htmlFor="e-dept">Department</label>
            <UiSelect inputId="e-dept" options={departments} optionLabel="name" optionValue="id" value={m.departmentId ?? null} onChange={v => patch('departmentId', v)} showClear filter placeholder="Select" ariaLabel="Department" />
          </div>
          <div className="field">
            <label htmlFor="e-sup">Supervisor</label>
            <UiSelect inputId="e-sup" options={employees} optionLabel="fullName" optionValue="id" value={m.supervisorId ?? null} onChange={v => patch('supervisorId', v)} showClear filter placeholder="Select" ariaLabel="Supervisor" />
          </div>
          <div className="field">
            <label htmlFor="e-ou">Operating unit</label>
            <UiSelect inputId="e-ou" options={ous} optionLabel="name" optionValue="id" value={m.operatingUnitId ?? null} onChange={v => patch('operatingUnitId', v)} showClear placeholder="Select" ariaLabel="Operating unit" />
          </div>
          <div className="field">
            <label htmlFor="e-loc">Work location</label>
            <UiSelect inputId="e-loc" options={locations} optionLabel="name" optionValue="id" value={m.locationId ?? null} onChange={v => patch('locationId', v)} showClear placeholder="Select" ariaLabel="Work location" />
          </div>
          <div className="field">
            <label htmlFor="e-cc">Cost centre</label>
            <input id="e-cc" className="ui-input" value={m.costCentre ?? ''} onChange={e => patch('costCentre', e.target.value)} maxLength={30} />
            <small className="hint">Blank = the department&apos;s cost centre.</small>
          </div>
          <div className="field">
            <label htmlFor="e-user">User login</label>
            <UiSelect inputId="e-user" options={users} optionLabel="fullName" optionValue="id" value={m.userId ?? null} onChange={v => patch('userId', v)} showClear filter placeholder="Select" ariaLabel="User login" />
          </div>
        </div>
        <div className="form-actions">
          <UiButton label="Cancel" severity="secondary" text onClick={cancel} />
          <UiButton label="Save" icon="save" loading={saving} onClick={save} />
        </div>
      </div>
    </>
  );
}
