import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiSelect, fmtNumber, humanize } from '@/components/ui';

/** Funds-available inquiry for one account on a date. */
export function FundsAvailable() {
  const [ledgers, setLedgers] = useState([]);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [ledgerId, setLedgerId] = useState(null);
  const [code, setCode] = useState('');
  const [date, setDate] = useState(() => new Date().toISOString().slice(0, 10));

  useEffect(() => {
    http.get('/api/org/ledgers').then(setLedgers).catch(() => {});
  }, []);

  const check = async () => {
    setError('');
    setResult(null);
    try {
      setResult(
        await http.get('/api/gl/budgets/funds-available', {
          params: { ledgerId, code: code.trim(), date },
        }),
      );
    } catch (e) {
      setError(errorText(e));
    }
  };

  return (
    <>
      <PageHeader title="Funds Available" />
      <section className="toolbar">
        <UiSelect
          options={ledgers}
          optionLabel="name"
          optionValue="id"
          value={ledgerId}
          onChange={setLedgerId}
          placeholder="Select ledger"
          ariaLabel="Ledger"
        />
        <input
          className="ui-input"
          value={code}
          onChange={e => setCode(e.target.value)}
          placeholder="Account code"
          aria-label="Account code"
          onKeyUp={e => {
            if (e.key === 'Enter') check();
          }}
        />
        <input
          className="ui-input"
          type="date"
          value={date}
          onChange={e => setDate(e.target.value)}
          aria-label="Date"
        />
        <UiButton label="Check" icon="search" disabled={!ledgerId || !code} onClick={check} />
      </section>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {result &&
        (!result.controlType ? (
          <p>{result.code} is not budget-controlled.</p>
        ) : (
          <dl className="surface-card grid max-w-lg grid-cols-[10rem_1fr] gap-x-6 gap-y-2 m-0">
            <dt className="text-muted">Account</dt>
            <dd className="m-0">{result.code}</dd>
            <dt className="text-muted">Control</dt>
            <dd className="m-0">
              {humanize(result.controlType)} ({humanize(result.timeBasis)})
            </dd>
            <dt className="text-muted">Budget</dt>
            <dd className="m-0">{fmtNumber(result.budget, '1.2-2')}</dd>
            <dt className="text-muted">Encumbrance</dt>
            <dd className="m-0">{fmtNumber(result.encumbrance, '1.2-2')}</dd>
            <dt className="text-muted">Actual</dt>
            <dd className="m-0">{fmtNumber(result.actual, '1.2-2')}</dd>
            <dt className="text-muted">Available</dt>
            <dd className="m-0">
              <strong>{fmtNumber(result.available, '1.2-2')}</strong>
            </dd>
          </dl>
        ))}
    </>
  );
}
