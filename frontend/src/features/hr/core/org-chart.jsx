import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiTab, UiTabs, useToast } from '@/components/ui';

function PersonNodes({ nodes }) {
  return (
    <>
      {nodes.map(n => (
        <li key={n.id}>
          <Link to={`/hr/employees/${n.id}`}>
            <b>{n.fullName}</b>
          </Link>
          <span className="oc-meta">
            {' '}
            · {n.jobTitle}
            {n.department ? ` · ${n.department}` : ''}
          </span>
          {n.children?.length > 0 && (
            <ul aria-label={`Reports of ${n.fullName}`}>
              <PersonNodes nodes={n.children} />
            </ul>
          )}
        </li>
      ))}
    </>
  );
}

function DeptNodes({ nodes }) {
  return (
    <>
      {nodes.map(n => (
        <li key={n.id}>
          <b>{n.name}</b>{' '}
          <span className="oc-meta">
            ({n.code}) · {n.headcount} people
            {n.manager ? ` · head: ${n.manager}` : ''}
            {!n.isActive ? ' · inactive' : ''}
          </span>
          {n.children?.length > 0 && (
            <ul aria-label={`Sub-departments of ${n.name}`}>
              <DeptNodes nodes={n.children} />
            </ul>
          )}
        </li>
      ))}
    </>
  );
}

/** Reporting lines and the department tree as nested lists (keyboard and screen-reader friendly). */
export function OrgChart() {
  const toast = useToast();
  const [tab, setTab] = useState('people');
  const [people, setPeople] = useState([]);
  const [depts, setDepts] = useState([]);

  useEffect(() => {
    http
      .get('/api/hr/org-chart')
      .then(r => {
        setPeople(r.employees ?? []);
        setDepts(r.departments ?? []);
      })
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load the org chart', detail: errorText(e) }));
  }, [toast]);

  return (
    <>
      <style>{`
        ul.oc-tree, ul.oc-tree ul { list-style: none; margin: 0; padding: 0; }
        ul.oc-tree ul { margin-inline-start: 1.25rem; padding-inline-start: 1rem; border-inline-start: 1px solid var(--ui-border); }
        .oc-tree li { padding: .25rem 0; }
        .oc-meta { color: var(--ui-text-muted); font-size: .85rem; }
      `}</style>
      <PageHeader title="Org chart" subtitle="Reporting lines and departments" />
      <UiTabs value={tab} onValueChange={setTab}>
        <UiTab value="people" label="Reporting lines">
          <div className="surface-card">
            {people.length ? (
              <ul className="oc-tree" aria-label="Reporting lines">
                <PersonNodes nodes={people} />
              </ul>
            ) : (
              <EmptyState title="No employees" message="There are no active employees in your scope." />
            )}
          </div>
        </UiTab>
        <UiTab value="depts" label="Departments">
          <div className="surface-card">
            {depts.length ? (
              <ul className="oc-tree" aria-label="Departments">
                <DeptNodes nodes={depts} />
              </ul>
            ) : (
              <EmptyState title="No departments" message="Create departments under HR, Departments." />
            )}
          </div>
        </UiTab>
      </UiTabs>
    </>
  );
}
