import { useCallback, useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiSelect, UiTab, UiTableWrap, UiTabs, UiTag, useToast } from '@/components/ui';
import { iso, loadEmployees, riyadhStamp } from './hr-time-util';

const DIRS = ['In', 'Out', 'Unknown'];

/** Raw clock events: browse, add a manual punch (note required) and import a biometric device CSV (Asia/Riyadh local times). */
export function Punches() {
  const toast = useToast();

  const [tab, setTab] = useState('punches');
  const [employees, setEmployees] = useState([]);
  const [rows, setRows] = useState([]);
  const [imports, setImports] = useState([]);
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [dlgError, setDlgError] = useState('');
  const [employeeId, setEmployeeId] = useState(null);
  const [from, setFrom] = useState(() => iso(new Date(Date.now() - 7 * 86400000)));
  const [to, setTo] = useState(() => iso(new Date()));
  const [file, setFile] = useState(null);
  const [manualOpen, setManualOpen] = useState(false);
  const [m, setM] = useState({ employeeId: null, localTime: '', direction: 'In', note: '' });

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const params = { from, to };
      if (employeeId) params.employeeId = String(employeeId);
      setRows(await http.get('/api/hr/time/punches', { params }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load punches', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [from, to, employeeId, toast]);

  const loadImports = useCallback(async () => {
    try {
      setImports(await http.get('/api/hr/time/punches/imports'));
    } catch {
      /* list is optional */
    }
  }, []);

  useEffect(() => {
    load();
    loadImports();
    loadEmployees().then(setEmployees).catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const openManual = () => {
    setDlgError('');
    setM({ employeeId: null, localTime: '', direction: 'In', note: '' });
    setManualOpen(true);
  };

  const saveManual = async () => {
    setBusy(true);
    setDlgError('');
    try {
      const t = m.localTime.length === 16 ? `${m.localTime}:00` : m.localTime;
      await http.post('/api/hr/time/punches', { ...m, localTime: t });
      setManualOpen(false);
      toast.add({ severity: 'success', summary: 'Punch added' });
      await load();
    } catch (e) {
      setDlgError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const runImport = async () => {
    if (!file) return;
    setBusy(true);
    try {
      const fd = new FormData();
      fd.append('file', file, file.name);
      const r = await http.post('/api/hr/time/punches/import', fd);
      setResult(r);
      await loadImports();
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Import failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const processImported = async (r) => {
    setBusy(true);
    try {
      const x = await http.post('/api/hr/time/attendance/process', { from: r.from, to: r.to });
      toast.add({ severity: 'success', summary: `Processed ${x.processed} days` });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Processing failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Punches & import" subtitle="Clock events from the web, devices and manual corrections" />
      <UiTabs value={tab} onValueChange={setTab}>
        <UiTab value="punches" label="Punches">
          <section className="toolbar" aria-label="Filters">
            <div className="field">
              <label htmlFor="pu-emp">Employee</label>
              <UiSelect inputId="pu-emp" options={employees} optionLabel="label" optionValue="id" filter showClear placeholder="All employees" value={employeeId} onChange={setEmployeeId} ariaLabel="Employee" />
            </div>
            <div className="field">
              <label htmlFor="pu-from">From</label>
              <input id="pu-from" className="ui-input" type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="pu-to">To</label>
              <input id="pu-to" className="ui-input" type="date" value={to} onChange={(e) => setTo(e.target.value)} />
            </div>
            <UiButton label="Show" icon="search" severity="secondary" outlined onClick={load} />
            <UiButton label="Manual punch" icon="plus" onClick={openManual} />
          </section>
          <UiTableWrap loading={loading}>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Employee</th>
                  <th>Time (Riyadh)</th>
                  <th>Direction</th>
                  <th>Source</th>
                  <th>Device</th>
                  <th>Note</th>
                </tr>
              </thead>
              <tbody>
                {rows.length ? (
                  rows.map((p) => (
                    <tr key={p.id}>
                      <td><b>{p.employeeNumber}</b> {p.employeeName}</td>
                      <td>{riyadhStamp(p.punchAt)}</td>
                      <td>{p.direction}</td>
                      <td><UiTag value={p.source} severity={p.source === 'Manual' ? 'warn' : 'secondary'} /></td>
                      <td>{p.deviceId}</td>
                      <td>{p.note}</td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={6}>
                      <EmptyState title="No punches" message="No punches in this period." />
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </UiTab>
        <UiTab value="import" label="Import device file">
          <section className="surface-card" aria-label="Import">
            <h3 className="card-title">CSV import</h3>
            <p className="text-muted mb-3">
              Columns: employee number (or national id), timestamp, direction (optional), device id. Header names are matched loosely. Times are Asia/Riyadh. Rows already imported are counted as duplicates, not errors.
            </p>
            <div className="form-grid cols-2">
              <div className="field">
                <label htmlFor="imp-file">File (.csv)</label>
                <input id="imp-file" type="file" accept=".csv,.txt" onChange={(e) => setFile(e.target.files?.[0] ?? null)} />
              </div>
            </div>
            <div className="form-actions">
              <UiButton icon="upload" label="Import" loading={busy} disabled={!file} onClick={runImport} />
            </div>
            {result && (
              <>
                <UiMessage severity={result.import.errorCount ? 'warn' : 'success'}>
                  {result.import.fileName}: {result.import.importedCount} imported, {result.import.duplicateCount} duplicates, {result.import.errorCount} errors.
                </UiMessage>
                {result.import.errors && <pre className="mt-2 text-muted whitespace-pre-wrap">{result.import.errors}</pre>}
                {result.from && (
                  <div className="mt-3">
                    <UiButton label={`Process ${result.from} to ${result.to}`} icon="refresh" severity="secondary" outlined loading={busy} onClick={() => processImported(result)} />
                  </div>
                )}
              </>
            )}
          </section>
          <h3 className="card-title mt-4">Recent imports</h3>
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>File</th>
                  <th>When</th>
                  <th className="num">Rows</th>
                  <th className="num">Imported</th>
                  <th className="num">Duplicates</th>
                  <th className="num">Errors</th>
                </tr>
              </thead>
              <tbody>
                {imports.length ? (
                  imports.map((i) => (
                    <tr key={i.id}>
                      <td>{i.fileName}</td>
                      <td>{riyadhStamp(i.createdAt)}</td>
                      <td className="num">{i.rowCount}</td>
                      <td className="num">{i.importedCount}</td>
                      <td className="num">{i.duplicateCount}</td>
                      <td className="num">{i.errorCount}</td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={6}>
                      <EmptyState title="No imports yet" message="Imported files are listed here." />
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </UiTab>
      </UiTabs>

      <UiDialog
        header="Manual punch"
        visible={manualOpen}
        onVisibleChange={setManualOpen}
        width="min(30rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setManualOpen(false)} />
            <UiButton label="Save" loading={busy} onClick={saveManual} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="mp-emp">Employee<span className="req">*</span></label>
            <UiSelect inputId="mp-emp" options={employees} optionLabel="label" optionValue="id" filter value={m.employeeId} onChange={(v) => setM((x) => ({ ...x, employeeId: v }))} ariaLabel="Employee" />
          </div>
          <div className="field">
            <label htmlFor="mp-time">Date and time (Riyadh)<span className="req">*</span></label>
            <input id="mp-time" className="ui-input" type="datetime-local" value={m.localTime} onChange={(e) => setM((x) => ({ ...x, localTime: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="mp-dir">Direction</label>
            <UiSelect inputId="mp-dir" options={DIRS} value={m.direction} onChange={(v) => setM((x) => ({ ...x, direction: v }))} ariaLabel="Direction" />
          </div>
          <div className="field">
            <label htmlFor="mp-note">Reason<span className="req">*</span></label>
            <input id="mp-note" className="ui-input" maxLength={200} value={m.note} onChange={(e) => setM((x) => ({ ...x, note: e.target.value }))} />
            <small className="hint">Required: why is this punch entered by hand?</small>
          </div>
        </div>
        {dlgError && <UiMessage severity="error">{dlgError}</UiMessage>}
      </UiDialog>
    </>
  );
}
