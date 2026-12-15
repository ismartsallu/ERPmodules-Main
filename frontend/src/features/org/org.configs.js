const currency = { url: '/api/org/currencies', label: 'code', value: 'code' };
const legalEntity = { url: '/api/org/legal-entities', label: 'name', value: 'id' };
const calendar = { url: '/api/org/calendars', label: 'name', value: 'id' };
const ledger = { url: '/api/org/ledgers', label: 'name', value: 'id' };
const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'].map((label, i) => ({ label, value: i + 1 }));
const MANAGE = 'ORG.MANAGE';

export const ORG_PAGES = {
  currencies: {
    title: 'Currencies',
    endpoint: '/api/org/currencies',
    key: 'code',
    managePerm: MANAGE,
    fields: [
      { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
      { key: 'name', label: 'Name', required: true },
      { key: 'symbol', label: 'Symbol', required: true },
      { key: 'precision', label: 'Precision', type: 'number', default: 2 },
      { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
    ],
  },
  'exchange-rates': {
    title: 'Exchange Rates',
    endpoint: '/api/org/exchange-rates',
    managePerm: MANAGE,
    canEdit: false,
    fields: [
      { key: 'fromCurrency', label: 'From', type: 'select', options: currency, required: true },
      { key: 'toCurrency', label: 'To', type: 'select', options: currency, required: true, default: 'SAR' },
      {
        key: 'rateType',
        label: 'Rate type',
        type: 'select',
        options: [
          { label: 'Corporate', value: 'CORPORATE' },
          { label: 'Spot', value: 'SPOT' },
        ],
        default: 'CORPORATE',
      },
      { key: 'rateDate', label: 'Date (YYYY-MM-DD)', required: true },
      { key: 'rate', label: 'Rate', type: 'number', required: true },
    ],
  },
  'legal-entities': {
    title: 'Legal Entities',
    endpoint: '/api/org/legal-entities',
    managePerm: MANAGE,
    fields: [
      { key: 'code', label: 'Code', required: true },
      { key: 'name', label: 'Name', required: true },
      { key: 'crNumber', label: 'CR number' },
      { key: 'vatNumber', label: 'VAT number' },
      { key: 'functionalCurrency', label: 'Functional currency', type: 'select', options: currency, required: true, default: 'SAR' },
      { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
    ],
  },
  calendars: {
    title: 'Fiscal Calendars',
    endpoint: '/api/org/calendars',
    managePerm: MANAGE,
    fields: [
      { key: 'name', label: 'Name', required: true },
      { key: 'startMonth', label: 'Fiscal year starts', type: 'select', options: months, default: 1 },
    ],
  },
  ledgers: {
    title: 'Ledgers',
    endpoint: '/api/org/ledgers',
    managePerm: MANAGE,
    fields: [
      { key: 'name', label: 'Name', required: true },
      { key: 'legalEntityId', label: 'Legal entity', type: 'select', options: legalEntity, required: true },
      { key: 'currency', label: 'Currency', type: 'select', options: currency, required: true, default: 'SAR' },
      { key: 'calendarId', label: 'Calendar', type: 'select', options: calendar, required: true },
      { key: 'coaId', label: 'Chart of accounts', type: 'select', options: { url: '/api/gl/coas', label: 'name', value: 'id' } },
    ],
  },
  'operating-units': {
    title: 'Operating Units',
    endpoint: '/api/org/operating-units',
    managePerm: MANAGE,
    fields: [
      { key: 'code', label: 'Code', required: true },
      { key: 'name', label: 'Name', required: true },
      { key: 'legalEntityId', label: 'Legal entity', type: 'select', options: legalEntity, required: true },
      { key: 'ledgerId', label: 'Ledger', type: 'select', options: ledger, required: true },
      { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
    ],
  },
  locations: {
    title: 'Locations',
    endpoint: '/api/org/locations',
    managePerm: MANAGE,
    fields: [
      { key: 'code', label: 'Code', required: true },
      { key: 'name', label: 'Name', required: true },
      { key: 'addressLine1', label: 'Address line 1' },
      { key: 'addressLine2', label: 'Address line 2', hideInList: true },
      { key: 'city', label: 'City' },
      { key: 'country', label: 'Country (ISO)', default: 'SA' },
      { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
    ],
  },
};

export const ROLES_PAGE = {
  title: 'Roles',
  endpoint: '/api/platform/roles',
  managePerm: 'MANAGE_USERS',
  fields: [
    { key: 'code', label: 'Code', required: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'description', label: 'Description' },
    { key: 'requiresMfa', label: 'Requires MFA', type: 'checkbox', default: false },
    {
      key: 'permissions',
      label: 'Permissions',
      type: 'multiselect',
      options: { url: '/api/platform/permissions', label: '', value: '' },
      fromRow: r => (r.permissions ?? []).map(p => p.permissionCode),
    },
  ],
};
