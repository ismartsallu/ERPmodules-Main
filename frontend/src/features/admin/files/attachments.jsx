import { useEffect, useRef, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { UiButton, UiCheckbox, UiTableWrap, fmtNumber, useToast } from '@/components/ui';

/** Attachments for a document header (omit lineId) or line. */
export function Attachments({ entityType, entityId, lineId = null }) {
  const toast = useToast();
  const fileRef = useRef(null);

  const [rows, setRows] = useState([]);
  const [busy, setBusy] = useState(false);
  const [description, setDescription] = useState('');
  const [print, setPrint] = useState(false);

  const fail = (summary, e) => toast.add({ severity: 'error', summary, detail: errorText(e) });

  const load = async () => {
    const params = { entityType, entityId: String(entityId) };
    if (lineId != null) params.lineId = String(lineId);
    try {
      setRows(await http.get('/api/files', { params }));
    } catch (e) {
      fail('Load failed', e);
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [entityType, entityId, lineId]);

  const upload = async () => {
    const input = fileRef.current;
    const file = input?.files?.[0];
    if (!file) return;
    const body = new FormData();
    body.append('file', file);
    body.append('entityType', entityType);
    body.append('entityId', String(entityId));
    if (lineId != null) body.append('lineId', String(lineId));
    if (description) body.append('description', description);
    body.append('printWithDocument', String(print));
    setBusy(true);
    try {
      await http.post('/api/files', body);
      input.value = '';
      setDescription('');
      setPrint(false);
      await load();
    } catch (e) {
      fail('Upload failed', e);
    } finally {
      setBusy(false);
    }
  };

  const download = async a => {
    try {
      const blob = await http.get(`/api/files/${a.id}/content`, { responseType: 'blob' });
      const url = URL.createObjectURL(blob);
      const link = Object.assign(document.createElement('a'), { href: url, download: a.fileName });
      link.click();
      URL.revokeObjectURL(url);
    } catch (e) {
      fail('Download failed', e);
    }
  };

  const remove = async a => {
    try {
      await http.delete(`/api/files/${a.id}`);
      await load();
    } catch (e) {
      fail('Delete failed', e);
    }
  };

  return (
    <>
      <UiTableWrap>
        <table className="ui-table">
          <thead>
            <tr>
              <th>File</th>
              <th>Size</th>
              <th>Description</th>
              <th>Print</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={5}>No attachments.</td>
              </tr>
            ) : (
              rows.map(a => (
                <tr key={a.id}>
                  <td>{a.fileName}</td>
                  <td>{fmtNumber(a.sizeBytes / 1024, '1.0-0')} KB</td>
                  <td>{a.description}</td>
                  <td>{a.printWithDocument ? 'Yes' : 'No'}</td>
                  <td className="actions">
                    <UiButton icon="download" text severity="secondary" ariaLabel="Download" onClick={() => download(a)} />
                    <UiButton icon="trash" text severity="danger" ariaLabel="Delete" onClick={() => remove(a)} />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>
      <div className="toolbar mt-3">
        <input
          ref={fileRef}
          className="ui-input"
          type="file"
          aria-label="File to attach"
          accept=".pdf,.doc,.docx,.xls,.xlsx,.csv,.txt,.png,.jpg,.jpeg"
        />
        <input
          className="ui-input"
          type="text"
          value={description}
          onChange={e => setDescription(e.target.value)}
          placeholder="Description"
          aria-label="Description"
          maxLength={500}
        />
        <UiCheckbox inputId="attPrint" binary checked={print} onChange={setPrint} label="Print with document" />
        <UiButton label="Upload" icon="upload" loading={busy} onClick={upload} />
      </div>
    </>
  );
}
