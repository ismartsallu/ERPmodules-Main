import { MasterData } from '@/components/erp/master-data';

const BANKS = {
  title: 'Banks',
  endpoint: '/api/cm/banks',
  managePerm: 'CM.MANAGE',
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'nameAr', label: 'Name (Arabic)' },
    { key: 'swiftCode', label: 'SWIFT / BIC' },
    { key: 'countryCode', label: 'Country code (2 letters)', required: true, default: 'SA' },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};

/** Banks are plain master data: list, search and a create/edit dialog come from the shared MasterData page. */
export function Banks() {
  return <MasterData config={BANKS} />;
}
