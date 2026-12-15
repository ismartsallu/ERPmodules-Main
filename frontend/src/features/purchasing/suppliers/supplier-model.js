export const SUPPLIER_TYPES = ['Local', 'Foreign', 'Employee', 'Government', 'OneTime'];
export const SUPPLIER_STATUSES = ['Draft', 'PendingApproval', 'Active', 'Inactive', 'Blacklisted'];

export const statusLabel = s => (s === 'PendingApproval' ? 'Pending approval' : s);

export const statusSeverity = s =>
  s === 'Active' ? 'success' : s === 'PendingApproval' ? 'warn' : s === 'Blacklisted' ? 'danger' : 'secondary';

/** KSA VAT: 15 digits, starting and ending with 3. Same rule as SupplierRules.IsValidKsaVat. */
export const isKsaVat = v => !!v && /^3[0-9]{13}3$/.test(v.trim().toUpperCase());
