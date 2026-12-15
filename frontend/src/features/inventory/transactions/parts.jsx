import { forwardRef, useEffect, useImperativeHandle, useMemo, useState } from 'react';
import { http } from '@/lib/api-client';
import { GlAccount } from '@/components/erp/gl-account';
import { UiAutocomplete, UiButton, UiChips, UiDialog, UiIcon, UiNumber, UiSelect } from '@/components/ui';
import { useInvContext } from './inv-context';
import { lotTotal } from './txn-util';

/** Org selector shared by every inventory-transaction page (selection is remembered by InvContext). */
export function OrgBar() {
  const ctx = useInvContext();
  return (
    <div className="toolbar">
      <div className="field">
        <label htmlFor="inv-org">Inventory org</label>
        <UiSelect
          inputId="inv-org"
          options={ctx.orgs}
          optionLabel="name"
          optionValue="id"
          value={ctx.orgId}
          onChange={v => ctx.select(v)}
          placeholder="Select organisation"
          ariaLabel="Inventory organisation"
          style={{ width: '20rem', maxWidth: '100%' }}
        />
      </div>
    </div>
  );
}

/** Item autocomplete (code / description), optionally limited to items assigned to an org. */
export function ItemPicker({
  value = null,
  onChange,
  orgId = null,
  placeholder = 'Search item code or description',
  ariaLabel = 'Item',
  inputId = '',
}) {
  const [found, setFound] = useState([]);

  const changed = v => onChange?.(v && typeof v === 'object' ? v : null);

  const search = async q => {
    const params = { q, pageSize: '15' };
    if (orgId) params.orgId = String(orgId);
    try {
      const r = await http.get('/api/inv/items', { params });
      setFound(r.rows.map(x => ({ ...x, label: `${x.code} - ${x.description}` })));
    } catch {
      setFound([]);
    }
  };

  return (
    <div className="block min-w-[14rem]">
      <UiAutocomplete
        value={value}
        onChange={changed}
        suggestions={found}
        optionLabel="label"
        forceSelection
        completeMethod={search}
        placeholder={placeholder}
        ariaLabel={ariaLabel}
        inputId={inputId}
      />
    </div>
  );
}

