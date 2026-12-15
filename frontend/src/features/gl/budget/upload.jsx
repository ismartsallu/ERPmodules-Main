import { useEffect, useRef, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiSelect, useToast } from '@/components/ui';

/** Excel upload (Account code, Period name, Amount). The file is applied completely or not at all. */
export function BudgetUpload() {
  const toast = useToast();
  const fileRef = useRef(null);

  const [ledgers, setLedgers] = useState([]);
  const [versions, setVersions] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [ledgerId, setLedgerId] = useState(null);
  const [version, setVersion] = useState(null);

  useEffect(() => {
    http.get('/api/org/ledgers').then(setLedgers).catch(() => {});
  }, []);

  const loadVersions = async lid => {
    setVersion(null);
    if (!lid) {
      setVersions([]);
      return;
    }
    setVersions(await http.get('/api/gl/budgets/versions', { params: { ledgerId: lid } }));
  };

  const upload = async () => {
    const input = fileRef.current;
    const file = input?.files?.[0];
    if (!file) {
      setError('Choose an .xlsx file.');
      return;
    }
    const body = new FormData();
    body.append('file', file);
    setBusy(true);
    setError('');
    try {
      const r = await http.post(`/api/gl/budgets/${version}/upload`, body);
      input.value = '';
      toast.add({ severity: 'success', summary: 'Uploaded', detail: `${r.saved} cells updated` });
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Budget Upload" />
      <p>
        First sheet, row 1 = headers: <strong>Account code</strong>, <strong>Period name</strong>,{' '}
        <strong>Amount</strong>. Each amount becomes the budget for that account and period.
      </p>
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
          onChange={setVersion}
          placeholder="Select version"
          ariaLabel="Budget version"
        />
        <input ref={fileRef} type="file" accept=".xlsx" aria-label="Excel file" />
        <UiButton label="Upload" icon="upload" disabled={!version} loading={busy} onClick={upload} />
      </section>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
    </>
  );
}
