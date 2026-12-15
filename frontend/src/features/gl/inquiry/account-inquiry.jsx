import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiSelect, UiTableWrap, fmtNumber, useToast } from '@/components/ui';

/** One row per period for an account: Actual, Budget and Encumbrance. Journal drill-down goes to /gl/journals (built by the Journals feature). */
export function AccountInquiry() {
  const toast = useToast();
  const [searchParams] = useSearchParams();

  const [ledgers, setLedgers] = useState([]);
  const [periods, setPeriods] = useState([]);
  const [rows, setRows] = useState(null);
  const [loading, setLoading] = useState(false);
  const [ledgerId, setLedgerId] = useState(null);
  const [fromId, setFromId] = useState(null);
  const [toId, setToId] = useState(null);
  const [code, setCode] = useState('');
  const [ccid, setCcid] = useState(null);

  const loadPeriods = async (lid = ledgerId) => {
    if (!lid) {
      setPeriods([]);
      return;
    }
    setPeriods(await http.get(`/api/org/ledgers/${lid}/periods`));
  };

  const run = async (lid = ledgerId, c = code, fid = fromId, tid = toId) => {
    setLoading(true);
    try {
      const r = await http.get('/api/gl/balances/account-inquiry', {
        params: { ledgerId: lid, code: c, fromPeriodId: fid, toPeriodId: tid },
      });
      setCcid(r.ccid);
      setRows(r.rows);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Failed', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    http.get('/api/org/ledgers').then(setLedgers);
    const lidParam = searchParams.get('ledgerId');
    if (lidParam) {
      const lid = +lidParam;
      const c = searchParams.get('code') ?? '';
      const pid = searchParams.get('periodId') ? +searchParams.get('periodId') : null;
      setLedgerId(lid);
      setCode(c);
      loadPeriods(lid).then(() => {
        setFromId(pid);
        setToId(pid);
        if (c && pid) run(lid, c, pid, pid);
      });
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const drillLink = periodId => {
    const sp = new URLSearchParams();
    if (ledgerId != null) sp.set('ledgerId', String(ledgerId));
    if (periodId != null) sp.set('periodId', String(periodId));
    if (ccid != null) sp.set('ccid', String(ccid));
    return `/gl/journals?${sp.toString()}`;
  };

  return (
    <>
      <PageHeader title="Account Inquiry" />
      <section className="toolbar" aria-label="Filter">
        <UiSelect
          options={ledgers}
          optionLabel="name"
          optionValue="id"
          value={ledgerId}
          onChange={v => {
            setLedgerId(v);
            loadPeriods(v);
          }}
          placeholder="Ledger"
          ariaLabel="Ledger"
        />
        <input
          className="ui-input"
          value={code}
          onChange={e => setCode(e.target.value)}
          placeholder="Account code, e.g. 01.1000"
          aria-label="Account code"
        />
        <UiSelect
          options={periods}
          optionLabel="name"
          optionValue="id"
          value={fromId}
          onChange={setFromId}
          placeholder="From period"
          ariaLabel="From period"
        />
        <UiSelect
          options={periods}
          optionLabel="name"
          optionValue="id"
          value={toId}
          onChange={setToId}
          placeholder="To period"
          ariaLabel="To period"
        />
        <UiButton
          label="Run"
          icon="play"
          onClick={() => run()}
          disabled={!ledgerId || !code || !fromId || !toId}
          loading={loading}
        />
      </section>
      {rows && (
        <UiTableWrap>
          <table className="ui-table">
            <thead>
              <tr>
                <th>Period</th>
                <th className="num">Opening</th>
                <th className="num">Dr</th>
                <th className="num">Cr</th>
                <th className="num">Ending</th>
                <th className="num">Budget Dr-Cr</th>
                <th className="num">Encumbrance Dr-Cr</th>
                <th>Journals</th>
              </tr>
            </thead>
            <tbody>
              {rows.length === 0 ? (
                <tr>
                  <td colSpan={8}>
                    <EmptyState title="No periods" message="No periods in this range." />
                  </td>
                </tr>
              ) : (
                rows.map(r => (
                  <tr key={r.periodId}>
                    <td>{r.period}</td>
                    <td className="num">{fmtNumber(r.actual.opening, '1.2-2')}</td>
                    <td className="num">{fmtNumber(r.actual.dr, '1.2-2')}</td>
                    <td className="num">{fmtNumber(r.actual.cr, '1.2-2')}</td>
                    <td className="num">{fmtNumber(r.actual.ending, '1.2-2')}</td>
                    <td className="num">{r.budget ? fmtNumber(r.budget.dr - r.budget.cr, '1.2-2') : ''}</td>
                    <td className="num">
                      {r.encumbrance ? fmtNumber(r.encumbrance.dr - r.encumbrance.cr, '1.2-2') : ''}
                    </td>
                    <td>
                      <Link to={drillLink(r.periodId)}>Journal lines</Link>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </UiTableWrap>
      )}
    </>
  );
}
