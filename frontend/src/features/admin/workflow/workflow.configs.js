const users = { url: '/api/platform/users/lookup', label: 'fullName', value: 'id' };
const employees = { url: '/api/hr/employees', label: 'fullName', value: 'id' };
const ous = { url: '/api/org/operating-units', label: 'name', value: 'id' };
const docTypes = { url: '/api/workflow/document-types', label: '', value: '' };

export const LIMITS = {
  title: 'Approval Limits',
  endpoint: '/api/workflow/limits',
  managePerm: 'WF.ADMIN',
  fields: [
    { key: 'documentType', label: 'Document type', type: 'select', options: docTypes, required: true, enum: true },
    { key: 'jobTitle', label: 'Job title', required: true },
    { key: 'minAmount', label: 'Min amount', type: 'number', amount: true, required: true, default: 0 },
    { key: 'maxAmount', label: 'Max amount', type: 'number', amount: true, required: true },
  ],
};

export const RULES = {
  title: 'Approval Rules',
  endpoint: '/api/workflow/rules',
  managePerm: 'WF.ADMIN',
  fields: [
    { key: 'documentType', label: 'Document type', type: 'select', options: docTypes, required: true, enum: true },
    { key: 'operatingUnitId', label: 'Operating unit', type: 'select', options: ous },
    { key: 'minAmount', label: 'Min amount', type: 'number', amount: true, required: true, default: 0 },
    { key: 'maxAmount', label: 'Max amount (blank = no limit)', type: 'number', amount: true },
    { key: 'approverUserId', label: 'Extra approver', type: 'select', options: users, required: true },
    { key: 'sequence', label: 'Sequence', type: 'number', default: 1 },
  ],
};
