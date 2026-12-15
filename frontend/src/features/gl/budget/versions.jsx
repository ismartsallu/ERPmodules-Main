import { useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiCheckbox, UiDialog, UiNumber, UiSelect, UiTableWrap, UiTag, useToast } from '@/components/ui';

/** Budget versions per ledger: create, make current, freeze. */
export function BudgetVersions() {
  const toast = useToast();
  const auth = useAuth();

  const [ledgers, setLedgers] = useState([]);
  const [rows, setRows] = useState([]);
  const [dialog, setDialog] = useState(false);
  const [error, setError] = useState('');
  const [ledgerId, setLedgerId] = useState(null);
  const [name, setName] = useState('');
  const [year, setYear] = useState(() => new Date().getFullYear());
  const [current, setCurrent] = useState(false);

  useEffect(() => {
    http.get('/api/org/ledgers').then(setLedgers).catch(() => {});
  }, []);

  const load = async (lid = ledgerId) => {
    if (!lid) {
      setRows([]);
      return;
    }
    try {
      setRows(await http.get('/api/gl/budgets/versions', { params: { ledgerId: lid } }));
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Load failed', detail: errorText(e) });
    }
  };

  const open = () => {
    setName('');
    setCurrent(false);
    setError('');
    setDialog(true);
  };

  const save = async () => {
    try {
      await http.post('/api/gl/budgets/versions', {
        ledgerId,
        name,
        fiscalYear: year,
        isCurrent: current,
      });
      setDialog(false);
      await load(ledgerId);
    } catch (e) {
      setError(errorText(e));
    }
  };

  const run = async call => {
    try {
      await call();
      await load(ledgerId);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Failed', detail: errorText(e) });
    }
  };

  const makeCurrent = v =>
    run(() =>
      http.put(`/api/gl/budgets/versions/${v.id}`, {
        ledgerId: v.ledgerId,
        name: v.name,
        fiscalYear: v.fiscalYear,
        isCurrent: true,
      }),
    );

  const freeze = v => run(() => http.post(`/api/gl/budgets/versions/${v.id}/freeze`, {}));

  return (
    <>
      <PageHeader title="Budget Versions">
        {auth.can('GL.BUDGET_MANAGE') && <UiButton icon="plus" label="New" onClick={open} disabled={!ledgerId} />}
      </PageHeader>
      <section className="toolbar">
        <UiSelect
          options={ledgers}
          optionLabel="name"
          optionValue="id"
          value={ledgerId}
          onChange={v => {
            setLedgerId(v);
            load(v);
          }}
          placeholder="Select ledger"
          ariaLabel="Ledger"
        />
      </section>
      <UiTableWrap>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Name</th>
              <th className="num">Fiscal year</th>
              <th>Status</th>
              <th>Current</th>
              <th className="actions"></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={5}>{ledgerId ? 'No budget versions.' : 'Select a ledger.'}</td>
              </tr>
            ) : (
              rows.map(v => (
                <tr key={v.id}>
                  <td>{v.name}</td>
                  <td className="num">{v.fiscalYear}</td>
                  <td>
                    <UiTag value={v.status} severity={v.status === 'Open' ? 'success' : 'secondary'} />
                  </td>
                  <td>{v.isCurrent ? 'Yes' : ''}</td>
                  <td className="actions">
                    {auth.can('GL.BUDGET_MANAGE') && (
                      <>
                        {!v.isCurrent && (
                          <UiButton size="small" label="Make current" text onClick={() => makeCurrent(v)} />
                        )}
                        {v.status === 'Open' && (
                          <UiButton size="small" label="Freeze" severity="warn" text onClick={() => freeze(v)} />
                        )}
                      </>
                    )}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header="New budget version"
        visible={dialog}
        onVisibleChange={setDialog}
        width="min(480px, 95vw)"
        footer={
          <>
            <UiButton label="Cancel" severity="secondary" text onClick={() => setDialog(false)} />
            <UiButton label="Save" onClick={save} />
          </>
        }
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="vn">Name</label>
            <input className="ui-input" id="vn" value={name} onChange={e => setName(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="vy">Fiscal year</label>
            <UiNumber inputId="vy" value={year} onChange={setYear} useGrouping={false} />
          </div>
          <div className="field check">
            <UiCheckbox inputId="vc" checked={current} onChange={setCurrent} binary />
            <label htmlFor="vc">Current version</label>
          </div>
        </div>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </UiDialog>
    </>
  );
}
