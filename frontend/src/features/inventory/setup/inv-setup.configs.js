const MANAGE = 'INV.SETUP';
const legalEntity = { url: '/api/org/legal-entities', label: 'name', value: 'id' };
const operatingUnit = { url: '/api/org/operating-units', label: 'name', value: 'id' };
const ledger = { url: '/api/org/ledgers', label: 'name', value: 'id' };
const location = { url: '/api/org/locations', label: 'name', value: 'id' };
const invOrg = { url: '/api/inv/orgs', label: 'name', value: 'id' };

export const TRANSFER_TYPES = [
  { label: 'Direct', value: 'Direct' },
  { label: 'In transit', value: 'InTransit' },
];
export const FOB_POINTS = [
  { label: 'Receipt', value: 'Receipt' },
  { label: 'Shipment', value: 'Shipment' },
];
export const PICKING_METHODS = [
  { label: 'FIFO', value: 'Fifo' },
  { label: 'FEFO', value: 'Fefo' },
  { label: 'LIFO', value: 'Lifo' },
];
export const LOCATOR_ORDERS = [
  { label: 'Ascending', value: 'Asc' },
  { label: 'Descending', value: 'Desc' },
];
export const LOT_UNIQUENESS = [
  { label: 'None', value: 'None' },
  { label: 'Across items', value: 'AcrossItems' },
];
export const SUB_INVENTORY_TYPES = ['Storage', 'Receiving', 'Inspection', 'Transit', 'Consigned', 'Return', 'Repair', 'Other'].map(v => ({
  label: v,
  value: v,
}));
export const LOCATOR_CONTROLS = [
  { label: 'None', value: 'None' },
  { label: 'Prespecified', value: 'Prespecified' },
  { label: 'Dynamic', value: 'Dynamic' },
];
export const TXN_ACTIONS = ['Receipt', 'Issue', 'SubInventoryTransfer', 'OrgTransferShip', 'OrgTransferReceive', 'DirectOrgTransfer', 'CostUpdate', 'Adjustment'].map(v => ({
  label: v,
  value: v,
}));
export const SOURCE_TYPES = ['INVENTORY', 'PO', 'SO', 'MOVE_ORDER', 'PHYSICAL'].map(v => ({ label: v, value: v }));

export const INV_ORGS = {
  title: 'Inventory Organisations',
  endpoint: '/api/inv/orgs',
  key: 'id',
  managePerm: MANAGE,
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'legalEntityId', label: 'Legal entity', type: 'select', options: legalEntity, required: true },
    { key: 'operatingUnitId', label: 'Operating unit', type: 'select', options: operatingUnit, required: true },
    { key: 'ledgerId', label: 'Ledger', type: 'select', options: ledger, required: true },
    { key: 'locationId', label: 'Location', type: 'select', options: location, hideInList: true },
    { key: 'isItemMaster', label: 'Item master org', type: 'checkbox', default: false },
    { key: 'costGroup', label: 'Cost group', hideInList: true },
    { key: 'allowNegativeStock', label: 'Allow negative stock', type: 'checkbox', default: false, hideInList: true },
    { key: 'inventoryAccountId', label: 'Inventory account', type: 'account', ledgerKey: 'ledgerId', hideInList: true },
    { key: 'receivingAccountId', label: 'Receiving account', type: 'account', ledgerKey: 'ledgerId', hideInList: true },
    { key: 'cogsAccountId', label: 'COGS account', type: 'account', ledgerKey: 'ledgerId', hideInList: true },
    { key: 'adjustmentAccountId', label: 'Adjustment account', type: 'account', ledgerKey: 'ledgerId', hideInList: true },
    { key: 'inTransitAccountId', label: 'In-transit account', type: 'account', ledgerKey: 'ledgerId', hideInList: true },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};

export const INV_SHIPPING_NETWORKS = {
  title: 'Shipping Network',
  endpoint: '/api/inv/shipping-networks',
  managePerm: MANAGE,
  fields: [
    { key: 'fromOrgId', label: 'From organisation', type: 'select', options: invOrg, required: true },
    { key: 'toOrgId', label: 'To organisation', type: 'select', options: invOrg, required: true },
    { key: 'transferType', label: 'Transfer type', type: 'select', options: TRANSFER_TYPES, required: true, default: 'Direct' },
    { key: 'fob', label: 'FOB point', type: 'select', options: FOB_POINTS, required: true, default: 'Shipment' },
    { key: 'inTransitAccountId', label: 'In-transit account (blank = from-org default)', type: 'account', hideInList: true },
    { key: 'transferChargePercent', label: 'Transfer charge %', type: 'number', default: 0 },
    { key: 'intransitLeadDays', label: 'In-transit lead days', type: 'number', default: 0 },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};

export const INV_TRANSACTION_REASONS = {
  title: 'Transaction Reasons',
  endpoint: '/api/inv/transaction-reasons',
  managePerm: MANAGE,
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};

export const INV_PICKING_RULES = {
  title: 'Picking Rules',
  endpoint: '/api/inv/picking-rules',
  managePerm: MANAGE,
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'method', label: 'Method', type: 'select', options: PICKING_METHODS, required: true, default: 'Fifo' },
    { key: 'locatorOrder', label: 'Locator order', type: 'select', options: LOCATOR_ORDERS, required: true, default: 'Asc' },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};