/** GL account field for an inventory org: searches the chart of the org's ledger. */
export function AccountPicker({ value = null, onChange, orgId = null, ariaLabel = 'GL account', inputId = '' }) {
  const ctx = useInvContext();
  const [coaId, setCoaId] = useState(null);
  const [orgAccount, setOrgAccount] = useState(null);

  useEffect(() => {
    setCoaId(null);
    onChange?.(null);
    setOrgAccount(null);
    if (!orgId) return undefined;
    let active = true;
    ctx.coaId(orgId).then(c => {
      if (active) setCoaId(c);
    });
    http
      .get(`/api/inv/orgs/${orgId}`)
      .then(r => {
        if (active) setOrgAccount(r.inventoryAccountId ?? r.adjustmentAccountId);
      })
      .catch(() => {});
    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [orgId]);

  return coaId ? (
    <GlAccount
      value={value}
      onChange={onChange}
      coaId={coaId}
      defaultId={orgAccount}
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
      placeholder="GL account (combination id)"
      inputId={inputId}
      ariaLabel="GL account (combination id)"
    />
  );
}

/** Sub-inventory + locator selectors for one org (locator only appears when the sub-inventory has locators). */
export const SubLoc = forwardRef(function SubLoc(
  {
    orgId = null,
    sub = null,
    onSubChange,
    loc = null,
    onLocChange,
    subLabel = 'Sub-inventory',
    locLabel = 'Locator',
    showLoc = true,
    clearable = false,
    disabled = false,
    subLocked = false,
    onLocRequiredChange,
  },
  ref,
) {
  const ctx = useInvContext();
  const [subs, setSubs] = useState([]);
  const [locs, setLocs] = useState([]);

  useEffect(() => {
    setSubs([]);
    if (!orgId) return undefined;
    let active = true;
    ctx
      .subInventories(orgId)
      .then(l => {
        if (active) setSubs(l.filter(s => s.isActive));
      })
      .catch(() => {});
    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [orgId]);

  useEffect(() => {
    setLocs([]);
    if (!sub || !showLoc) return undefined;
    let active = true;
    ctx
      .locators(sub)
      .then(l => {
        if (active) setLocs(l.filter(x => x.isActive));
      })
      .catch(() => {});
    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [sub, showLoc]);

  const locRequired = useMemo(
    () => locs.length > 0 && (subs.find(s => s.id === sub)?.locatorControl ?? 'None') !== 'None',
    [locs.length, subs, sub],
  );

  useEffect(() => {
    onLocRequiredChange?.(locRequired);
  }, [locRequired, onLocRequiredChange]);

  useImperativeHandle(ref, () => ({ locRequired: () => locRequired }), [locRequired]);

  const setSub = v => {
    onSubChange?.(v);
    onLocChange?.(null);
  };

  return (
    <div className="flex gap-2 flex-wrap [&>*]:flex-[1_1_8rem] [&>*]:min-w-0">
      <UiSelect
        options={subs}
        optionLabel="code"
        optionValue="id"
        value={sub}
        onChange={setSub}
        showClear={clearable}
        filter
        placeholder={subLabel}
        ariaLabel={subLabel}
        disabled={disabled || subLocked}
      />
      {showLoc && locs.length > 0 && (
        <UiSelect
          options={locs}
          optionLabel="code"
          optionValue="id"
          value={loc}
          onChange={onLocChange}
          showClear={clearable}
          filter
          placeholder={locLabel}
          ariaLabel={locLabel}
          disabled={disabled}
        />
      )}
    </div>
  );
});

/** Lots grid and/or serial chips for lot- / serial-controlled items. */
export function LotSerial({
  lots = [],
  onLotsChange,
  serials = [],
  onSerialsChange,
  needLots = false,
  needSerials = false,
  qty = null,
  expiry = true,
}) {
  const total = useMemo(() => lotTotal(lots), [lots]);

  const add = () => onLotsChange?.([...lots, { lotNumber: '', expiryDate: null, quantity: null }]);
  const remove = i => onLotsChange?.(lots.filter((_, n) => n !== i));
  const patch = (i, p) => onLotsChange?.(lots.map((x, n) => (n === i ? { ...x, ...p } : x)));

  return (
    <>
      {needLots && (
        <div className="field">
          <span className="label">Lots</span>
          <div className="ui-table-wrap">
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Lot number</th>
                  {expiry && <th>Expiry</th>}
                  <th className="num">Quantity</th>
                  <th className="actions"></th>
                </tr>
              </thead>
              <tbody>
                {lots.map((l, i) => (
                  <tr key={i}>
                    <td>
                      <input
                        className="ui-input"
                        value={l.lotNumber}
                        onChange={e => patch(i, { lotNumber: e.target.value })}
                        aria-label={`Lot number ${i + 1}`}
                        maxLength={80}
                      />
                    </td>
                    {expiry && (
                      <td>
                        <input
                          className="ui-input"
                          type="date"
                          value={l.expiryDate ?? ''}
                          onChange={e => patch(i, { expiryDate: e.target.value || null })}
                          aria-label={`Lot expiry ${i + 1}`}
                        />
                      </td>
                    )}
                    <td className="num">
                      <UiNumber
                        value={l.quantity}
                        onChange={v => patch(i, { quantity: v })}
                        min={0}
                        maxFractionDigits={4}
                        ariaLabel="Lot quantity"
                      />
                    </td>
                    <td className="actions">
                      <UiButton icon="trash" text severity="danger" ariaLabel="Remove lot" onClick={() => remove(i)} />
                    </td>
                  </tr>
                ))}
              </tbody>
              <tfoot>
                <tr>
                  <td colSpan={expiry ? 2 : 1} style={{ fontWeight: 600 }}>
                    <UiButton icon="plus" label="Add lot" size="small" outlined onClick={add} />
                  </td>
                  <td
                    className="num"
                    style={{
                      fontWeight: 600,
                      color: qty !== null && total !== qty ? 'var(--ui-danger-text)' : undefined,
                    }}
                  >
                    {total} / {qty ?? 0}
                  </td>
                  <td></td>
                </tr>
              </tfoot>
            </table>
          </div>
        </div>
      )}
      {needSerials && (
        <div className="field">
          <label htmlFor="serials">
            Serial numbers ({serials.length} of {qty ?? 0})
          </label>
          <UiChips
            inputId="serials"
            value={serials}
            onChange={v => onSerialsChange?.(v ?? [])}
            placeholder="Type a serial and press Enter"
            ariaLabel="Serial numbers"
          />
        </div>
      )}
    </>
  );
}

/** Small confirmation dialog: header, message, confirm button. */
export function ConfirmDialog({
  visible = false,
  onVisibleChange,
  header = 'Confirm',
  message = '',
  confirmLabel = 'Confirm',
  severity = 'primary',
  busy = false,
  onConfirmed,
}) {
  return (
    <UiDialog
      header={header}
      visible={visible}
      onVisibleChange={onVisibleChange}
      width="min(440px, 95vw)"
      footer={
        <>
          <UiButton label="Cancel" severity="secondary" text onClick={() => onVisibleChange?.(false)} />
          <UiButton label={confirmLabel} severity={severity} loading={busy} onClick={onConfirmed} />
        </>
      }
    >
      <p className="flex gap-2 m-0 items-start">
        <UiIcon name="exclamation-circle" /> <span>{message}</span>
      </p>
    </UiDialog>
  );
}
