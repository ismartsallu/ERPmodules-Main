import { useEffect, useRef, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiNumber, UiSelect, fmtNumber, useToast } from '@/components/ui';

/** Account rows x period columns. Edits are saved as the difference to what was loaded (each difference is one audited entry). */
export function BudgetEntryGrid() {
  const toast = useToast();
  const originalRef = useRef(new Map());

  const [ledgers, setLedgers] = useState([]);
  const [versions, setVersions] = useState([]);
  const [periods, setPeriods] = useState([]);
  const [rows, setRows] = useState([]);
  const [frozen, setFrozen] = useState(false);
  const [saving, setSaving] = useState(false);
  const [ledgerId, setLedgerId] = useState(null);
  const [version, setVersion] = useState(null);
  const [newCode, setNewCode] = useState('');

  useEffect(() => {
    http.get('/api/org/ledgers').then(setLedgers).catch(() => {});
  }, []);

  const fail = (summary, e) => toast.add({ severity: 'error', summary, detail: errorText(e) });
  const total = r => r.amounts.reduce((a, b) => a + (b ?? 0), 0);

  const loadVersions = async lid => {
    setVersion(null);
    setRows([]);
    if (!lid) {
      setVersions([]);
      return;
    }
    setVersions(await http.get('/api/gl/budgets/versions', { params: { ledgerId: lid } }));
  };

  const load = async (ver = version) => {
    if (!ver) return;
    try {
      const g = await http.get(`/api/gl/budgets/${ver}/grid`);
      setPeriods(g.periods);
      setFrozen(g.version.status === 'Frozen');
      setRows(g.rows);
      originalRef.current = new Map(g.rows.map(r => [r.codeCombinationId, [...r.amounts]]));
    } catch (e) {
      fail('Load failed', e);
    }
  };

  const addRow = async () => {
    const code = newCode.trim();
    if (!code || rows.some(r => r.code === code)) return;
    try {
      const found = (await http.get('/api/gl/budgets/accounts', { params: { ledgerId, q: code } })).find(
        a => a.code === code,
      );
      if (!found) {
        toast.add({ severity: 'warn', summary: 'Account not found or budgeting not allowed' });
        return;
      }
      setRows(r => [...r, { codeCombinationId: found.id, code: found.code, amounts: periods.map(() => 0) }]);
      setNewCode('');
    } catch (e) {
      fail('Lookup failed', e);
    }
  };

  const setAmount = (rowIdx, colIdx, val) => {
    setRows(prev =>
      prev.map((row, ri) =>
        ri === rowIdx ? { ...row, amounts: row.amounts.map((a, aj) => (aj === colIdx ? (val ?? 0) : a)) } : row,
      ),
    );
  };

  const save = async () => {
    const entries = rows
      .flatMap(r =>
        periods.map((p, j) => ({
          codeCombinationId: r.codeCombinationId,
          periodId: p.id,
          amount: (r.amounts[j] ?? 0) - (originalRef.current.get(r.codeCombinationId)?.[j] ?? 0),
          note: 'Grid edit',
        })),
      )
      .filter(e => e.amount !== 0);
    if (!entries.length) {
      toast.add({ severity: 'info', summary: 'No changes' });
      return;
    }
    setSaving(true);
    try {
      await http.post(`/api/gl/budgets/${version}/entries`, { entries });
      toast.add({ severity: 'success', summary: 'Saved' });
      await load(version);
    } catch (e) {
      fail('Save failed', e);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="p-gl-budget-entry-grid">
      <style>{`
        .p-gl-budget-entry-grid .grid .ui-number { width: 104px; min-width: 0; }
        .p-gl-budget-entry-grid .grid .ui-number input { text-align: right; }
      `}</style>
      <PageHeader title="Budget Entry">
        <UiButton label="Save changes" icon="save" onClick={save} disabled={!version || frozen} loading={saving} />
      </PageHeader>
      <section className="toolbar">
        <UiSelect
          options={ledgers}
          optionLabel="name"
          optionValue="id"
          value={ledgerId}
          onChange={v => {
            setLedgerId(v);
            loadVersions(v);
          }}
          placeholder="Select ledger"
          ariaLabel="Ledger"
        />
        <UiSelect
          options={versions}
          optionLabel="name"
          optionValue="id"
          value={version}
          onChange={v => {
            setVersion(v);
            load(v);
          }}
          placeholder="Select version"
          ariaLabel="Budget version"
        />
        {version && !frozen && (
          <>
            <input
              className="ui-input"
              value={newCode}
              onChange={e => setNewCode(e.target.value)}
              placeholder="Account code to add"
              aria-label="Account code to add"
              onKeyUp={e => {
                if (e.key === 'Enter') addRow();
              }}
            />
            <UiButton label="Add account" severity="secondary" onClick={addRow} />
          </>
        )}
      </section>
      {frozen && <p role="status">This version is frozen and cannot be edited.</p>}
      <div className="ui-table-wrap">
        <table className="ui-table grid" aria-label="Budget amounts">
          <thead>
            <tr>
              <th>Account</th>
              {periods.map(p => (
                <th key={p.id}>{p.name}</th>
              ))}
              <th className="num">Total</th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={periods.length + 2}>
                  {version ? 'No budget yet. Add an account.' : 'Select a ledger and version.'}
                </td>
              </tr>
            ) : (
              rows.map((r, i) => (
                <tr key={r.codeCombinationId}>
                  <th scope="row">{r.code}</th>
                  {periods.map((p, j) => (
                    <td key={p.id}>
                      <UiNumber
                        value={r.amounts[j]}
                        onChange={v => setAmount(i, j, v)}
                        maxFractionDigits={2}
                        disabled={frozen}
                        ariaLabel={`${r.code} ${p.name}`}
                      />
                    </td>
                  ))}
                  <td className="num">{fmtNumber(total(r), '1.2-2')}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
