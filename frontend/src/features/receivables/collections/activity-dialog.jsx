import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { UiButton, UiDialog, UiMessage, UiSelect, useToast } from '@/components/ui';
import { ACTIVITY_TYPES } from './coll-util';

/** Quick "Log activity" dialog: call, email, meeting or note, with an optional follow-up date. */
export function ActivityDialog({
  visible = false,
  onVisibleChange,
  customerId = null,
  customerName = '',
  transactionId = null,
  onSaved,
}) {
  const toast = useToast();
  const [type, setType] = useState('Call');
  const [notes, setNotes] = useState('');
  const [contact, setContact] = useState('');
  const [outcome, setOutcome] = useState('');
  const [followUp, setFollowUp] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (visible) {
      setType('Call');
      setNotes('');
      setContact('');
      setOutcome('');
      setFollowUp('');
      setError('');
    }
  }, [visible]);

  const save = async () => {
    if (!notes.trim()) {
      setError('Enter the notes.');
      return;
    }
    setBusy(true);
    try {
      await http.post('/api/ar/collections/activities', {
        customerId,
        transactionId,
        type,
        notes,
        contactName: contact || null,
        outcome: outcome || null,
        followUpDate: followUp || null,
      });
      toast.add({ severity: 'success', summary: 'Activity logged' });
      onVisibleChange?.(false);
      onSaved?.();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <UiDialog
      header={`Log activity: ${customerName}`}
      visible={visible}
      onVisibleChange={onVisibleChange}
      width="min(34rem, 95vw)"
      footer={
        <>
          <UiButton label="Cancel" severity="secondary" text onClick={() => onVisibleChange?.(false)} />
          <UiButton label="Save" loading={busy} onClick={save} />
        </>
      }
    >
      <div className="form-grid cols-2">
        <div className="field">
          <label htmlFor="ac-type">Type</label>
          <UiSelect inputId="ac-type" options={ACTIVITY_TYPES} value={type} onChange={setType} ariaLabel="Activity type" />
        </div>
        <div className="field">
          <label htmlFor="ac-fu">Follow-up date</label>
          <input id="ac-fu" className="ui-input" type="date" value={followUp} onChange={e => setFollowUp(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="ac-contact">Contact</label>
          <input id="ac-contact" className="ui-input" value={contact} onChange={e => setContact(e.target.value)} maxLength={150} />
        </div>
        <div className="field">
          <label htmlFor="ac-out">Outcome</label>
          <input
            id="ac-out"
            className="ui-input"
            value={outcome}
            onChange={e => setOutcome(e.target.value)}
            maxLength={300}
            placeholder="Promise to pay, dispute, no answer"
          />
        </div>
        <div className="field span-all">
          <label htmlFor="ac-notes">
            Notes<span className="req">*</span>
          </label>
          <textarea
            id="ac-notes"
            className="ui-input"
            rows={4}
            value={notes}
            onChange={e => setNotes(e.target.value)}
            maxLength={4000}
          />
        </div>
      </div>
      {error && <UiMessage severity="error">{error}</UiMessage>}
    </UiDialog>
  );
}
