import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiPaginator, UiTableWrap, fmtNumber, label as fmtLabel, paginate, useToast } from '@/components/ui';

/** Employees with their current basic and gross; open one to see and change the salary history. */
export function PayrollSalaries() {
  const toast = useToast();
  const navigate = useNavigate();

  const [q, setQ] = useState('');
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);

  const filtered = useMemo(() => {
    const s = q.trim().toLowerCase();
    return s ? rows.filter((r) => `${r.employeeNumber} ${r.fullName}`.toLowerCase().includes(s)) : rows;
  }, [rows, q]);
  const pageRows = useMemo(() => paginate(filtered, page, pageSize), [filtered, page, pageSize]);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setRows(await http.get('/api/payroll/salaries/summary'));
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load salaries', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <>
      <style>{'tr.clickable { cursor: pointer }'}</style>
      <PageHeader title="Employee salaries" subtitle={`${filtered.length} employees`} />
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="sal-q">Search</label>
          <input
            id="sal-q"
            className="ui-input"
            type="search"
            value={q}
            onChange={(e) => {
              setQ(e.target.value);
              setPage(0);
            }}
            placeholder="Number or name"
            aria-label="Search employees"
          />
        </div>
        <UiButton label="Refresh" icon="refresh" severity="secondary" outlined onClick={load} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>No.</th>
              <th>Name</th>
              <th>Job</th>
              <th>Hired</th>
              <th>GOSI</th>
              <th className="num">Basic</th>
              <th className="num">Gross</th>
            </tr>
          </thead>
          <tbody>
            {pageRows.length ? (
              pageRows.map((r) => (
                <tr key={r.id} className="clickable" tabIndex={0} onClick={() => navigate(`/payroll/salaries/${r.id}`)} onKeyDown={(e) => e.key === 'Enter' && navigate(`/payroll/salaries/${r.id}`)}>
                  <td><b>{r.employeeNumber}</b></td>
                  <td>{r.fullName}</td>
                  <td>{r.jobTitle}</td>
                  <td>{r.hireDate}</td>
                  <td>{fmtLabel(r.gosiType)}</td>
                  <td className="num">{fmtNumber(r.basic, '1.2-2')}</td>
                  <td className="num">{fmtNumber(r.gross, '1.2-2')}</td>
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={7}>
                  <EmptyState title="No employees" message="No employees match the search, or you have no salary access." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator total={filtered.length} page={page} pageSize={pageSize} onPageChange={setPage} onPageSizeChange={setPageSize} />
    </>
  );
}
