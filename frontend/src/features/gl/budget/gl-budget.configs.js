export const CONTROLS = {
  title: 'Budget Controls',
  endpoint: '/api/gl/budgets/controls',
  managePerm: 'GL.BUDGET_MANAGE',
  fields: [
    { key: 'ledgerId', label: 'Ledger', type: 'select', required: true, readonlyOnEdit: true, options: { url: '/api/org/ledgers', label: 'name', value: 'id' } },
    { key: 'budgetVersionId', label: 'Budget version', type: 'select', required: true, options: { url: '/api/gl/budgets/versions', label: 'name', value: 'id' } },
    { key: 'codePrefix', label: 'Account prefix' },
    { key: 'codeCombinationId', label: 'Account id', type: 'number' },
    { key: 'costCenterValue', label: 'Cost-centre value' },
    { key: 'controlType', label: 'Control', type: 'select', required: true, default: 'Absolute', options: [{ label: 'Absolute', value: 'Absolute' }, { label: 'Advisory', value: 'Advisory' }] },
    { key: 'timeBasis', label: 'Time basis', type: 'select', required: true, default: 'Period', options: [{ label: 'Period', value: 'Period' }, { label: 'Year to date', value: 'YearToDate' }, { label: 'Annual', value: 'Annual' }] },
  ],
};
