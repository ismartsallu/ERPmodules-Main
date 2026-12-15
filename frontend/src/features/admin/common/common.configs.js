const operatingUnit = { url: '/api/org/operating-units', label: 'name', value: 'id' };

export const SEQUENCES_PAGE = {
  title: 'Document Sequences',
  endpoint: '/api/common/sequences',
  managePerm: 'COMMON.MANAGE',
  fields: [
    { key: 'documentType', label: 'Document type', required: true, enum: true },
    { key: 'operatingUnitId', label: 'Operating unit (blank = all units)', type: 'select', options: operatingUnit },
    { key: 'fiscalYear', label: 'Fiscal year (blank = never reset)', type: 'number' },
    { key: 'prefix', label: 'Prefix', required: true },
    { key: 'nextNumber', label: 'Next number', type: 'number', required: true, default: 1 },
    { key: 'padding', label: 'Digits', type: 'number', default: 6 },
    { key: 'isGapless', label: 'Gapless', type: 'checkbox', default: true },
  ],
};
