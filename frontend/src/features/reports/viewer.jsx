import { useEffect, useMemo, useState } from 'react';
import { useParams } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiPaginator, UiSelect, UiSortable, UiTableWrap, paginate, useTableSort, useToast } from '@/components/ui';

/** Generic report screen: parameter form from the definition, grid, and Excel/PDF download. */
export function ReportViewer({ code: propCode }) {
  const { code: paramCode } = useParams();
  const code = propCode ?? paramCode;
  const toast = useToast();

  const [def, setDef] = useState(null);
  const [options, setOptions] = useState({});
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(false);
  const [args, setArgs] = useState({});

  /** Rows are arrays: the sort field is the column index as a string ('0', '1', ...). */
  const sort = useTableSort();
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(25);

  const sorted = useMemo(() => sort.apply(result?.rows ?? []), [sort, result]);
  const pageRows = useMemo(() => paginate(sorted, page, size), [sorted, page, size]);

  useEffect(() => {
    let active = true;
    setDef(null);
    setResult(null);
    setArgs({});
    setOptions({});
    setPage(0);
    http
      .get(`/api/reports/${code}`)
      .then(d => {
        if (!active) return;
        setDef(d);
        for (const p of d.parameters.filter(x => x.optionsUrl)) {
          http
            .get(p.optionsUrl)
            .then(o => {
              if (active) setOptions(prev => ({ ...prev, [p.name]: o }));
            })
            .catch(() => {});
        }
      })
      .catch(e => {
        if (active) toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
      });
    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [code]);

  const body = () =>
    Object.fromEntries(
      Object.entries(args)
        .filter(([, v]) => v !== null && v !== undefined && v !== '')
        .map(([k, v]) => [k, String(v)]),
    );

  const run = async e => {
    e?.preventDefault();
    setLoading(true);
    try {
      setResult(await http.post(`/api/reports/${code}/run`, body()));
      setPage(0);
    } catch (err) {
      toast.add({ severity: 'error', summary: 'Report failed', detail: errorText(err) });
    } finally {
      setLoading(false);
    }
  };

  const download = async format => {
    try {
      const blob = await http.post(`/api/reports/${code}/export`, body(), { params: { format }, responseType: 'blob' });
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = `${code}.${format}`;
      a.click();
      URL.revokeObjectURL(a.href);
    } catch (err) {
      toast.add({ severity: 'error', summary: 'Export failed', detail: errorText(err) });
    }
  };

  if (!def) return null;

  return (
    <>
      <PageHeader title={def.title} />
      <form className="toolbar" onSubmit={run} aria-label="Parameters">
        {def.parameters.map(p => (
          <div key={p.name} className="field">
            <label htmlFor={`rp_${p.name}`}>
              {p.label}
              {p.required ? ' *' : ''}
            </label>
            {p.type === 'Select' ? (
              <UiSelect
                inputId={`rp_${p.name}`}
                options={options[p.name] ?? []}
                optionLabel="name"
                optionValue="id"
                value={args[p.name] ?? null}
                onChange={v => setArgs(a => ({ ...a, [p.name]: v }))}
                showClear={!p.required}
                ariaLabel={p.label}
              />
            ) : p.type === 'Date' ? (
              <input
                className="ui-input"
                type="date"
                id={`rp_${p.name}`}
                name={p.name}
                required={p.required}
                value={args[p.name] ?? ''}
                onChange={e => setArgs(a => ({ ...a, [p.name]: e.target.value }))}
              />
            ) : p.type === 'Number' ? (
              <input
                className="ui-input"
                type="number"
                id={`rp_${p.name}`}
                name={p.name}
                required={p.required}
                value={args[p.name] ?? ''}
                onChange={e => setArgs(a => ({ ...a, [p.name]: e.target.value }))}
              />
            ) : (
              <input
                className="ui-input"
                id={`rp_${p.name}`}
                name={p.name}
                required={p.required}
                value={args[p.name] ?? ''}
                onChange={e => setArgs(a => ({ ...a, [p.name]: e.target.value }))}
              />
            )}
          </div>
        ))}
        <UiButton type="submit" label="Run" icon="play" loading={loading} />
        <UiButton label="Export Excel" icon="file-excel" severity="secondary" disabled={!result} onClick={() => download('xlsx')} />
        <UiButton label="Export PDF" icon="file-pdf" severity="secondary" disabled={!result} onClick={() => download('pdf')} />
      </form>
      {result && (
        <>
          {result.truncated && <p role="alert">Showing the first {result.max} rows only.</p>}
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  {result.columns.map((c, i) => (
                    <UiSortable key={c.key} field={String(i)} sort={sort} className={c.type === 'number' ? 'num' : ''}>
                      {c.label}
                    </UiSortable>
                  ))}
                </tr>
              </thead>
              <tbody>
                {pageRows.length === 0 ? (
                  <tr>
                    <td colSpan={result.columns.length}>No rows.</td>
                  </tr>
                ) : (
                  pageRows.map((row, rIdx) => (
                    <tr key={rIdx}>
                      {result.columns.map((c, i) => (
                        <td key={c.key} className={c.type === 'number' ? 'num' : undefined}>
                          {row[i]}
                        </td>
                      ))}
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </UiTableWrap>
          <UiPaginator
            total={sorted.length}
            page={page}
            pageSize={size}
            pageSizes={[25, 50, 100]}
            onPageChange={setPage}
            onPageSizeChange={setSize}
          />
        </>
      )}
    </>
  );
}
