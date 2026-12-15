const FIELDS_PAGE = {
  title: 'Custom Fields',
  endpoint: '/api/custom-fields/definitions',
  managePerm: 'FIELDS.MANAGE',
  fields: [
    { key: 'entityType', label: 'Screen (entity type)', required: true, readonlyOnEdit: true },
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'label', label: 'Label', required: true },
    {
      key: 'dataType',
      label: 'Type',
      type: 'select',
      required: true,
      default: 'Text',
      options: ['Text', 'Number', 'Date', 'Boolean', 'List'].map(v => ({ label: v, value: v })),
    },
    { key: 'lookupTypeCode', label: 'Lookup type (for List)', hideInList: true },
    { key: 'required', label: 'Required', type: 'checkbox', default: false },
    { key: 'sortOrder', label: 'Sort order', type: 'number', default: 0 },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};

export const CUSTOM_FIELDS_ROUTES = [
  { path: 'setup/custom-fields', loadComponent: () => import('@/components/erp/master-data').then(m => m.MasterData), data: { config: FIELDS_PAGE } },
];

export const CUSTOM_FIELDS_MENU = {
  label: 'Setup',
  items: [{ label: 'Custom Fields', link: '/setup/custom-fields', perm: 'FIELDS.MANAGE' }],
};
