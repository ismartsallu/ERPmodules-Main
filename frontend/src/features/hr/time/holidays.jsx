import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiTableWrap, useToast } from '@/components/ui';
import { DAYS } from './hr-time-util';

const blank = (year) => ({ date: `${year}-01-01`, name: '', nameAr: '' });

/** Company public holidays used by attendance processing and working-day leave counts. */
export function Holidays() {
  const toast = useToast();
  const canEdit = useAuth().can('HR.TIME');

  const [year, setYear] = useState(() => new Date().getFullYear());
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [dlg, setDlg] = useState(false);
  const [editId, setEditId] = useState(null);
  const [dlgError, setDlgError] = useState('');
  const [form, setForm] = useState(() => blank(new Date().getFullYear()));

  const load = useCallback(async (y = year) => {
    setLoading(true);
    try {
      setRows(await http.get('/api/hr/time/holidays', { params: { year: String(y) } }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load holidays', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  }, [year, toast]);

  useEffect(() => {
    load(year);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const open = (h) => {
    setEditId(h?.id ?? null);
    setDlgError('');
    setForm(h ? { date: h.date, name: h.name, nameAr: h.nameAr ?? '' } : blank(year));
    setDlg(true);
  };

  const save = async () => {
    setBusy(true);
    setDlgError('');
    const body = { ...form, nameAr: form.nameAr?.trim() || null };
    try {
      if (editId) await http.put(`/api/hr/time/holidays/${editId}`, body);
      else await http.post('/api/hr/time/holidays', body);
      setDlg(false);
      toast.add({ severity: 'success', summary: 'Holiday saved' });
      await load(year);
    } catch (e) {
      setDlgError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const remove = async (h) => {
    try {
      await http.delete(`/api/hr/time/holidays/${h.id}`);
      toast.add({ severity: 'success', summary: 'Holiday removed' });
      await load(year);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not remove holiday', detail: errorText(e) });
    }
  };

  const dayOfWeek = (d) => DAYS[new Date(`${d}T00:00:00Z`).getUTCDay()] ?? '';

  return (
    <>
      <PageHeader title="Public holidays" subtitle={`${rows.length} holidays in ${year}`}>
        {canEdit && <UiButton icon="plus" label="New holiday" onClick={() => open()} />}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="hol-year">Year</label>
          <UiNumber inputId="hol-year" value={year} onChange={(v) => setYear(v ?? new Date().getFullYear())} min={2000} max={2100} useGrouping={false} ariaLabel="Year" />
        </div>
        <UiButton label="Show" icon="search" severity="secondary" outlined onClick={() => load(year)} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Date</th>
              <th>Day</th>
              <th>Name</th>
              <th>Arabic name</th>
              <th className="actions" />
            </tr>
          </thead>
          <tbody>
            {rows.length ? (
              rows.map((h) => (
                <tr key={h.id}>
                  <td><b>{h.date}</b></td>
                  <td>{dayOfWeek(h.date)}</td>
                  <td>{h.name}</td>
                  <td dir="rtl" lang="ar">{h.nameAr}</td>
                  <td className="actions">
                    {canEdit && (
                      <>
                        <UiButton icon="pencil" text ariaLabel="Edit holiday" onClick={() => open(h)} />
                        <UiButton icon="trash" text severity="danger" ariaLabel="Delete holiday" onClick={() => remove(h)} />
                      </>
                    )}
                  </td>
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={5}>
                  <EmptyState title="No holidays" message={`No public holidays configured for ${year}.`} />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={editId ? 'Edit holiday' : 'New holiday'}
        visible={dlg}
        onVisibleChange={setDlg}
        width="min(30rem, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDlg(false)} />
            <UiButton label="Save" loading={busy} onClick={save} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="hol-date">Date<span className="req">*</span></label>
            <input id="hol-date" className="ui-input" type="date" value={form.date} onChange={(e) => setForm((f) => ({ ...f, date: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="hol-name">Name<span className="req">*</span></label>
            <input id="hol-name" className="ui-input" maxLength={100} value={form.name} onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))} />
          </div>
          <div className="field">
            <label htmlFor="hol-ar">Arabic name</label>
            <input id="hol-ar" className="ui-input" dir="rtl" lang="ar" maxLength={100} value={form.nameAr} onChange={(e) => setForm((f) => ({ ...f, nameAr: e.target.value }))} />
          </div>
        </div>
        {dlgError && <UiMessage severity="error">{dlgError}</UiMessage>}
      </UiDialog>
    </>
  );
}
