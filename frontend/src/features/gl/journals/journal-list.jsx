import { useEffect, useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiPaginator, UiSelect, UiTableWrap, UiTag, fmtNumber, paginate, useToast } from '@/components/ui';

const STATUSES = ['Draft', 'PendingApproval', 'Approved', 'Posted', 'Rejected'];

/** Journals with ledger / period / status / source filters. */
export function JournalList() {
  const toast = useToast();
  const auth = useAuth();
  const [searchParams] = useSearchParams();

  const [rows, setRows] = useState([]);
  const [ledgers, setLedgers] = useState([]);
  const [periods, setPeriods] = useState([]);
  const [sources, setSources] = useState([]);
  const [loading, setLoading] = useState(false);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [ledgerId, setLedgerId] = useState(null);
  const [periodId, setPeriodId] = useState(null);
  const [status, setStatus] = useState(null);
  const [source, setSource] = useState(null);
  const [ccid, setCcid] = useState(null);

  const pageRows = useMemo(() => paginate(rows, page, size), [rows, page, size]);

  const load = async (f = {}) => {
    const lid = 'ledgerId' in f ? f.ledgerId : ledgerId;
    const pid = 'periodId' in f ? f.periodId : periodId;
    const st = 'status' in f ? f.status : status;
    const src = 'source' in f ? f.source : source;
    const cid = 'ccid' in f ? f.ccid : ccid;
    const params = {};
    if (lid) params.ledgerId = String(lid);
    if (pid) params.periodId = String(pid);
    if (st) params.status = st;
    if (src) params.source = src;
    if (cid) params.ccid = String(cid);
    setLoading(true);
    try {
      setRows(await http.get('/api/gl/journals', { params }));
      setPage(0);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    http.get('/api/org/ledgers').then(setLedgers).catch(() => {});
    http.get('/api/gl/journal-sources').then(setSources).catch(() => {});
    // Drill-down from account inquiry: /gl/journals?ledgerId=&periodId=&ccid=
    const num = k => (searchParams.get(k) ? Number(searchParams.get(k)) : null);
    const initLedger = num('ledgerId');
    const initCcid = num('ccid');
    const initStatus = initCcid ? 'Posted' : null;
    const initPeriod = num('periodId');
    setLedgerId(initLedger);
    setCcid(initCcid);
    if (initStatus) setStatus(initStatus);
    if (initLedger) {
      http.get(`/api/org/ledgers/${initLedger}/periods`).then(p => {
        setPeriods(p);
        setPeriodId(initPeriod);
        load({ ledgerId: initLedger, periodId: initPeriod, status: initStatus, source: null, ccid: initCcid });
      });
    } else {
      load({ ledgerId: null, periodId: null, status: initStatus, source: null, ccid: initCcid });
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const clearAccount = () => {
    setCcid(null);
    load({ ccid: null });
  };

  const sev = s => ({ Posted: 'success', Approved: 'info', PendingApproval: 'warn', Rejected: 'danger' })[s] ?? 'secondary';

  const ledgerChanged = async lid => {
    setLedgerId(lid);
    setPeriodId(null);
    setPeriods(lid ? await http.get(`/api/org/ledgers/${lid}/periods`) : []);
    await load({ ledgerId: lid, periodId: null });
  };

  return (
    <>
      <PageHeader title="Journals">
        {auth.can('GL.JOURNAL_ENTER') && (
          <Link to="/gl/journals/new">
            <UiButton label="New journal" icon="plus" />
          </Link>
        )}
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <UiSelect
          options={ledgers}
          optionLabel="name"
          optionValue="id"
          value={ledgerId}
          onChange={ledgerChanged}
          showClear
          placeholder="Ledger"
          ariaLabel="Ledger"
        />
        <UiSelect
          options={periods}
          optionLabel="name"
          optionValue="id"
          value={periodId}
          onChange={v => {
            setPeriodId(v);
            load({ periodId: v });
          }}
          showClear
          placeholder="Period"
          ariaLabel="Period"
        />
        <UiSelect
          options={STATUSES}
          value={status}
          onChange={v => {
            setStatus(v);
            load({ status: v });
          }}
          showClear
          placeholder="Status"
          ariaLabel="Status"
        />
        <UiSelect
          options={sources}
          optionLabel="name"
          optionValue="code"
          value={source}
          onChange={v => {
            setSource(v);
            load({ source: v });
          }}
          showClear
          placeholder="Source"
          ariaLabel="Source"
        />
        {ccid && (
          <UiButton
            label="Account filter on — clear"
            icon="times"
            severity="secondary"
            size="small"
            outlined
            onClick={clearAccount}
          />
        )}
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Number</th>
              <th>Name</th>
              <th>Date</th>
              <th>Source</th>
              <th>Category</th>
              <th>Currency</th>
              <th className="num">Total Dr</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {pageRows.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <EmptyState title="No journals" message="No journals match." />
                </td>
              </tr>
            ) : (
              pageRows.map(r => (
                <tr key={r.id}>
                  <td>
                    <Link to={`/gl/journals/${r.id}`}>{r.number}</Link>
                  </td>
                  <td>{r.name}</td>
                  <td>{r.accountingDate}</td>
                  <td>{r.sourceCode}</td>
                  <td>{r.categoryCode}</td>
                  <td>{r.currency}</td>
                  <td className="num">{fmtNumber(r.totalDr, '1.2-2')}</td>
                  <td>
                    <UiTag value={r.status} severity={sev(r.status)} />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      {rows.length > 20 && (
        <UiPaginator total={rows.length} page={page} pageSize={size} onPageChange={setPage} onPageSizeChange={setSize} />
      )}
    </>
  );
}
