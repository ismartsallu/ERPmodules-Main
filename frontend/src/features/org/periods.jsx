import { useEffect, useRef, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiNumber, UiSelect, UiTableWrap, UiTag, useToast } from '@/components/ui';

const ACTIONS_BY_STATUS = {
  NeverOpened: [
    { label: 'Open', to: 'Open', sev: 'success' },
    { label: 'Future entry', to: 'FutureEntry', sev: 'info' },
  ],
  FutureEntry: [{ label: 'Open', to: 'Open', sev: 'success' }],
  Open: [{ label: 'Close', to: 'Closed', sev: 'warn' }],
  Closed: [
    { label: 'Reopen', to: 'Open', sev: 'success' },
    { label: 'Close permanently', to: 'PermanentlyClosed', sev: 'danger' },
  ],
};

const SEVERITY_BY_STATUS = {
  Open: 'success',
  FutureEntry: 'info',
  Closed: 'warn',
  PermanentlyClosed: 'danger',
};

/** Open / close GL periods per ledger, and generate a calendar's periods for a fiscal year. */
export function Periods() {
  const toast = useToast();
  const auth = useAuth();

  const [ledgers, setLedgers] = useState([]);
  const [calendars, setCalendars] = useState([]);
  const [periods, setPeriods] = useState([]);
  const [ledgerId, setLedgerId] = useState(null);
  const [year, setYear] = useState(() => new Date().getFullYear());
  const yearRef = useRef(year);
  const [genCalendar, setGenCalendar] = useState(null);
  const [genYear, setGenYear] = useState(() => new Date().getFullYear());
  const [genAdj, setGenAdj] = useState(true);

  useEffect(() => {
    http.get('/api/org/ledgers').then(setLedgers).catch(() => {});
    http.get('/api/org/calendars').then(setCalendars).catch(() => {});
  }, []);

  const load = async (lid = ledgerId, y = yearRef.current) => {
    if (!lid) return;
    try {
      setPeriods(await http.get(`/api/org/ledgers/${lid}/periods`, { params: { year: y } }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
    }
  };

  const actions = status => ACTIONS_BY_STATUS[status] ?? [];
  const severity = s => SEVERITY_BY_STATUS[s] ?? 'secondary';

  const move = async (p, to) => {
    if (to === 'PermanentlyClosed' && !confirm(`Permanently close ${p.name}? This cannot be undone.`)) return;
    try {
      await http.put(`/api/org/ledgers/${ledgerId}/periods/${p.id}/status`, { status: to });
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Not changed', detail: errorText(e) });
    }
  };

  const generate = async () => {
    try {
      await http.post(`/api/org/calendars/${genCalendar}/periods`, {
        fiscalYear: genYear,
        adjustmentPeriod: genAdj,
      });
      toast.add({ severity: 'success', summary: `Periods for ${genYear} created` });
      await load();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Not generated', detail: errorText(e) });
    }
  };

  return (
    <div className="p-org-periods">
      <style>{`.p-org-periods .row-actions { display: flex; gap: 6px; flex-wrap: wrap; }`}</style>
      <PageHeader title="Accounting Periods" />

      {auth.can('ORG.MANAGE') && (
        <section className="toolbar" aria-label="Generate periods">
          <UiSelect
            options={calendars}
            optionLabel="name"
            optionValue="id"
            value={genCalendar}
            onChange={setGenCalendar}
            placeholder="Calendar"
            ariaLabel="Calendar"
          />
          <UiNumber value={genYear} onChange={setGenYear} useGrouping={false} ariaLabel="Fiscal year" />
          <div className="field check">
            <UiCheckbox inputId="adj" binary checked={genAdj} onChange={setGenAdj} />
            <label htmlFor="adj">Adjustment period</label>
          </div>
          <UiButton label="Generate year" icon="calendar-plus" severity="secondary" onClick={generate} disabled={!genCalendar} />
        </section>
      )}

      <section className="toolbar" aria-label="Filter">
        <UiSelect
          options={ledgers}
          optionLabel="name"
          optionValue="id"
          value={ledgerId}
          onChange={v => {
            setLedgerId(v);
            load(v, yearRef.current);
          }}
          placeholder="Select ledger"
          ariaLabel="Ledger"
        />
        {/* onBlur bubbles from the inner input, so this runs after UiNumber commits its value on blur */}
        <span onBlur={() => load(ledgerId, yearRef.current)}>
          <UiNumber
            value={year}
            onChange={v => {
              yearRef.current = v;
              setYear(v);
            }}
            useGrouping={false}
            ariaLabel="Year"
          />
        </span>
      </section>

      <UiTableWrap>
        <table className="ui-table">
          <thead>
            <tr>
              <th className="num">#</th>
              <th>Period</th>
              <th>From</th>
              <th>To</th>
              <th>Status</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            {periods.length === 0 ? (
              <tr>
                <td colSpan={6}>
                  <EmptyState
                    title={ledgerId ? 'No periods for this year' : 'Select a ledger'}
                    message={ledgerId ? 'Generate them for the ledger calendar.' : ''}
                  />
                </td>
              </tr>
            ) : (
              periods.map(p => (
                <tr key={p.id}>
                  <td className="num">{p.periodNum}</td>
                  <td>{p.name}</td>
                  <td>{p.startDate}</td>
                  <td>{p.endDate}</td>
                  <td>
                    <UiTag value={p.status} severity={severity(p.status)} />
                  </td>
                  <td className="row-actions">
                    {actions(p.status).map(a => (
                      <UiButton key={a.to} size="small" label={a.label} severity={a.sev} outlined onClick={() => move(p, a.to)} />
                    ))}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
    </div>
  );
}
