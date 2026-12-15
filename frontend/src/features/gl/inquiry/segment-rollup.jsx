import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiNumber, UiSelect, UiTableWrap, fmtNumber, useToast } from '@/components/ui';

/** Totals by segment value, parent values indented above their children (a parent includes all descendants). */
export function SegmentRollup() {
  const toast = useToast();
  const [ledgers, setLedgers] = useState([]);
  const [periods, setPeriods] = useState([]);
  const [nodes, setNodes] = useState(null);
  const [loading, setLoading] = useState(false);
  const [ledgerId, setLedgerId] = useState(null);
  const [periodId, setPeriodId] = useState(null);
  const [segmentNum, setSegmentNum] = useState(1);

  useEffect(() => {
    http.get('/api/org/ledgers').then(setLedgers);
  }, []);

  const loadPeriods = async lid => {
    setPeriodId(null);
    if (!lid) {
      setPeriods([]);
      return;
    }
    setPeriods(await http.get(`/api/org/ledgers/${lid}/periods`));
  };

  const run = async () => {
    setLoading(true);
    try {
      setNodes(await http.get('/api/gl/balances/rollup', { params: { ledgerId, periodId, segmentNum } }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Failed', detail: errorText(e) });
    } finally {
      setLoading(false);
    }
  };

  return (
    <>
      <PageHeader title="Segment Rollup" />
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
        <UiSelect
          options={periods}
          optionLabel="name"
          optionValue="id"
          value={periodId}
          onChange={setPeriodId}
          placeholder="Period"
          ariaLabel="Period"
        />
        <UiNumber
          value={segmentNum}
          onChange={setSegmentNum}
          min={1}
          useGrouping={false}
          placeholder="Segment #"
          ariaLabel="Segment number"
        />
        <UiButton
          label="Run"
          icon="play"
          onClick={run}
          disabled={!ledgerId || !periodId || !segmentNum}
          loading={loading}
        />
      </section>
      {nodes && (
        <UiTableWrap>
          <table className="ui-table">
            <thead>
              <tr>
                <th>Value</th>
                <th>Description</th>
                <th className="num">Opening</th>
                <th className="num">Period Dr</th>
                <th className="num">Period Cr</th>
                <th className="num">Ending</th>
              </tr>
            </thead>
            <tbody>
              {nodes.length === 0 ? (
                <tr>
                  <td colSpan={6}>
                    <EmptyState title="No activity" message="No activity for this segment and period." />
                  </td>
                </tr>
              ) : (
                nodes.map(n => (
                  <tr key={n.valueId} style={n.isSummary ? { fontWeight: 600 } : undefined}>
                    <td style={{ paddingLeft: `${0.5 + n.level * 1.25}rem` }}>{n.value}</td>
                    <td>{n.description}</td>
                    <td className="num">{fmtNumber(n.opening, '1.2-2')}</td>
                    <td className="num">{fmtNumber(n.periodDr, '1.2-2')}</td>
                    <td className="num">{fmtNumber(n.periodCr, '1.2-2')}</td>
                    <td className="num">{fmtNumber(n.ending, '1.2-2')}</td>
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
