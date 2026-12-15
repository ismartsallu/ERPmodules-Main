import { useEffect, useState } from 'react';
import { blobErrorText, saveBlob } from '@/features/payables/payments/pay-util';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import {
  EmptyState,
  PageHeader,
  StatCard,
  UiButton,
  UiDialog,
  UiPaginator,
  UiSelect,
  UiTableWrap,
  UiTag,
  fmtDate,
  fmtNumber,
  humanize,
  useToast,
} from '@/components/ui';

const STATUSES = ['Pending', 'Cleared', 'Reported', 'Rejected', 'Failed'];
const KINDS = ['Standard', 'Simplified'];

export const docSeverity = s =>
  s === 'Cleared' || s === 'Reported' ? 'success' : s === 'Rejected' ? 'danger' : s === 'Failed' ? 'warn' : 'info';

/** Messages are stored as JSON arrays of { code, message } or plain strings. */
export function messageText(json) {
  if (!json) return '';
  try {
    return JSON.parse(json)
      .map(m => (typeof m === 'string' ? m : `${m.code ?? ''} ${m.message ?? ''}`.trim()))
      .join('; ');
  } catch {
    return json;
  }
}

/** E-invoice documents: filters, status chips, warnings and errors, retry, XML viewer and PDF download. */
export function ZatcaDocumentsPage() {
  const toast = useToast();
  const auth = useAuth();

  const [number, setNumber] = useState('');
  const [status, setStatus] = useState(null);
  const [kind, setKind] = useState(null);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [reloadTick, setReloadTick] = useState(0);
  const [total, setTotal] = useState(0);
  const [overdue, setOverdue] = useState(0);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(false);
  const [detail, setDetail] = useState(null);
  const [xmlOpen, setXmlOpen] = useState(false);

  const load = async () => {
    const params = { page: String(page + 1), pageSize: String(pageSize) };
    if (number.trim()) params.number = number.trim();
    if (status) params.status = status;
    if (kind) params.kind = kind;
    if (from) params.from = from;
    if (to) params.to = to;
    setLoading(true);
    try {
      const r = await http.get('/api/zatca/documents', { params });
      setRows(r.rows);
      setTotal(r.total);
      setOverdue(r.overdueSimplified);
    } catch (e) {
      setRows([]);
      toast.add({ severity: 'error', summary: 'Could not load e-invoice documents', detail: errorText(e) });
    }
    setLoading(false);
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, pageSize, reloadTick]);

  const reload = () => {
    setPage(0);
    setReloadTick(t => t + 1);
  };

  const view = async r => {
    try {
      setDetail(await http.get(`/api/zatca/documents/${r.id}`));
      setXmlOpen(true);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load the XML', detail: errorText(e) });
    }
  };

  const pdf = async r => {
    try {
      saveBlob(
        await http.get(`/api/zatca/documents/by-transaction/${r.transactionId}/pdf`, { responseType: 'blob' }),
        `${r.transactionNumber}.pdf`,
      );
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not download the PDF', detail: await blobErrorText(e) });
    }
  };

  const retry = async r => {
    try {
      await http.post(`/api/zatca/documents/${r.id}/retry`, null);
      toast.add({ severity: 'success', summary: 'Submission attempted' });
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Retry failed', detail: errorText(e) });
    }
    await load();
  };

  return (
    <>
      <PageHeader title="E-invoice documents" subtitle={`${total} documents`}>
        <StatCard label="Simplified invoices overdue (open for over 20 h, deadline 24 h)" value={overdue} />
      </PageHeader>
      <section className="toolbar" aria-label="Filters">
        <div className="field">
          <label htmlFor="zd-no">Transaction number</label>
          <input
            id="zd-no"
            className="ui-input"
            type="search"
            value={number}
            onChange={e => setNumber(e.target.value)}
            onKeyDown={e => {
              if (e.key === 'Enter') reload();
            }}
            aria-label="Transaction number"
          />
        </div>
        <div className="field">
          <label htmlFor="zd-st">Status</label>
          <UiSelect
            inputId="zd-st"
            options={STATUSES}
            value={status}
            onChange={v => {
              setStatus(v);
              reload();
            }}
            showClear
            placeholder="All statuses"
            ariaLabel="Status"
          />
        </div>
        <div className="field">
          <label htmlFor="zd-kd">Kind</label>
          <UiSelect
            inputId="zd-kd"
            options={KINDS}
            value={kind}
            onChange={v => {
              setKind(v);
              reload();
            }}
            showClear
            placeholder="All kinds"
            ariaLabel="Kind"
          />
        </div>
        <div className="field">
          <label htmlFor="zd-fr">From</label>
          <input
            id="zd-fr"
            className="ui-input"
            type="date"
            value={from}
            onChange={e => setFrom(e.target.value)}
          />
        </div>
        <div className="field">
          <label htmlFor="zd-to">To</label>
          <input
            id="zd-to"
            className="ui-input"
            type="date"
            value={to}
            onChange={e => setTo(e.target.value)}
          />
        </div>
        <UiButton label="Search" icon="search" severity="secondary" outlined onClick={reload} />
      </section>
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Transaction</th>
              <th>Date</th>
              <th>Kind</th>
              <th className="num">Amount</th>
              <th className="num">ICV</th>
              <th>Status</th>
              <th>Messages</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <EmptyState
                    title="No e-invoice documents"
                    message="Documents appear when AR completes a transaction and e-invoicing is enabled."
                  />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr key={r.id}>
                  <td>
                    <b>{r.transactionNumber}</b>
                    <div className="text-muted text-xs">{r.class}</div>
                  </td>
                  <td>{r.transactionDate}</td>
                  <td>{humanize(r.kind)}</td>
                  <td className="num">
                    {fmtNumber(r.amount, '1.2-2')} {r.currency}
                  </td>
                  <td className="num">{r.icv}</td>
                  <td>
                    <UiTag value={r.status} severity={docSeverity(r.status)} />
                    {r.status === 'Failed' && r.nextAttemptAt && (
                      <div className="text-muted text-xs">
                        retry {fmtDate(r.nextAttemptAt, 'MMM d, HH:mm')} (attempt {r.attempts})
                      </div>
                    )}
                  </td>
                  <td className="text-xs">
                    {r.errors && <div className="text-danger">{messageText(r.errors)}</div>}
                    {r.warnings && <div className="text-muted">{messageText(r.warnings)}</div>}
                  </td>
                  <td className="num">
                    <UiButton icon="file" label="XML" severity="secondary" text onClick={() => view(r)} />
                    <UiButton icon="download" label="PDF" severity="secondary" text onClick={() => pdf(r)} />
                    {auth.can('ZATCA.SUBMIT') && (r.status === 'Failed' || r.status === 'Pending') && (
                      <UiButton label="Retry" severity="secondary" outlined onClick={() => retry(r)} />
                    )}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <UiPaginator
        total={total}
        page={page}
        pageSize={pageSize}
        onPageChange={setPage}
        onPageSizeChange={setPageSize}
      />

      <UiDialog
        header={`XML: ${detail?.transactionNumber ?? ''}`}
        visible={xmlOpen}
        onVisibleChange={setXmlOpen}
        width="min(60rem, 95vw)"
      >
        {detail && (
          <>
            <h3 className="card-title">{detail.clearedXml ? 'Cleared XML (legal invoice)' : 'Signed XML'}</h3>
            <pre
              className="text-xs"
              style={{ whiteSpace: 'pre-wrap', wordBreak: 'break-all', maxHeight: '50vh', overflow: 'auto' }}
              aria-label="Invoice XML"
            >
              {detail.clearedXml || detail.signedXml}
            </pre>
          </>
        )}
      </UiDialog>
    </>
  );
}
