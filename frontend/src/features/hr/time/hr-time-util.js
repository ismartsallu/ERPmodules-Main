import { http } from '@/lib/api-client';
import { formatDateTime } from '@/components/ui';

export async function loadEmployees() {
  const r = await http.get('/api/hr/employees');
  const rows = Array.isArray(r) ? r : (r.rows ?? r.items ?? []);
  return rows
    .filter((e) => e.isActive !== false)
    .map((e) => ({
      id: e.id,
      employeeNumber: e.employeeNumber,
      fullName: e.fullName,
      label: `${e.employeeNumber} ${e.fullName}`,
    }));
}

export const iso = (d) => d.toISOString().slice(0, 10);

export const monthStart = (d = new Date()) => `${d.toISOString().slice(0, 7)}-01`;

export const monthEnd = (d = new Date()) =>
  new Date(Date.UTC(d.getFullYear(), d.getMonth() + 1, 0)).toISOString().slice(0, 10);

export const hm = (minutes) => {
  if (!minutes) return '–';
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return h ? `${h}h${m ? ` ${m}m` : ''}` : `${m}m`;
};

export const riyadhTime = (isoStr) =>
  isoStr ? new Date(isoStr).toLocaleTimeString('en-GB', { timeZone: 'Asia/Riyadh', hour: '2-digit', minute: '2-digit' }) : '–';

export const riyadhStamp = (isoStr) => formatDateTime(isoStr);

export const statusSeverity = (s) =>
  ({
    Present: 'success',
    Approved: 'success',
    Leave: 'info',
    Submitted: 'warn',
    Pending: 'warn',
    Incomplete: 'warn',
    Absent: 'danger',
    Rejected: 'danger',
    Cancelled: 'secondary',
    Draft: 'secondary',
    Off: 'secondary',
    None: 'secondary',
  }[s] ?? 'secondary');

export const DAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
