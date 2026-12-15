import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiCheckbox, UiNumber, UiSelect, fmtNumber, useToast } from '@/components/ui';

/** Previews VAT for one code, date and amount; the KSA seed is started from here too. */
export function TaxCalculator() {
  const toast = useToast();

  const [codes, setCodes] = useState([]);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [seeding, setSeeding] = useState(false);
  const [form, setForm] = useState(() => ({
    taxCode: null,
    date: new Date().toLocaleDateString('en-CA'),
    amount: null,
    inclusive: false,
  }));

  const loadCodes = () => {
    http
      .get('/api/tax/codes')
      .then(rows => setCodes(rows.filter(r => r.isActive && r.taxType === 'Vat')))
      .catch(e => setError(errorText(e)));
  };

  useEffect(() => {
    loadCodes();
  }, []);

  const calculate = async e => {
    e?.preventDefault();
    setError('');
    setResult(null);
    if (!form.taxCode || !form.date || form.amount == null) {
      setError('Tax code, date and amount are required.');
      return;
    }
    setBusy(true);
    try {
      setResult(
        await http.post('/api/tax/calculate', {
          taxCode: form.taxCode,
          date: form.date,
          amount: form.amount,
          inclusive: form.inclusive,
        }),
      );
    } catch (err) {
      setError(errorText(err));
    } finally {
      setBusy(false);
    }
  };

  const seed = async () => {
    setSeeding(true);
    try {
      const r = await http.post('/api/tax/seed-ksa', {});
      toast.add({
        severity: 'success',
        summary: 'KSA defaults seeded',
        detail: `${r.codesCreated} codes, ${r.ratesCreated} VAT rates, ${r.whtRatesCreated} WHT rates created. Confirm rates with the tax adviser.`,
      });
      loadCodes();
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Seed failed', detail: errorText(e) });
    } finally {
      setSeeding(false);
    }
  };

  return (
    <>
      <PageHeader title="Tax Calculator">
        <UiButton icon="download" label="Seed KSA defaults" severity="secondary" loading={seeding} onClick={seed} />
      </PageHeader>
      <form className="surface-card max-w-xl" onSubmit={calculate} aria-label="Tax calculator">
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="tc">
              Tax code<span className="req">*</span>
            </label>
            <UiSelect
              inputId="tc"
              value={form.taxCode}
              onChange={v => setForm(prev => ({ ...prev, taxCode: v }))}
              options={codes}
              optionLabel="code"
              optionValue="code"
              filter
              placeholder="Select"
            />
          </div>
          <div className="field">
            <label htmlFor="td">
              Date<span className="req">*</span>
            </label>
            <input
              className="ui-input"
              id="td"
              name="date"
              type="date"
              value={form.date}
              onChange={e => setForm(prev => ({ ...prev, date: e.target.value }))}
              required
            />
          </div>
          <div className="field">
            <label htmlFor="ta">
              Amount<span className="req">*</span>
            </label>
            <UiNumber
              inputId="ta"
              value={form.amount}
              onChange={v => setForm(prev => ({ ...prev, amount: v }))}
              minFractionDigits={2}
              maxFractionDigits={2}
              useGrouping={false}
            />
          </div>
          <div className="field check">
            <UiCheckbox
              inputId="ti"
              checked={form.inclusive}
              onChange={v => setForm(prev => ({ ...prev, inclusive: v }))}
              binary
            />
            <label htmlFor="ti">Amount includes VAT</label>
          </div>
        </div>
        <div className="form-actions">
          <UiButton type="submit" label="Calculate" loading={busy} />
        </div>
      </form>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {result && (
        <div className="ui-table-wrap mt-4 max-w-sm">
          <table className="ui-table result">
            <tbody>
              <tr>
                <th scope="row">Rate</th>
                <td className="num">{fmtNumber(result.rate, '1.0-4')}%</td>
              </tr>
              <tr>
                <th scope="row">Taxable amount</th>
                <td className="num">{fmtNumber(result.taxable, '1.2-2')}</td>
              </tr>
              <tr>
                <th scope="row">VAT</th>
                <td className="num">{fmtNumber(result.tax, '1.2-2')}</td>
              </tr>
              <tr>
                <th scope="row">Recoverable</th>
                <td className="num">{fmtNumber(result.recoverable, '1.2-2')}</td>
              </tr>
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}
