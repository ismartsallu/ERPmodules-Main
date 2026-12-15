import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiPaginator, UiSelect, UiTableWrap, UiTag, paginate, useToast } from '@/components/ui';

const STATUSES = ['Active', 'Suspended', 'Terminated'];

export const employeeSeverity = s => (s === 'Active' ? 'success' : s === 'Suspended' ? 'warn' : 'secondary');

/** Employee directory with search, department and status filters. */
export function EmployeeList() {
  const navigate = useNavigate();
  const toast = useToast();
  const auth = useAuth();

  const [q, setQ] = useState('');
  const [departmentId, setDepartmentId] = useState(null);
  const [status, setStatus] = useState(null);
  const [departments, setDepartments] = useState([]);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);

  const pageRows = paginate(rows, page, pageSize);

  const load = useCallback(
    async (query = q, dept = departmentId, st = status) => {
      const params = {};
      if (query.trim()) params.q = query.trim();
      if (dept) params.departmentId = String(dept);
      if (st) params.status = st;
      setLoading(true);
      try {
        setRows(await http.get('/api/hr/employees', { params }));
        setPage(0);
      } catch (e) {
        setRows([]);
        toast.add({ severity: 'error', summary: 'Could not load employees', detail: errorText(e) });
      } finally {
        setLoading(false);
      }
    },
    [q, departmentId, status, toast],
  );

  useEffect(() => {
    load('', null, null);
    http.get('/api/hr/departments').then(setDepartments).catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <>
      <style>{'tr.clickable { cursor: pointer }'}</style>
      <PageHeader title="Employees" subtitle={`${rows.length} employees`}>
        {auth.can('HR.MANAGE') && <UiButton icon="plus" label="New employee" onClick={() => navigate('/hr/employees/new')} />}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="emp-q">Search</label>
          <input
            id="emp-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={e => setQ(e.target.value)}
            onKeyDown={e => e.key === 'Enter' && load()}
            placeholder="Number, name, job, ID"
            aria-label="Search employees"
          />
        </div>
        <div className="field">
          <label htmlFor="emp-dept">Department</label>
          <UiSelect
            inputId="emp-dept"
            options={departments}
            optionLabel="name"
            optionValue="id"
            value={departmentId}
            onChange={setDepartmentId}
            showClear
            placeholder="All departments"
            ariaLabel="Department"
          />
        </div>
        <div className="field">
          <label htmlFor="emp-st">Status</label>
          <UiSelect inputId="emp-st" options={STATUSES} value={status} onChange={setStatus} showClear placeholder="All statuses" ariaLabel="Status" />
        </div>
        <UiButton label="Search" icon="search" severity="secondary" outlined onClick={() => load()} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Name</th>
              <th>Job title</th>
              <th>Department</th>
              <th>Nationality</th>
              <th>Hired</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {pageRows.map(r => (
              <tr
                key={r.id}
                className="clickable"
                tabIndex={0}
                onClick={() => navigate('/hr/employees/' + r.id)}
                onKeyDown={e => e.key === 'Enter' && navigate('/hr/employees/' + r.id)}
              >
                <td><b>{r.employeeNumber}</b></td>
                <td>{r.fullName}</td>
                <td>{r.jobTitle}</td>
                <td>{r.departmentName}</td>
                <td>{r.nationality}</td>
                <td>{r.hireDate}</td>
                <td><UiTag value={r.status} severity={employeeSeverity(r.status)} /></td>
              </tr>
            ))}
            {!pageRows.length && !loading && (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No employees" message="No employees match the filters." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={rows.length} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />
    </>
  );
}
