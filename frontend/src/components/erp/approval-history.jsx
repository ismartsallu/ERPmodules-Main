import { useEffect, useState } from 'react';
import { http } from '@/lib/api-client';
import { UiTag, formatDateTime, humanize } from '@/components/ui';

/** Approval runs of one document, newest first: who still has to approve (pending) and who already acted. */
export function ApprovalHistory({ documentType, documentId, version = 0 }) {
  const [runs, setRuns] = useState([]);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let active = true;
    http
      .get('/api/workflow/history', { params: { documentType, documentId } })
      .then(r => {
        if (!active) return;
        setRuns(r);
        setFailed(false);
      })
      .catch(() => {
        if (!active) return;
        setRuns([]);
        setFailed(true);
      });
    return () => {
      active = false;
    };
  }, [documentType, documentId, version]);

  const waiting = r => r.steps.filter(s => s.status === 'Pending').map(s => s.approverName).join(', ') || '–';
  const sev = s => (s === 'Approved' ? 'success' : s === 'Pending' ? 'warn' : s === 'Rejected' ? 'danger' : 'secondary');

  if (!runs.length) {
    return <p className="text-muted">{failed ? 'Approval history is not available to you.' : 'Not submitted for approval yet.'}</p>;
  }

  return (
    <>
      {runs.map(r => (
        <div key={r.id} className="mb-4">
          <p className="mb-1">
            <UiTag severity={sev(r.status)} value={r.status} /> submitted by {r.submittedBy} · {formatDateTime(r.createdAt)}
          </p>
          {r.status === 'Pending' && (
            <p className="mt-0 mb-2 text-[13px]">
              Waiting for: <strong>{waiting(r)}</strong>
            </p>
          )}
          <div className="ui-table-wrap">
            <table className="ui-table">
              <thead>
                <tr>
                  <th className="num">#</th>
                  <th>Approver</th>
                  <th>Status</th>
                  <th>Acted</th>
                  <th>Comment</th>
                </tr>
              </thead>
              <tbody>
                {r.steps.map(s => (
                  <tr key={s.id}>
                    <td className="num">{s.seq}</td>
                    <td>{s.approverName}</td>
                    <td>{humanize(s.status)}</td>
                    <td>{formatDateTime(s.actedAt)}</td>
                    <td>{s.comment ?? ''}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      ))}
    </>
  );
}
