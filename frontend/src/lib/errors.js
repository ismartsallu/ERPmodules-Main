import { HttpError } from './api-client';

/** Turns an API ProblemDetails / ValidationProblem response into one readable line. */
export function errorText(e) {
  if (!(e instanceof HttpError)) return String(e);
  if (e.status === 403) return 'You do not have permission for this action.';
  const p = e.error;
  if (p?.errors) {
    return Object.entries(p.errors)
      .map(([k, v]) => `${k ? k + ': ' : ''}${v.join(', ')}`)
      .join('; ');
  }
  return p?.title ?? e.message;
}
