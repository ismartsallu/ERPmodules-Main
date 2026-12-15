import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { EmptyState, PageHeader, UiButton, UiCheckbox, UiDialog, UiSelect, UiTableWrap, useToast } from '@/components/ui';
import { JournalLines, emptyLine } from './journal-lines';

const blankForm = () => ({
  id: 0,
  ledgerId: null,
  name: '',
  currency: '',
  categoryCode: null,
  autoReverse: false,
  isActive: true,
});

/** Recurring journal templates; Generate creates a Draft journal for a chosen period (once per period). */
export function Recurring() {
  const toast = useToast();

  const [rows, setRows] = useState([]);
  const [ledgers, setLedgers] = useState([]);
  const [categories, setCategories] = useState([]);
  const [periods, setPeriods] = useState([]);
  const [generated, setGenerated] = useState(null);
  const [editOpen, setEditOpen] = useState(false);
  const [genOpen, setGenOpen] = useState(false);
  const [lines, setLines] = useState([]);
  const [form, setForm] = useState(blankForm);
  const [gen, setGen] = useState({ id: 0, periodId: null, date: '' });

  const coaId = useMemo(() => ledgers.find(l => l.id === form.ledgerId)?.coaId ?? null, [ledgers, form.ledgerId]);

  const fail = (summary, e) => toast.add({ severity: 'error', summary, detail: errorText(e) });
  const ledgerName = id => ledgers.find(l => l.id === id)?.name ?? id;

  const load = async () => {
    setRows(await http.get('/api/gl/recurring'));
  };

  useEffect(() => {
    http.get('/api/org/ledgers').then(setLedgers);
    http.get('/api/gl/journal-categories').then(setCategories).catch(() => {});
    load();
  }, []);

  const edit = async r => {
    setForm(blankForm());
    setLines([emptyLine(), emptyLine()]);
    if (r) {
      const d = await http.get(`/api/gl/recurring/${r.id}`);
      setForm({
        id: d.id,
        ledgerId: d.ledgerId,
        name: d.name,
        currency: d.currency,
        categoryCode: d.categoryCode,
        autoReverse: d.autoReverse,
        isActive: d.isActive,
      });
      setLines(
        d.lines.map(l => ({
          account: { id: l.codeCombinationId, code: l.accountCode },
          dr: l.enteredDr || null,
          cr: l.enteredCr || null,
          description: l.description ?? '',
        })),
      );
    }
    setEditOpen(true);
  };

  const save = async () => {
    const body = {
      ledgerId: form.ledgerId,
      name: form.name,
      currency: form.currency,
      categoryCode: form.categoryCode,
      autoReverse: form.autoReverse,
      isActive: form.isActive,
      lines: lines
        .filter(l => l.account)
        .map(l => ({
          codeCombinationId: l.account.id,
          enteredDr: l.dr ?? 0,
          enteredCr: l.cr ?? 0,
          description: l.description || null,
        })),
    };
    try {
      await (form.id ? http.put(`/api/gl/recurring/${form.id}`, body) : http.post('/api/gl/recurring', body));
      setEditOpen(false);
      await load();
    } catch (e) {
      fail('Not saved', e);
    }
  };

  const openGen = async r => {
    setGen({ id: r.id, periodId: null, date: '' });
    setGenerated(null);
    setPeriods(await http.get(`/api/org/ledgers/${r.ledgerId}/periods`));
    setGenOpen(true);
  };

  const periodPicked = pid => {
    const endDate = periods.find(p => p.id === pid)?.endDate ?? '';
    setGen(prev => ({ ...prev, periodId: pid, date: endDate }));
  };

  const generate = async () => {
    try {
      const j = await http.post(`/api/gl/recurring/${gen.id}/generate`, {
        periodId: gen.periodId,
        date: gen.date,
      });
      setGenerated(j.id);
      await load();
    } catch (e) {
      fail('Not generated', e);
    }
  };

  return (
    <>
      <PageHeader title="Recurring journals">
        <UiButton label="New template" icon="plus" onClick={() => edit(null)} />
      </PageHeader>
      <UiTableWrap>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Name</th>
              <th>Ledger</th>
              <th>Currency</th>
              <th>Schedule</th>
              <th>Active</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={6}>
                  <EmptyState title="No recurring journals" message="Create a template to get started." />
                </td>
              </tr>
            ) : (
              rows.map(r => (
                <tr key={r.id}>
                  <td>{r.name}</td>
                  <td>{ledgerName(r.ledgerId)}</td>
                  <td>{r.currency}</td>
                  <td>{r.schedule}</td>
                  <td>{r.isActive ? 'Yes' : 'No'}</td>
                  <td>
                    <UiButton label="Edit" size="small" text onClick={() => edit(r)} />
                    <UiButton label="Generate" size="small" outlined onClick={() => openGen(r)} />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </UiTableWrap>

      <UiDialog
        header={form.id ? 'Edit template' : 'New template'}
        visible={editOpen}
        onVisibleChange={setEditOpen}
        width="min(900px, 95vw)"
        footer={<UiButton label="Save" icon="save" onClick={save} />}
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="rl">
              Ledger<span className="req">*</span>
            </label>
            <UiSelect
              inputId="rl"
              options={ledgers}
              optionLabel="name"
              optionValue="id"
              value={form.ledgerId}
              onChange={v => {
                const cur = ledgers.find(l => l.id === v)?.currency ?? '';
                setForm(prev => ({ ...prev, ledgerId: v, currency: cur }));
              }}
            />
          </div>
          <div className="field">
            <label htmlFor="rn">
              Name<span className="req">*</span>
            </label>
            <input
              id="rn"
              className="ui-input"
              type="text"
              value={form.name}
              onChange={e => setForm(prev => ({ ...prev, name: e.target.value }))}
              maxLength={150}
            />
          </div>
          <div className="field">
            <label htmlFor="rc">
              Currency<span className="req">*</span>
            </label>
            <input
              id="rc"
              className="ui-input"
              type="text"
              value={form.currency}
              onChange={e => setForm(prev => ({ ...prev, currency: e.target.value }))}
              maxLength={3}
            />
          </div>
          <div className="field">
            <label htmlFor="rcat">Category</label>
            <UiSelect
              inputId="rcat"
              options={categories}
              optionLabel="name"
              optionValue="code"
              value={form.categoryCode}
              onChange={v => setForm(prev => ({ ...prev, categoryCode: v }))}
              showClear
            />
          </div>
          <div className="field check">
            <UiCheckbox
              inputId="rar"
              checked={form.autoReverse}
              onChange={v => setForm(prev => ({ ...prev, autoReverse: v }))}
              binary
            />
            <label htmlFor="rar">Auto-reverse</label>
          </div>
          <div className="field check">
            <UiCheckbox
              inputId="ria"
              checked={form.isActive}
              onChange={v => setForm(prev => ({ ...prev, isActive: v }))}
              binary
            />
            <label htmlFor="ria">Active</label>
          </div>
        </div>
        <h3 className="card-title mt-5">Lines</h3>
        <JournalLines coaId={coaId} lines={lines} onLinesChange={setLines} />
      </UiDialog>

      <UiDialog
        header="Generate journal"
        visible={genOpen}
        onVisibleChange={setGenOpen}
        width="min(480px, 95vw)"
        footer={<UiButton label="Generate" onClick={generate} />}
      >
        <div className="form-grid cols-1">
          <div className="field">
            <label htmlFor="gp">Period</label>
            <UiSelect
              inputId="gp"
              options={periods}
              optionLabel="name"
              optionValue="id"
              value={gen.periodId}
              onChange={periodPicked}
            />
          </div>
          <div className="field">
            <label htmlFor="gd">Date</label>
            <input
              id="gd"
              className="ui-input"
              type="date"
              value={gen.date}
              onChange={e => setGen(prev => ({ ...prev, date: e.target.value }))}
            />
          </div>
        </div>
        {generated && (
          <p>
            Created draft <Link to={`/gl/journals/${generated}`}>journal {generated}</Link>.
          </p>
        )}
      </UiDialog>
    </>
  );
}
