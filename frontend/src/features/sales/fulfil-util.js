import { blobErrorText, saveBlob } from '@/features/payables/payments/pay-util';
import { http } from '@/lib/api-client';

export const deliverySeverity = s => (s === 'Shipped' ? 'success' : s === 'Cancelled' ? 'danger' : s === 'Picked' ? 'info' : 'warn');

/** Downloads the delivery note or pick slip PDF. Returns an error text, or '' when saved. */
export async function downloadDeliveryDoc(id, kind, number) {
  try {
    saveBlob(await http.get(`/api/om/deliveries/${id}/${kind}.pdf`, { responseType: 'blob' }), `${number}-${kind}.pdf`);
    return '';
  } catch (e) {
    return blobErrorText(e);
  }
}
