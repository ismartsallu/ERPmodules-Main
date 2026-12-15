import { useState } from 'react';
import { cleanup, fireEvent, render, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { authService } from '@/lib/auth';
import { http } from '@/lib/api-client';
import { JournalForm } from '@/features/gl/journals/journal-form';
import { WpsPage } from '@/features/hr/settlement/wps';
import { LotSerial } from '@/features/inventory/transactions/parts';
import { PayrollSetupPage } from '@/features/hr/payroll/payroll-setup';

/** Bugs found by looking at the running app: each test fails on the old code. */
describe('page regressions', () => {
  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
    authService.setMe(null);
  });

  const mockGet = (routes) =>
    vi.spyOn(http, 'get').mockImplementation(async (url) => {
      if (Object.prototype.hasOwnProperty.call(routes, url)) return routes[url];
      return [];
    });

  it('new journal: the account lookup gets the COA of the ledger picked in the header', async () => {
    const spy = mockGet({
      '/api/org/ledgers': [{ id: 7, name: 'Primary', coaId: 3, currency: 'SAR' }],
    });
    const { container } = render(
      <MemoryRouter>
        <JournalForm />
      </MemoryRouter>,
    );

    const ledgerTrigger = container.querySelector('#ledger');
    await waitFor(() => expect(spy).toHaveBeenCalledWith('/api/org/ledgers'));

    const acctInput = container.querySelector('.p-gl-journals-journal-lines input');
    fireEvent.input(acctInput, { target: { value: '1' } });
    fireEvent.change(acctInput, { target: { value: '1' } });
    expect(spy.mock.calls.some(([u]) => u === '/api/gl/combinations')).toBe(false);

    fireEvent.click(ledgerTrigger);
    const opt = await waitFor(() => {
      const items = [...container.querySelectorAll('[role=option]')];
      const found = items.find((el) => el.textContent.includes('Primary'));
      if (!found) throw new Error('Ledger option not rendered yet');
      return found;
    });
    fireEvent.click(opt);

    fireEvent.change(acctInput, { target: { value: '10' } });
    await waitFor(() => {
      expect(spy).toHaveBeenCalledWith('/api/gl/combinations', { params: { coaId: 3, q: '10' } });
    });
  });

  it('payroll setup: the form shows for the only legal entity without touching the dropdown', async () => {
    authService.setMe({
      id: 1,
      email: 'x@demo.local',
      fullName: 'X',
      grants: [{ permissionCode: 'PAY.SETUP', scopeType: 'Global', scopeId: null }],
    });
    mockGet({
      '/api/org/legal-entities': [{ id: 1, name: 'Antara' }],
      '/api/payroll/setup': { standardHoursPerDay: 8 },
    });

    const { container } = render(<PayrollSetupPage />);
    await waitFor(() => expect(container.querySelector('#ps-hours')).not.toBeNull());
  });

  it('WPS: a user without PAY.APPROVE is told who generates the file instead of an empty list', async () => {
    authService.setMe({
      id: 1,
      email: 'x@demo.local',
      fullName: 'X',
      grants: [
        { permissionCode: 'PAY.VIEW', scopeType: 'Global', scopeId: null },
        { permissionCode: 'PAY.RUN', scopeType: 'Global', scopeId: null },
      ],
    });
    const spy = mockGet({});
    const { container } = render(<WpsPage />);

    expect(spy.mock.calls.some(([u]) => u === '/api/payroll/wps/runs')).toBe(false);
    expect(container.textContent).toContain('payroll approvers');
  });

  it('lot entry: typing in a lot number keeps the same input (focus is not lost after each character)', () => {
    function LotHost() {
      const [lots, setLots] = useState([{ lotNumber: '', expiryDate: null, quantity: null }]);
      return <LotSerial needLots lots={lots} onLotsChange={setLots} />;
    }

    const { getByLabelText } = render(<LotHost />);
    const before = getByLabelText('Lot number 1');
    fireEvent.change(before, { target: { value: 'L' } });
    const after = getByLabelText('Lot number 1');
    expect(after.value).toBe('L');
    expect(after).toBe(before);
  });
});
