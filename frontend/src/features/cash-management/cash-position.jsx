import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { today } from '@/features/inventory/transactions/txn-util';
import { EmptyState, PageHeader, UiSelect, UiTag, fmtNumber, useToast } from '@/components/ui';
import { cashDifferenceSeverity } from './cm-util';

/** Cash position per bank account as of a date: GL balance, unreconciled payments, last statement and its difference to the GL. */
export function CashPositionPage() {
  const toast = useToast();

  const [legalEntities, setLegalEntities] = useState([]);
  const [legalEntityId, setLegalEntityId] = useState(null);
  const [asOf, setAsOf] = useState(() => today());
  const [position, setPosition] = useState(null);
  const [, setLoading] = useState(false);

  useEffect(() => {
    let active = true;
    http
      .get('/api/org/legal-entities')
      .then(les => {
        if (!active) return;
        setLegalEntities(les);
        if (les.length) setLegalEntityId(les[0].id);
      })
      .catch(e => {
        if (active) toast.add({ severity: 'error', summary: 'Could not load legal entities', detail: errorText(e) });
      });
    return () => {
      active = false;
    };
  }, [toast]);

  useEffect(() => {
    if (!legalEntityId || !asOf) {
      setPosition(null);
      return undefined;
    }
    let active = true;
    setLoading(true);
    http
      .get('/api/cm/cash-position', { params: { legalEntityId, asOf } })
      .then(res => {
        if (active) setPosition(res);
      })
      .catch(e => {
        if (active) {
          setPosition(null);
          toast.add({ severity: 'error', summary: 'Could not load cash position', detail: errorText(e) });
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [legalEntityId, asOf, toast]);

  return (
    <div className="p-cm-cash-position">
      <style>{`
        .p-cm-cash-position .cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(18rem, 1fr)); gap: 1rem; }
        .p-cm-cash-position .sub { color: var(--ui-text-muted); font-size: .85rem; margin: .15rem 0 .75rem; }
        .p-cm-cash-position dl { display: grid; grid-template-columns: auto 1fr; gap: .35rem .75rem; margin: 0; font-size: .9rem; }
        .p-cm-cash-position dt { color: var(--ui-text-muted); }
        .p-cm-cash-position dd { margin: 0; text-align: end; font-variant-numeric: tabular-nums; }
        .p-cm-cash-position .diff { margin-top: .75rem; display: flex; justify-content: space-between; align-items: center; gap: .5rem; }
      `}</style>
      <PageHeader title="Cash position" subtitle={`As of ${asOf}`} />

      <div className="toolbar">
        <div className="field min-w-56">
          <label htmlFor="cp-le">Legal entity</label>
          <UiSelect
            inputId="cp-le"
            options={legalEntities}
            optionLabel="name"
            optionValue="id"
            value={legalEntityId}
            onChange={setLegalEntityId}
            ariaLabel="Legal entity"
          />
        </div>
        <div className="field">
          <label htmlFor="cp-asof">As of</label>
          <input id="cp-asof" className="ui-input" type="date" value={asOf} onChange={e => setAsOf(e.target.value)} />
        </div>
      </div>

      {position &&
        (position.accounts.length ? (
          <div className="cards">
            {position.accounts.map(a => (
              <article key={a.bankAccountId} className="surface-card !mb-0" aria-label={a.accountName}>
                <h3 className="card-title mb-0">{a.accountName}</h3>
                <p className="sub">
                  {a.bankName} - {a.currency} - GL {a.cashAccountCode}
                </p>
                <dl>
                  <dt>GL balance</dt>
                  <dd>{fmtNumber(a.glBalance, '1.2-2')}</dd>
                  <dt>Unreconciled payments</dt>
                  <dd>
                    {a.unreconciledPaymentCount} ({fmtNumber(a.unreconciledPaymentAmount, '1.2-2')})
                  </dd>
                  <dt>Last statement</dt>
                  <dd>{a.lastStatementDate ? a.lastStatementDate : 'None'}</dd>
                  <dt>Statement closing</dt>
                  <dd>{a.lastStatementClosing === null ? '-' : fmtNumber(a.lastStatementClosing, '1.2-2')}</dd>
                </dl>
                <div className="diff">
                  <span>Difference to GL</span>
                  <UiTag
                    value={a.difference === null ? 'No statement' : fmtNumber(a.difference, '1.2-2')}
                    severity={cashDifferenceSeverity(a.difference)}
                  />
                </div>
              </article>
            ))}
          </div>
        ) : (
          <EmptyState title="No bank accounts" message="This legal entity has no bank accounts yet." />
        ))}
    </div>
  );
}
