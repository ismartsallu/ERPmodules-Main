import { useEffect, useState } from 'react';
import { http } from '@/lib/api-client';
import { GlAccount } from '@/components/erp/gl-account';
import { UiNumber } from '@/components/ui';

/**
 * GL account field for an operating unit: searches the chart of the unit's ledger, and the segment finder starts from
 * defaultId when given or else the unit's default account.
 */
export function ApAccountPicker({
  value = null,
  onChange,
  ouId = null,
  code = null, // eslint-disable-line no-unused-vars
  ariaLabel = 'GL account',
  inputId = '',
  defaultId = null,
}) {
  const [coaId, setCoaId] = useState(null);
  const [ouAccount, setOuAccount] = useState(null);

  useEffect(() => {
    setCoaId(null);
    setOuAccount(null);
    if (!ouId) return undefined;
    let active = true;
    http
      .get(`/api/org/operating-units/${ouId}/account-defaults`)
      .then(d => {
        if (!active || !d) return;
        setCoaId(d.coaId);
        setOuAccount(d.accountId);
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [ouId]);

  return (
    <div className="block min-w-[11rem]">
      {coaId ? (
        <GlAccount
          value={value}
          onChange={onChange}
          coaId={coaId}
          defaultId={defaultId ?? ouAccount}
          ariaLabel={ariaLabel}
          inputId={inputId}
        />
      ) : (
        <UiNumber
          value={value}
          onChange={onChange}
          min={1}
          maxFractionDigits={0}
          useGrouping={false}
          placeholder="GL account id"
          inputId={inputId}
          ariaLabel={ariaLabel}
        />
      )}
    </div>
  );
}
