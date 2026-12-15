/** Order types are plain master data: the shared master-data page drives list and dialog. */
export const ORDER_TYPES_PAGE = {
  title: 'Order Types',
  endpoint: '/api/om/order-types',
  managePerm: 'OM.SETUP',
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    {
      key: 'category',
      label: 'Category',
      type: 'select',
      options: [
        { label: 'Order', value: 'Order' },
        { label: 'Return', value: 'Return' },
      ],
      required: true,
      default: 'Order',
      readonlyOnEdit: true,
    },
    { key: 'defaultWarehouseId', label: 'Default warehouse', type: 'select', options: { url: '/api/inv/orgs', label: 'name', value: 'id' } },
    { key: 'reserveOnBooking', label: 'Reserve stock on booking', type: 'checkbox', default: true },
    { key: 'creditCheck', label: 'Credit check on booking', type: 'checkbox', default: true },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};
