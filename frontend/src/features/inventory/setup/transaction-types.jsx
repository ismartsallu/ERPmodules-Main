import { useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { MasterData } from '@/components/erp/master-data';
import { UiButton, useToast } from '@/components/ui';
import { SOURCE_TYPES, TXN_ACTIONS } from './inv-setup.configs';

const TXN_TYPES = {
  title: 'Transaction Types',
  endpoint: '/api/inv/transaction-types',
  managePerm: 'INV.SETUP',
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'action', label: 'Action', type: 'select', options: TXN_ACTIONS, required: true, default: 'Receipt' },
    { key: 'sourceType', label: 'Source', type: 'select', options: SOURCE_TYPES, required: true, default: 'INVENTORY' },
    { key: 'distributionAccountId', label: 'GL account (e.g. move order issue)', type: 'account', hideInList: true },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};

/** Transaction types with a button that seeds the standard system types (idempotent; on system types only the GL account can change). */
export function TransactionTypes() {
  const toast = useToast();
  const auth = useAuth();
  const canSetup = auth.can('INV.SETUP');
  const [seeding, setSeeding] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  const seed = async () => {
    setSeeding(true);
    try {
      const r = await http.post('/api/inv/transaction-types/seed', {});
      toast.add({ severity: 'success', summary: 'System types seeded', detail: `${r.inserted} added` });
      setReloadKey(k => k + 1);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Seed failed', detail: errorText(e) });
    } finally {
      setSeeding(false);
    }
  };

  return (
    <>
      {canSetup && (
        <section className="toolbar" aria-label="Seed">
          <UiButton label="Seed system types" icon="database" severity="secondary" loading={seeding} onClick={seed} />
        </section>
      )}
      <MasterData config={TXN_TYPES} reloadKey={reloadKey} />
    </>
  );
}
