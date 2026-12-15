import { useEffect, useMemo, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { GlAccount } from '@/components/erp/gl-account';
import { PageHeader, UiButton, UiMessage, UiSelect, UiTableWrap, useToast } from '@/components/ui';

/** A tax code's GL accounts per ledger: each ledger has its own chart, so VAT and WHT post to that ledger's accounts. Empty = the tax code's default account. */
export function TaxLedgerAccounts() {
  const toast = useToast();
  const canManage = useAuth().can('TAX.MANAGE');

  const [codes, setCodes] = useState([]);
  const [codeId, setCodeId] = useState(null);
  const [rows, setRows] = useState([]);
  const [saving, setSaving] = useState(null);
  const [error, setError] = useState('');

  const code = useMemo(() => codes.find(c => c.id === codeId) ?? null, [codes, codeId]);

  useEffect(() => {
    http
      .get('/api/tax/codes')
      .then(cs => setCodes(cs.map(c => ({ ...c, label: `${c.code} - ${c.name}` }))))
      .catch(e => setError(errorText(e)));
  }, []);

  const pick = async id => {
    setCodeId(id);
    setRows([]);
    setError('');
    if (!id) return;
    try {
      setRows(await http.get(`/api/tax/codes/${id}/ledger-accounts`));
    } catch (e) {
      setError(errorText(e));
    }
  };

  const patchRow = (ledgerId, patch) => {
    setRows(prev => prev.map(row => (row.ledgerId === ledgerId ? { ...row, ...patch } : row)));
  };

  const save = async r => {
    setSaving(r.ledgerId);
    setError('');
    try {
      await http.put(`/api/tax/codes/${codeId}/ledger-accounts/${r.ledgerId}`, {
        inputAccountId: r.inputAccountId,
        outputAccountId: r.outputAccountId,
        whtPayableAccountId: r.whtPayableAccountId,
      });
      toast.add({ severity: 'success', summary: `${code?.code} accounts saved for ${r.ledgerName}` });
    } catch (e) {
      setError(errorText(e));
    } finally {
      setSaving(null);
    }
  };

  return (
    <>
      <PageHeader title="Tax accounts by ledger" subtitle="The GL accounts each ledger posts a tax code to" />
      <section className="toolbar" aria-label="Tax code">
        <div className="field">
          <label htmlFor="tla-code">Tax code</label>
          <UiSelect
            inputId="tla-code"
            options={codes}
            optionLabel="label"
            optionValue="id"
            value={codeId}
            onChange={pick}
            filter
            placeholder="Select a tax code"
          />
        </div>
      </section>
      <p className="text-muted">
        Leave a field empty to use the account on the tax code itself; that only works for ledgers whose chart of accounts contains it.
      </p>
      {error && <UiMessage severity="error">{error}</UiMessage>}
      {code && (
        <UiTableWrap>
          <table className="ui-table">
            <thead>
              <tr>
                <th>Ledger</th>
                {code.taxType === 'Vat' ? (
                  <>
                    <th>Input VAT account (purchases)</th>
                    <th>Output VAT account (sales)</th>
                  </>
                ) : (
                  <th>WHT payable account</th>
                )}
                <th className="actions"></th>
              </tr>
            </thead>
            <tbody>
              {rows.map(r => (
                <tr key={r.ledgerId}>
                  <td>{r.ledgerName}</td>
                  {code.taxType === 'Vat' ? (
                    <>
                      <td>
                        <GlAccount
                          value={r.inputAccountId}
                          onChange={v => patchRow(r.ledgerId, { inputAccountId: v })}
                          coaId={r.coaId}
                          ariaLabel={`Input VAT account, ${r.ledgerName}`}
                          disabled={!canManage}
                        />
                      </td>
                      <td>
                        <GlAccount
                          value={r.outputAccountId}
                          onChange={v => patchRow(r.ledgerId, { outputAccountId: v })}
                          coaId={r.coaId}
                          ariaLabel={`Output VAT account, ${r.ledgerName}`}
                          disabled={!canManage}
                        />
                      </td>
                    </>
                  ) : (
                    <td>
                      <GlAccount
                        value={r.whtPayableAccountId}
                        onChange={v => patchRow(r.ledgerId, { whtPayableAccountId: v })}
                        coaId={r.coaId}
                        ariaLabel={`WHT payable account, ${r.ledgerName}`}
                        disabled={!canManage}
                      />
                    </td>
                  )}
                  <td className="actions">
                    {canManage && (
                      <UiButton
                        label="Save"
                        size="small"
                        outlined
                        loading={saving === r.ledgerId}
                        onClick={() => save(r)}
                      />
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </UiTableWrap>
      )}
    </>
  );
}
