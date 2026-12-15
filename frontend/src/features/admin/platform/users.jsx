import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiSelect, UiTableWrap, formatDateTime, humanize, useToast } from '@/components/ui';

const SCOPE_TYPES = ['Global', 'LegalEntity', 'OperatingUnit', 'InventoryOrg'];

/** Users, the employee each login belongs to, and their role assignments; a role can be granted per Legal Entity / Operating Unit / Inventory org. */
export function Users() {
  const toast = useToast();

  const [users, setUsers] = useState([]);
  const [roles, setRoles] = useState([]);
  const [scopeOptions, setScopeOptions] = useState({});
  const [assignments, setAssignments] = useState([]);
  const [selected, setSelected] = useState(null);
  const [error, setError] = useState('');
  const [createOpen, setCreateOpen] = useState(false);
  const [rolesOpen, setRolesOpen] = useState(false);
  const [passwordOpen, setPasswordOpen] = useState(false);
  const [employeeOpen, setEmployeeOpen] = useState(false);
  const [employees, setEmployees] = useState([]);
  const [employeeId, setEmployeeId] = useState(null);
  const [newPassword, setNewPassword] = useState('');
  const [newUser, setNewUser] = useState({ email: '', fullName: '', password: '' });
  const [add, setAdd] = useState({ roleId: null, scopeType: 'Global', scopeId: null });

  const load = async () => {
    try {
      setUsers(await http.get('/api/platform/users'));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
    }
  };

  useEffect(() => {
    load();
    const opts = url => http.get(url).then(r => r.map(x => ({ label: x.name, value: x.id })));
    opts('/api/platform/roles').then(setRoles).catch(() => {});
    Promise.all([
      opts('/api/org/legal-entities').catch(() => []),
      opts('/api/org/operating-units').catch(() => []),
      opts('/api/inv/orgs').catch(() => []),
    ]).then(([le, ou, io]) => setScopeOptions({ LegalEntity: le, OperatingUnit: ou, InventoryOrg: io }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const scopeLabel = a =>
    a.scopeType === 'Global'
      ? 'Global'
      : `${humanize(a.scopeType)}: ${scopeOptions[a.scopeType]?.find(o => o.value === a.scopeId)?.label ?? a.scopeId}`;

  const create = async e => {
    e?.preventDefault();
    setError('');
    try {
      await http.post('/api/platform/users', newUser);
      setCreateOpen(false);
      toast.add({ severity: 'success', summary: 'User created' });
      await load();
    } catch (err) {
      setError(errorText(err));
    }
  };

  const openPassword = u => {
    setError('');
    setSelected(u);
    setNewPassword('');
    setPasswordOpen(true);
  };

  const setPassword = async e => {
    e?.preventDefault();
    setError('');
    try {
      await http.put(`/api/platform/users/${selected.id}/password`, { password: newPassword });
      setPasswordOpen(false);
      setNewPassword('');
      toast.add({ severity: 'success', summary: 'Password updated' });
    } catch (err) {
      setError(errorText(err));
    }
  };

  /** Identity keeps the last lockout end after it passes, so only a future date means locked. */
  const locked = u => !!u.lockoutEnd && new Date(u.lockoutEnd) > new Date();

  const unlock = async u => {
    try {
      await http.put(`/api/platform/users/${u.id}/unlock`, {});
      toast.add({ severity: 'success', summary: `${u.fullName} unlocked` });
      await load();
    } catch (err) {
      toast.add({ severity: 'error', summary: 'Unlock failed', detail: errorText(err) });
    }
  };

  const openEmployee = async u => {
    setError('');
    setSelected(u);
    setEmployeeId(u.employee?.id ?? null);
    try {
      const list = await http.get('/api/platform/employees');
      // employees already linked to someone else are left out
      setEmployees(
        list
          .filter(e => e.userId == null || e.userId === u.id)
          .map(e => ({ label: `${e.employeeNumber} · ${e.fullName}`, value: e.id })),
      );
      setEmployeeOpen(true);
    } catch (err) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(err) });
    }
  };

  const saveEmployee = async () => {
    setError('');
    try {
      await http.put(`/api/platform/users/${selected.id}/employee`, { employeeId });
      setEmployeeOpen(false);
      toast.add({ severity: 'success', summary: employeeId ? 'Employee linked' : 'Employee unlinked' });
      await load();
    } catch (err) {
      setError(errorText(err));
    }
  };

  const openRoles = async u => {
    setError('');
    setSelected(u);
    try {
      setAssignments(await http.get(`/api/platform/users/${u.id}/assignments`));
      setRolesOpen(true);
    } catch (err) {
      setError(errorText(err));
    }
  };

  const assign = async () => {
    setError('');
    const u = selected;
    try {
      await http.post(`/api/platform/users/${u.id}/assignments`, {
        ...add,
        scopeId: add.scopeType === 'Global' ? null : add.scopeId,
      });
      await openRoles(u);
    } catch (err) {
      setError(errorText(err));
    }
  };

  const remove = async a => {
    try {
      await http.delete(`/api/platform/assignments/${a.id}`);
      await openRoles(selected);
    } catch (err) {
      setError(errorText(err));
    }
  };

  return (
    <>
      <PageHeader title="Users">
        <UiButton
          icon="plus"
          label="New user"
          onClick={() => {
            setError('');
            setNewUser({ email: '', fullName: '', password: '' });
            setCreateOpen(true);
          }}
        />
      </PageHeader>

      <UiTableWrap>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Name</th>
              <th>Email</th>
              <th>Employee</th>
              <th>Status</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {users.length === 0 ? (
              <tr>
                <td colSpan={5}>
                  <EmptyState title="No users yet." />
                </td>
              </tr>
            ) : (
              users.map(u => (
                <tr key={u.id}>
                  <td>{u.fullName}</td>
                  <td>{u.email}</td>
                  <td>{u.employee ? `${u.employee.employeeNumber} · ${u.employee.fullName}` : '–'}</td>
                  <td>{locked(u) ? `Locked until ${formatDateTime(u.lockoutEnd)}` : 'Active'}</td>
                  <td className="actions">
                    {locked(u) && <UiButton label="Unlock" icon="lock" text onClick={() => unlock(u)} />}
                    <UiButton label="Employee" icon="user" text onClick={() => openEmployee(u)} />
                    <UiButton label="Roles" icon="key" text onClick={() => openRoles(u)} />
                    <UiButton label="Set password" icon="lock" text onClick={() => openPassword(u)} />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header="New user"
        visible={createOpen}
        onVisibleChange={setCreateOpen}
        width="min(480px, 95vw)"
        footer={<UiButton label="Create" onClick={create} />}
      >
        <form className="form-grid cols-1" id="userForm" onSubmit={create}>
          <div className="field">
            <label htmlFor="fn">Full name</label>
            <input
              className="ui-input"
              id="fn"
              name="fn"
              value={newUser.fullName}
              onChange={e => setNewUser(u => ({ ...u, fullName: e.target.value }))}
            />
          </div>
          <div className="field">
            <label htmlFor="em">Email</label>
            <input
              className="ui-input"
              id="em"
              name="em"
              type="email"
              value={newUser.email}
              onChange={e => setNewUser(u => ({ ...u, email: e.target.value }))}
            />
          </div>
          <div className="field">
            <label htmlFor="pw">Initial password</label>
            <input
              className="ui-input"
              id="pw"
              name="pw"
              type="password"
              autoComplete="new-password"
              value={newUser.password}
              onChange={e => setNewUser(u => ({ ...u, password: e.target.value }))}
            />
          </div>
        </form>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </UiDialog>

      <UiDialog
        header={`Set password — ${selected?.fullName ?? ''}`}
        visible={passwordOpen}
        onVisibleChange={setPasswordOpen}
        width="min(480px, 95vw)"
        footer={<UiButton label="Save password" onClick={setPassword} disabled={!newPassword} />}
      >
        <form className="form-grid cols-1" onSubmit={setPassword}>
          <div className="field">
            <label htmlFor="npw">New password</label>
            <input
              className="ui-input"
              id="npw"
              name="npw"
              type="password"
              autoComplete="new-password"
              value={newPassword}
              onChange={e => setNewPassword(e.target.value)}
            />
          </div>
        </form>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </UiDialog>

      <UiDialog
        header={`Employee — ${selected?.fullName ?? ''}`}
        visible={employeeOpen}
        onVisibleChange={setEmployeeOpen}
        width="min(480px, 95vw)"
        footer={<UiButton label="Save" onClick={saveEmployee} />}
      >
        <p className="mt-0 text-muted">Approvals go up the linked employee's supervisor chain, so a user who submits documents needs an employee.</p>
        <div className="field">
          <label htmlFor="ue">Employee</label>
          <UiSelect
            inputId="ue"
            options={employees}
            value={employeeId}
            onChange={setEmployeeId}
            optionLabel="label"
            optionValue="value"
            filter
            showClear
            placeholder="Not linked"
            ariaLabel="Employee"
          />
        </div>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </UiDialog>

      <UiDialog
        header={`Roles — ${selected?.fullName ?? ''}`}
        visible={rolesOpen}
        onVisibleChange={setRolesOpen}
        width="min(720px, 95vw)"
      >
        <UiTableWrap>
          <table className="ui-table">
            <thead>
              <tr>
                <th>Role</th>
                <th>Scope</th>
                <th className="actions"></th>
              </tr>
            </thead>
            <tbody>
              {assignments.length === 0 ? (
                <tr>
                  <td colSpan={3}>
                    <EmptyState title="No roles assigned." />
                  </td>
                </tr>
              ) : (
                assignments.map(a => (
                  <tr key={a.id}>
                    <td>{a.role.name}</td>
                    <td>{scopeLabel(a)}</td>
                    <td className="actions">
                      <UiButton icon="trash" severity="danger" text ariaLabel="Remove" onClick={() => remove(a)} />
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </UiTableWrap>
        <section className="toolbar" aria-label="Add role">
          <UiSelect
            options={roles}
            value={add.roleId}
            onChange={v => setAdd(prev => ({ ...prev, roleId: v }))}
            optionLabel="label"
            optionValue="value"
            placeholder="Role"
            ariaLabel="Role"
          />
          <UiSelect
            options={SCOPE_TYPES}
            value={add.scopeType}
            onChange={v => setAdd(prev => ({ ...prev, scopeType: v, scopeId: null }))}
            placeholder="Scope"
            ariaLabel="Scope type"
          />
          {add.scopeType !== 'Global' && (
            <UiSelect
              options={scopeOptions[add.scopeType] ?? []}
              value={add.scopeId}
              onChange={v => setAdd(prev => ({ ...prev, scopeId: v }))}
              optionLabel="label"
              optionValue="value"
              placeholder="Select"
              ariaLabel="Scope"
            />
          )}
          <UiButton label="Add" icon="plus" onClick={assign} disabled={!add.roleId} />
        </section>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </UiDialog>
    </>
  );
}
