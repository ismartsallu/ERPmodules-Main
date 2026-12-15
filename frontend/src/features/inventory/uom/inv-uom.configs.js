const MANAGE = 'INV.SETUP';
const uomClass = { url: '/api/inv/uom-classes', label: 'name', value: 'id' };
const uom = { url: '/api/inv/uoms', label: 'code', value: 'id' };

export const UOM_CLASSES = {
  title: 'UOM Classes',
  endpoint: '/api/inv/uom-classes',
  managePerm: MANAGE,
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'baseUomCode', label: 'Base UOM code', required: true, readonlyOnEdit: true },
    { key: 'baseUomName', label: 'Base UOM name (new class only)', readonlyOnEdit: true, hideInList: true },
  ],
};

export const UOMS = {
  title: 'Units of Measure',
  endpoint: '/api/inv/uoms',
  managePerm: MANAGE,
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'classId', label: 'Class', type: 'select', options: uomClass, required: true, readonlyOnEdit: true },
    { key: 'rateToBase', label: 'Rate to base', type: 'number', required: true, default: 1 },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};

export const UOM_CONVERSIONS = {
  title: 'UOM Conversions',
  endpoint: '/api/inv/uom-conversions',
  managePerm: MANAGE,
  fields: [
    { key: 'fromUomId', label: 'From UOM', type: 'select', options: uom, required: true },
    { key: 'toUomId', label: 'To UOM', type: 'select', options: uom, required: true },
    { key: 'rate', label: 'Rate (1 from = rate to)', type: 'number', required: true },
    { key: 'itemId', label: 'Item ID (blank = all items)', type: 'number' },
  ],
};

export const CATEGORY_SETS = {
  title: 'Category Sets',
  endpoint: '/api/inv/category-sets',
  managePerm: MANAGE,
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'isMandatory', label: 'Mandatory (every item needs a category)', type: 'checkbox', default: false },
  ],
};

export const ITEM_STATUSES = {
  title: 'Item Statuses',
  endpoint: '/api/inv/item-statuses',
  managePerm: MANAGE,
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'purchasable', label: 'Purchasable', type: 'checkbox', default: true },
    { key: 'stockable', label: 'Stockable', type: 'checkbox', default: true },
    { key: 'transactable', label: 'Transactable', type: 'checkbox', default: true },
    { key: 'customerOrderable', label: 'Customer orderable', type: 'checkbox', default: true },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};
