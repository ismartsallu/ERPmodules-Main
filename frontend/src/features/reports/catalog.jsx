import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { http } from '@/lib/api-client';
import { PageHeader } from '@/components/ui';

/** Reports the current user can run, grouped by module (the API already filters by permission). */
export function ReportCatalog() {
  const [modules, setModules] = useState([]);

  useEffect(() => {
    http.get('/api/reports').then(setModules).catch(() => {});
  }, []);

  return (
    <>
      <PageHeader title="Reports" />
      {modules.length === 0 ? (
        <p>No reports available for your permissions.</p>
      ) : (
        modules.map(m => (
          <section key={m.module} className="surface-card" aria-label={m.module}>
            <h3 className="card-title">{m.module}</h3>
            <ul>
              {m.reports.map(r => (
                <li key={r.code}>
                  <Link to={`/reports/${r.code}`}>{r.title}</Link>
                </li>
              ))}
            </ul>
          </section>
        ))
      )}
    </>
  );
}
