const MANAGE = 'TAX.MANAGE';
const taxCode = { url: '/api/tax/codes', label: 'code', value: 'id' };
const taxKinds = [
  { label: 'VAT', value: 'Vat' },
  { label: 'Withholding (WHT)', value: 'Wht' },
];
const residencies = [
  { label: 'Resident', value: 'Resident' },
  { label: 'Non-resident', value: 'NonResident' },
];

export const TAX_CODES = {
  title: 'Tax Codes',
  endpoint: '/api/tax/codes',
  managePerm: MANAGE,
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'taxType', label: 'Type', type: 'select', options: taxKinds, required: true, readonlyOnEdit: true, default: 'Vat' },
    { key: 'category', label: 'Category (VAT: Standard, ZeroRated, Exempt, OutOfScope; WHT: service type)', required: true, default: 'Standard' },
    { key: 'recoverablePercent', label: 'Recoverable % (input VAT)', type: 'number', default: 100 },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
    { key: 'inputAccountId', label: 'Input account', type: 'account', hideInList: true },
    { key: 'outputAccountId', label: 'Output account', type: 'account', hideInList: true },
    { key: 'whtPayableAccountId', label: 'WHT payable account', type: 'account', hideInList: true },
  ],
};

export const TAX_RATES = {
  title: 'Tax Rates',
  endpoint: '/api/tax/rates',
  managePerm: MANAGE,
  fields: [
    { key: 'taxCodeId', label: 'Tax code', type: 'select', options: taxCode, required: true, readonlyOnEdit: true },
    { key: 'rate', label: 'Rate %', type: 'number', required: true },
    { key: 'effectiveFrom', label: 'Effective from (YYYY-MM-DD)', required: true },
    { key: 'effectiveTo', label: 'Effective to (YYYY-MM-DD, blank = open)' },
  ],
};

export const WHT_RATES = {
  title: 'WHT Rates',
  endpoint: '/api/tax/wht-rates',
  managePerm: MANAGE,
  fields: [
    { key: 'serviceType', label: 'Service type', required: true },
    { key: 'residency', label: 'Payee residency', type: 'select', options: residencies, required: true, default: 'NonResident' },
    { key: 'rate', label: 'Rate %', type: 'number', required: true },
    { key: 'effectiveFrom', label: 'Effective from (YYYY-MM-DD)', required: true },
    { key: 'effectiveTo', label: 'Effective to (YYYY-MM-DD, blank = open)' },
  ],
};
