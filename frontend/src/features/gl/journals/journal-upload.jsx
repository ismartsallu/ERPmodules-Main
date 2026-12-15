import { useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { HttpError, http } from '@/lib/api-client';
import { PageHeader, UiButton, UiTableWrap } from '@/components/ui';

/** Upload an .xlsx of journal lines; any bad row rejects the whole file and is listed below. */
export function JournalUpload() {
  const fileRef = useRef(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [errors, setErrors] = useState([]);
  const [created, setCreated] = useState([]);

  const upload = async () => {
    const input = fileRef.current;
    const file = input?.files?.[0];
    if (!file) return;
    const body = new FormData();
    body.append('file', file);
    setMessage('');
    setErrors([]);
    setCreated([]);
    setBusy(true);
    try {
      const r = await http.post('/api/gl/journals/upload', body);
      setCreated(r.created);
      input.value = '';
    } catch (e) {
      const list = e instanceof HttpError ? e.error?.errors : null;
      if (Array.isArray(list)) {
        setErrors(list);
        setMessage(e instanceof HttpError ? (e.error?.title ?? '') : '');
      } else {
        setMessage(errorText(e));
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Upload journals" />
      <p>
        First row must be the headers: Ledger, Date, Category, Currency, Account code, Debit, Credit, Description. Rows with the same Ledger, Date and Category form one journal (created as Draft).
      </p>
      <div className="toolbar">
        <input ref={fileRef} type="file" accept=".xlsx" aria-label="Journal spreadsheet" />
        <UiButton label="Upload" icon="upload" loading={busy} onClick={upload} />
      </div>
      {message && (
        <p className="error" role="alert">
          {message}
        </p>
      )}
      {errors.length > 0 && (
        <UiTableWrap>
          <table className="ui-table">
            <thead>
              <tr>
                <th>Row</th>
                <th>Error</th>
              </tr>
            </thead>
            <tbody>
              {errors.map((e, idx) => (
                <tr key={idx}>
                  <td>{e.row || ''}</td>
                  <td>{e.message}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </UiTableWrap>
      )}
      {created.length > 0 && (
        <>
          <p>Created {created.length} draft journal(s):</p>
          <ul>
            {created.map(c => (
              <li key={c.id}>
                <Link to={`/gl/journals/${c.id}`}>{c.number}</Link>
              </li>
            ))}
          </ul>
        </>
      )}
    </>
  );
}
