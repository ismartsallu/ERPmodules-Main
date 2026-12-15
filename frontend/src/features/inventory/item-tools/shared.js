import { errorText } from '@/lib/errors';
import { HttpError, http } from '@/lib/api-client';

/** Item picker lookup: the first 20 items whose code or description matches. */
export async function searchItems(q) {
  return (await http.get('/api/inv/items', { params: { q, pageSize: '20' } })).rows;
}

/** Saves a downloaded blob through a temporary link. */
export function saveBlob(blob, fileName) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  link.click();
  URL.revokeObjectURL(url);
}

/** Error text for requests made with responseType 'blob', where the ProblemDetails body arrives as a Blob. */
export async function blobErrorText(e) {
  if (e instanceof HttpError && e.error instanceof Blob) {
    try {
      const problem = JSON.parse(await e.error.text());
      if (problem?.title) return problem.title;
    } catch {
      /* not JSON: fall through */
    }
  }
  return errorText(e);
}

export const TOOL_STYLES = `
  .actions { white-space: nowrap; }
`;
