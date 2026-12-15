import { Link } from 'react-router-dom';
import { EmptyState, UiTableWrap, UiTag, fmtNumber, label as fmtLabel } from '@/components/ui';

/** Lines of a min-max run with all numbers and a link to the requisition / move order created. */
export function MinMaxResults({ lines = [] }) {
  return (
    <>
      <style>{'.mm-msg { color: var(--ui-text-muted); font-size: .8rem }'}</style>
      <UiTableWrap maxHeight="none">
        <table className="ui-table">
          <thead>
            <tr>
              <th>Item</th>
              <th>Sub-inv</th>
              <th className="num">On hand</th>
              <th className="num">On order</th>
              <th className="num">Open demand</th>
              <th className="num">Available</th>
              <th className="num">Min</th>
              <th className="num">Max</th>
              <th className="num">Order qty</th>
              <th>Source</th>
              <th>Result</th>
            </tr>
          </thead>
          <tbody>
            {lines.map(l => (
              <tr key={l.id}>
                <td>
                  <b>{l.itemCode}</b> <span className="mm-msg">{l.description}</span>
                </td>
                <td>{l.subInventoryCode}</td>
                <td className="num">{fmtNumber(l.onHand, '1.0-4')}</td>
                <td className="num">{fmtNumber(l.onOrder, '1.0-4')}</td>
                <td className="num">{fmtNumber(l.openDemand, '1.0-4')}</td>
                <td className="num">{fmtNumber(l.available, '1.0-4')}</td>
                <td className="num">{fmtNumber(l.minQty, '1.0-4')}</td>
                <td className="num">{fmtNumber(l.maxQty, '1.0-4')}</td>
                <td className="num"><b>{fmtNumber(l.orderQty, '1.0-4')}</b></td>
                <td>
                  {fmtLabel(l.sourceType)}
                  {l.sourceOrgCode ? ' ' + l.sourceOrgCode : ''}
                  {l.sourceSubInventoryCode ? ' ' + l.sourceSubInventoryCode : ''}
                </td>
                <td>
                  <UiTag value={l.result} severity={l.result === 'None' ? 'secondary' : 'success'} />
                  {l.result === 'Requisition' && l.resultDocumentId && <Link to={`/po/requisitions/${l.resultDocumentId}`}>{l.resultNumber}</Link>}
                  {l.result === 'MoveOrder' && l.resultDocumentId && <Link to={`/inv/move-orders/${l.resultDocumentId}`}>{l.resultNumber}</Link>}
                  {l.message && <div className="mm-msg">{l.message}</div>}
                </td>
              </tr>
            ))}
            {!lines.length && (
              <tr>
                <td colSpan={11}>
                  <EmptyState title="Nothing to replenish" message="No item is below its minimum quantity." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
    </>
  );
}
