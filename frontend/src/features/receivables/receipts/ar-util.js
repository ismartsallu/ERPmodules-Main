import { http } from '@/lib/api-client';

export { loadOus, saveBlob, blobErrorText, today } from '@/features/payables/payments/pay-util';

export const searchCustomers = q => http.get('/api/ar/customer-lookup', { params: { q } });
export const loadReceiptBanks = ouId => http.get('/api/ar/receipt-bank-accounts', { params: { ouId: String(ouId) } });

export const receiptSeverity = s => (s === 'Reversed' ? 'danger' : 'success');
export const adjustmentSeverity = s => (s === 'Approved' ? 'success' : s === 'Rejected' ? 'danger' : 'warn');
export const RECEIPT_METHODS = ['BankTransfer', 'Cheque', 'Cash', 'Card'];
export const r2 = v => Math.round((v + Number.EPSILON) * 100) / 100;
