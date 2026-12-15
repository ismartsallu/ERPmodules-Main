import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { PageHeader, UiTableWrap, UiTag, label as fmtLabel, useToast } from '@/components/ui';
import { selfServiceApi } from './self-service.api';

function expiry(date) {
  const days = Math.ceil((new Date(date).getTime() - Date.now()) / 86_400_000);
  return days < 0 ? { text: 'Expired', sev: 'danger' } : days <= 60 ? { text: `Expires in ${days} days`, sev: 'warn' } : { text: 'Valid', sev: 'success' };
}

/** My profile: read only, with documents and their expiry. */
export function SsProfile() {
  const toast = useToast();
  const [p, setP] = useState(null);

  useEffect(() => {
    selfServiceApi
      .profile()
      .then(setP)
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load your profile', detail: errorText(e) }));
  }, [toast]);

  return (
    <>
      <PageHeader title="My Profile" subtitle="Contact HR to change any of these details" />
      {p && (
        <>
          <div className="surface-card">
            <div className="form-grid cols-3">
              <div className="field"><label>Employee number</label><div>{p.employee.employeeNumber}</div></div>
              <div className="field"><label>Name</label><div>{p.employee.fullName}</div></div>
              <div className="field"><label>Name (Arabic)</label><div dir="rtl">{p.employee.fullNameAr}</div></div>
              <div className="field"><label>Job title</label><div>{p.employee.jobTitle}</div></div>
              <div className="field"><label>Department</label><div>{p.employee.departmentName}</div></div>
              <div className="field"><label>Supervisor</label><div>{p.employee.supervisorName}</div></div>
              <div className="field"><label>Email</label><div>{p.employee.email}</div></div>
              <div className="field"><label>Mobile</label><div>{p.employee.mobile}</div></div>
              <div className="field"><label>Hire date</label><div>{p.employee.hireDate}</div></div>
            </div>
          </div>
          <div className="surface-card">
            <h3 className="card-title">My documents</h3>
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>Type</th>
                    <th>Number</th>
                    <th>Issued</th>
                    <th>Expires</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {p.documents.map(d => {
                    const ex = d.expiryDate ? expiry(d.expiryDate) : null;
                    return (
                      <tr key={d.id}>
                        <td>{fmtLabel(d.docType)}</td>
                        <td>{d.number}</td>
                        <td>{d.issueDate}</td>
                        <td>{d.expiryDate}</td>
                        <td>{ex && <UiTag value={ex.text} severity={ex.sev} />}</td>
                      </tr>
                    );
                  })}
                  {!p.documents.length && (
                    <tr>
                      <td colSpan={5} className="text-muted">
                        No documents on file.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </UiTableWrap>
          </div>
          {p.assets?.length > 0 && (
            <div className="surface-card">
              <h3 className="card-title">Assets assigned to me</h3>
              <UiTableWrap>
                <table className="ui-table">
                  <thead>
                    <tr>
                      <th>Asset</th>
                      <th>Serial</th>
                      <th>Assigned</th>
                      <th>Returned</th>
                    </tr>
                  </thead>
                  <tbody>
                    {p.assets.map(a => (
                      <tr key={a.id}>
                        <td>{a.description}</td>
                        <td>{a.serialNumber}</td>
                        <td>{a.assignedOn}</td>
                        <td>{a.returnedOn}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </UiTableWrap>
            </div>
          )}
        </>
      )}
    </>
  );
}
