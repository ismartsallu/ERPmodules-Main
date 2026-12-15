import { http } from '@/lib/api-client';

/** Every call the employee self-service portal makes, in one place. */
export const selfServiceApi = {
  async profile() {
    const p = await http.get('/api/hr/self/profile');
    return {
      ...p,
      employee: { ...p.employee, departmentName: p.employee.department, supervisorName: p.employee.supervisor },
      tasks: (p.tasks ?? []).map(t => ({ ...t, requiresAcknowledgement: true, status: 'Pending' })),
    };
  },
  acknowledge(taskId) {
    return http.post(`/api/hr/self/tasks/${taskId}/acknowledge`, {});
  },
  balances() {
    return http.get('/api/hr/self/leave/balances');
  },
  async leaveRequests() {
    const rows = await http.get('/api/hr/self/leave/requests');
    return rows.map(r => ({ ...r, leaveType: r.leaveTypeName }));
  },
  requestLeave(r) {
    return http.post('/api/hr/self/leave/requests', r);
  },
  cancelLeave(id) {
    return http.post(`/api/hr/self/leave/requests/${id}/cancel`, {});
  },
  attendance(from, to) {
    return http.get('/api/hr/self/attendance', { params: { from, to } });
  },
  clock(direction) {
    return http.post('/api/hr/self/clock', { direction });
  },
  async payslips() {
    const rows = await http.get('/api/payroll/self/payslips');
    return rows.map(r => ({ ...r, payDate: r.paidOn }));
  },
  payslipPdf(resultId) {
    return http.get(`/api/payroll/payslips/${resultId}/pdf`, { responseType: 'blob' });
  },
};
