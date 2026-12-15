import { useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { MasterData } from '@/components/erp/master-data';
import { UiButton, useToast } from '@/components/ui';

const MANAGE = 'PO.SUPPLIER_MANAGE';

const CONFIG = {
  title: 'Payment Terms',
  endpoint: '/api/po/payment-terms',
  key: 'id',
  managePerm: MANAGE,
  fields: [
    { key: 'code', label: 'Code', required: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'dueDays', label: 'Due days', type: 'number', required: true, default: 30 },
    { key: 'discountPercent', label: 'Discount %', type: 'number' },
    { key: 'discountDays', label: 'Discount days', type: 'number' },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};

/** Payment terms: the generic master-data list, plus a seed action for the standard KSA terms. */
export function PaymentTermsPage() {
  const auth = useAuth();
  const toast = useToast();
  const canManage = auth.can(MANAGE);
  const [seeding, setSeeding] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  const seed = async () => {
    setSeeding(true);
    try {
      await http.post('/api/po/payment-terms/seed', {});
      toast.add({ severity: 'success', summary: 'Standard terms added' });
      setReloadKey(k => k + 1);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Seed failed', detail: errorText(e) });
    } finally {
      setSeeding(false);
    }
  };

  return (
    <>
      {canManage && (
        <div className="toolbar">
          <UiButton
            icon="replay"
            label="Seed standard terms"
            severity="secondary"
            outlined
            loading={seeding}
            onClick={seed}
          />
          <span className="hint">
            Adds Immediate, Net 30, 45, 60, 90 and 2/10 Net 30 where they are missing. Existing terms are not changed.
          </span>
        </div>
      )}
      <MasterData config={CONFIG} reloadKey={reloadKey} />
    </>
  );
}
