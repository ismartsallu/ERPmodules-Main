import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiButton, UiDialog, UiMessage, UiNumber, UiSelect, UiTableWrap, UiTag, fmtNumber, humanize, useToast } from '@/components/ui';
import { lineSeverity, orderSeverity } from './om-util';

/** Return authorisation: book, receive the goods back (sub-inventory, locator, lot / serials, inspection note), credit memo and RMA PDF. */
export function ReturnDetail() {
  const { id } = useParams();
  const auth = useAuth();
  const toast = useToast();

  const [d, setD] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [recvOpen, setRecvOpen] = useState(false);
  const [rows, setRows] = useState([]);
  const [subs, setSubs] = useState([]);

  const receivable = !!d?.lines.some(l => l.status === 'AwaitingReturn');

  const load = useCallback(async () => {
    try {
      const o = await http.get(`/api/om/returns/${id}`);
      setD(o);
      breadcrumbService.setDetail(o.number);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not load return', detail: errorText(e) });
    }
  }, [id, toast]);

  useEffect(() => {
    load();
  }, [load]);

  const act = async path => {
    setBusy(true);
    try {
      const r = await http.post(`/api/om/returns/${d.id}/${path}`, {});
      setD(r && typeof r === 'object' && 'order' in r ? r.order : r);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Action failed', detail: errorText(e) });
    } finally {
      setBusy(false);
    }
  };

  const openReceive = async () => {
    const o = d;
    if (!o) return;
    try {
      setSubs(await http.get(`/api/inv/orgs/${o.warehouseId}/sub-inventories`));
    } catch {
      setSubs([]);
    }
    const base = o.lines
      .filter(l => l.status === 'AwaitingReturn')
      .map(l => ({
        line: l,
        qty: l.quantity - l.received,
        subId: l.subInventoryId,
        locId: null,
        locs: [],
        lot: '',
        serials: '',
        inspection: '',
      }));
    const populated = await Promise.all(
      base.map(async r => {
        if (!r.subId) return r;
        try {
          const locs = await http.get(`/api/inv/sub-inventories/${r.subId}/locators`);
          return { ...r, locs, locId: locs[0]?.id ?? null };
        } catch {
          return r;
        }
      }),
    );
    setRows(populated);
    setError('');
    setRecvOpen(true);
  };

  const patchRow = (idx, p) => setRows(prev => prev.map((x, k) => (k === idx ? { ...x, ...p } : x)));

  const setSub = async (idx, subId) => {
    patchRow(idx, { subId, locId: null, locs: [] });
    if (!subId) return;
    try {
      const locs = await http.get(`/api/inv/sub-inventories/${subId}/locators`);
      setRows(prev => prev.map((x, k) => (k === idx && x.subId === subId ? { ...x, locs, locId: locs[0]?.id ?? null } : x)));
    } catch {
      /* locator list is optional */
    }
  };

  const receive = async () => {
    setError('');
    const lines = rows
      .filter(r => r.qty > 0)
      .map(r => ({
        lineId: r.line.id,
        quantity: r.qty,
        subInventoryId: r.subId,
        locatorId: r.locId,
        lot: r.lot.trim() || null,
        serials: r.serials
          .split(',')
          .map(s => s.trim())
          .filter(Boolean),
        inspectionResult: r.inspection.trim() || null,
      }));
    if (lines.length === 0) {
      setError('Enter a quantity on at least one line.');
      return;
    }
    setBusy(true);
    try {
      const r = await http.post(`/api/om/returns/${d.id}/receive`, { lines });
      setD(r.order);
      setRecvOpen(false);
      if (r.creditError) toast.add({ severity: 'warn', summary: 'Goods received, credit memo not created', detail: r.creditError });
      else toast.add({ severity: 'success', summary: 'Goods received and credited' });
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const pdf = async () => {
    try {
      const blob = await http.get(`/api/om/returns/${d.id}/rma.pdf`, { responseType: 'blob' });
      window.open(URL.createObjectURL(blob), '_blank');
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not print', detail: errorText(e) });
    }
  };

  return (
    <>
      {d && (
        <>
          <PageHeader title={`Return ${d.number}`} subtitle={d.customer}>
            <UiTag value={d.status} severity={orderSeverity(d.status)} />
            <UiButton label="RMA PDF" icon="print" severity="secondary" outlined onClick={pdf} />
            {auth.can('OM.RETURN') && (
              <>
                {d.status === 'Draft' && <UiButton label="Book" loading={busy} onClick={() => act('book')} />}
                {d.status === 'Booked' && (
                  <UiButton label="Receive goods" icon="plus" onClick={openReceive} disabled={!receivable} />
                )}
                {d.canCredit && (
                  <UiButton label="Create credit memo" severity="secondary" outlined loading={busy} onClick={() => act('credit')} />
                )}
                {(d.status === 'Draft' || d.status === 'Booked') && (
                  <UiButton label="Cancel return" severity="danger" text onClick={() => act('cancel')} />
                )}
              </>
            )}
          </PageHeader>
          {d.noReference && (
            <UiMessage severity="warn">No-reference return: it is not tied to an original order or invoice.</UiMessage>
          )}
          {d.canCredit && (
            <UiMessage severity="warn">
              Goods are received but the credit memo has not been created yet: use "Create credit memo" to retry.
            </UiMessage>
          )}
          <div className="surface-card">
            <div className="form-grid cols-3">
              <div className="field">
                <label>Original order</label>
                <div>
                  {d.originalOrderId ? <Link to={`/om/orders/${d.originalOrderId}`}>{d.originalOrder}</Link> : 'None'}
                </div>
              </div>
              <div className="field">
                <label>Receive into warehouse</label>
                <div>{d.warehouse}</div>
              </div>
              <div className="field">
                <label>Date</label>
                <div>{d.orderDate}</div>
              </div>
              <div className="field">
                <label>Total (credit incl. VAT)</label>
                <div>
                  {fmtNumber(d.total, '1.2-2')} {d.currency}
                </div>
              </div>
              <div className="field span-all">
                <label>Description</label>
                <div>{d.description}</div>
              </div>
            </div>
          </div>
          <div className="surface-card">
            <UiTableWrap>
              <table className="ui-table">
                <thead>
                  <tr>
                    <th>#</th>
                    <th>Item</th>
                    <th>UOM</th>
                    <th className="num">Quantity</th>
                    <th className="num">Received</th>
                    <th className="num">Unit price</th>
                    <th className="num">Amount</th>
                    <th className="num">VAT</th>
                    <th>Reason</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {d.lines.map(l => (
                    <tr key={l.id}>
                      <td>{l.lineNumber}</td>
                      <td>
                        <b>{l.itemCode}</b>
                        <br />
                        <span className="text-muted">{l.description}</span>
                      </td>
                      <td>{l.uom}</td>
                      <td className="num">{fmtNumber(l.quantity, '1.0-4')}</td>
                      <td className="num">{fmtNumber(l.received, '1.0-4')}</td>
                      <td className="num">{fmtNumber(l.unitPrice, '1.2-6')}</td>
                      <td className="num">{fmtNumber(l.amount, '1.2-2')}</td>
                      <td className="num">{fmtNumber(l.taxAmount, '1.2-2')}</td>
                      <td>{humanize(l.reason)}</td>
                      <td>
                        <UiTag value={l.status} severity={lineSeverity(l.status)} />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </UiTableWrap>
          </div>
          {(d.receipts.length > 0 || d.creditMemos.length > 0) && (
            <div className="surface-card">
              {d.receipts.length > 0 && (
                <p>
                  <b>Receipts:</b>{' '}
                  {d.receipts.map(r => (
                    <span key={r.id} className="mr-3">
                      {r.number} ({r.shipDate})
                    </span>
                  ))}
                </p>
              )}
              {d.creditMemos.length > 0 && (
                <p>
                  <b>Credit memos:</b>{' '}
                  {d.creditMemos.map(m => (
                    <Link key={m.id} className="mr-3" to={`/ar/transactions/${m.id}`}>
                      {m.number} ({fmtNumber(m.amount, '1.2-2')})
                    </Link>
                  ))}
                </p>
              )}
            </div>
          )}
        </>
      )}

      <UiDialog
        header="Receive returned goods"
        visible={recvOpen}
        onVisibleChange={setRecvOpen}
        width="min(70rem, 96vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setRecvOpen(false)} />
            <UiButton label="Receive" loading={busy} onClick={receive} />
          </>
        }
      >
        <UiTableWrap>
          <table className="ui-table">
            <thead>
              <tr>
                <th>Item</th>
                <th className="num">Quantity</th>
                <th>Sub-inventory</th>
                <th>Locator</th>
                <th>Lot</th>
                <th>Serials (comma separated)</th>
                <th>Inspection note</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((r, idx) => (
                <tr key={r.line.id}>
                  <td>
                    <b>{r.line.itemCode}</b>
                  </td>
                  <td className="num">
                    <UiNumber
                      value={r.qty}
                      onChange={v => patchRow(idx, { qty: v ?? 0 })}
                      min={0}
                      max={r.line.quantity - r.line.received}
                      maxFractionDigits={4}
                      ariaLabel="Quantity received"
                    />
                  </td>
                  <td>
                    <UiSelect
                      options={subs}
                      optionLabel="code"
                      optionValue="id"
                      value={r.subId}
                      onChange={v => setSub(idx, v)}
                      ariaLabel="Sub-inventory"
                    />
                  </td>
                  <td>
                    <UiSelect
                      options={r.locs}
                      optionLabel="code"
                      optionValue="id"
                      value={r.locId}
                      onChange={v => patchRow(idx, { locId: v })}
                      showClear
                      ariaLabel="Locator"
                    />
                  </td>
                  <td>
                    <input
                      className="ui-input"
                      value={r.lot}
                      onChange={e => patchRow(idx, { lot: e.target.value })}
                      maxLength={80}
                      placeholder={r.line.lotControlled ? 'Required' : ''}
                      aria-label="Lot"
                    />
                  </td>
                  <td>
                    <input
                      className="ui-input"
                      value={r.serials}
                      onChange={e => patchRow(idx, { serials: e.target.value })}
                      placeholder={r.line.serialControlled ? 'Required' : ''}
                      aria-label="Serial numbers"
                    />
                  </td>
                  <td>
                    <input
                      className="ui-input"
                      value={r.inspection}
                      onChange={e => patchRow(idx, { inspection: e.target.value })}
                      maxLength={200}
                      aria-label="Inspection note"
                    />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </UiTableWrap>
        {error && <UiMessage severity="error">{error}</UiMessage>}
      </UiDialog>
    </>
  );
}
