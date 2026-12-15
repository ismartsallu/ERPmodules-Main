import { useState } from 'react';
import { http } from '@/lib/api-client';
import { AccountFinder } from '@/components/erp/account-finder';
import { UiAutocomplete, UiButton, UiNumber, fmtNumber } from '@/components/ui';

export const emptyLine = () => ({ account: null, dr: null, cr: null, description: '' });

/** Editable journal lines (account typeahead + Dr/Cr) with running totals. */
export function JournalLines({ coaId = null, lines = [], onLinesChange, readonly = false }) {
  const [suggestions, setSuggestions] = useState([]);
  const [finderOpen, setFinderOpen] = useState(false);
  const [finderIndex, setFinderIndex] = useState(null);

  const totalDr = lines.reduce((s, l) => s + (l.dr ?? 0), 0);
  const totalCr = lines.reduce((s, l) => s + (l.cr ?? 0), 0);
  const balanced = Math.abs(totalDr - totalCr) < 0.005;

  const patchLine = (idx, patch) => {
    onLinesChange?.(lines.map((l, i) => (i === idx ? { ...l, ...patch } : l)));
  };

  const add = () => onLinesChange?.([...lines, emptyLine()]);
  const remove = idx => onLinesChange?.(lines.filter((_, i) => i !== idx));

  const search = async q => {
    if (!coaId) return;
    try {
      setSuggestions(await http.get('/api/gl/combinations', { params: { coaId, q } }));
    } catch {
      setSuggestions([]);
    }
  };

  return (
    <div className="p-gl-journals-journal-lines">
      <style>{`
        .p-gl-journals-journal-lines .lines { min-width: 720px; }
        .p-gl-journals-journal-lines tr.bad td { color: var(--ui-danger-text); }
        .p-gl-journals-journal-lines .acct { display: flex; align-items: center; gap: 2px; }
        .p-gl-journals-journal-lines .acct .ui-autocomplete { flex: 1; min-width: 0; }
      `}</style>
      <div className="ui-table-wrap mb-3">
        <table className="ui-table lines">
          <thead>
            <tr>
              <th>#</th>
              <th>Account</th>
              <th className="num">Debit</th>
              <th className="num">Credit</th>
              <th>Description</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {lines.map((l, i) => (
              <tr key={i}>
                <td>{i + 1}</td>
                <td>
                  <div className="acct">
                    <UiAutocomplete
                      value={l.account}
                      onChange={v => patchLine(i, { account: v && typeof v === 'object' ? v : null })}
                      suggestions={suggestions}
                      completeMethod={search}
                      optionLabel="code"
                      forceSelection
                      disabled={readonly}
                      placeholder="Account code"
                      ariaLabel={`Account line ${i + 1}`}
                    />
                    {!readonly && (
                      <UiButton
                        icon="search"
                        text
                        severity="secondary"
                        ariaLabel={`Find account by segment, line ${i + 1}`}
                        onClick={() => {
                          setFinderIndex(i);
                          setFinderOpen(true);
                        }}
                      />
                    )}
                  </div>
                </td>
                <td>
                  <UiNumber
                    value={l.dr}
                    onChange={v => patchLine(i, { dr: v })}
                    min={0}
                    minFractionDigits={2}
                    maxFractionDigits={2}
                    disabled={readonly}
                    ariaLabel={`Debit line ${i + 1}`}
                  />
                </td>
                <td>
                  <UiNumber
                    value={l.cr}
                    onChange={v => patchLine(i, { cr: v })}
                    min={0}
                    minFractionDigits={2}
                    maxFractionDigits={2}
                    disabled={readonly}
                    ariaLabel={`Credit line ${i + 1}`}
                  />
                </td>
                <td>
                  <input
                    className="ui-input"
                    type="text"
                    value={l.description}
                    onChange={e => patchLine(i, { description: e.target.value })}
                    disabled={readonly}
                    maxLength={250}
                    aria-label={`Description line ${i + 1}`}
                  />
                </td>
                <td>
                  {!readonly && (
                    <UiButton icon="trash" text severity="danger" ariaLabel="Remove line" onClick={() => remove(i)} />
                  )}
                </td>
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr className={!balanced ? 'bad' : undefined}>
              <td colSpan={2}>
                Totals{' '}
                {!balanced ? (
                  <strong> - out of balance by {fmtNumber(totalDr - totalCr, '1.2-2')}</strong>
                ) : (
                  '(balanced)'
                )}
              </td>
              <td className="num">{fmtNumber(totalDr, '1.2-2')}</td>
              <td className="num">{fmtNumber(totalCr, '1.2-2')}</td>
              <td colSpan={2}></td>
            </tr>
          </tfoot>
        </table>
      </div>
      {!readonly && <UiButton label="Add line" icon="plus" size="small" outlined onClick={add} />}
      <AccountFinder
        visible={finderOpen}
        onVisibleChange={setFinderOpen}
        coaId={coaId}
        initial={finderIndex != null ? (lines[finderIndex]?.account?.code ?? '') : ''}
        onPicked={acc => {
          if (finderIndex != null) patchLine(finderIndex, { account: acc });
        }}
      />
    </div>
  );
}
