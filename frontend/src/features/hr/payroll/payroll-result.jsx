import { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { EmptyState, PageHeader, StatCard, UiButton, UiMessage, UiTableWrap, UiTag, fmtNumber, useToast } from '@/components/ui';
import { blobErrorText, resultSeverity, saveBlob } from './payroll-common';

/** One employee's result in a run: every earning and deduction line, and the payslip PDF. */
export function PayrollResultPage() {
  const toast = useToast();
  const { id, resultId } = useParams();
  const [d, setD] = useState(null);

  useEffect(() => {
    http.get(`/api/payroll/runs/${id}/results/${resultId}`)
      .then((x) => {
        setD(x);
        breadcrumbService.setDetail(x.result.employeeNumber);
      })
      .catch((e) => toast.add({ severity: 'error', summary: 'Could not load the result', detail: errorText(e) }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id, resultId]);

  const slip = async () => {
    try {
      saveBlob(await http.get(`/api/payroll/payslips/${resultId}/pdf`, { responseType: 'blob' }), `Payslip-${d?.result.employeeNumber}.pdf`);
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not create the payslip', detail: await blobErrorText(e) });
    }
  };

  return (
    <>
      <PageHeader
        title={d ? d.result.employeeName : 'Payroll result'}
        subtitle={d ? `${d.result.employeeNumber} · ${d.result.payMethod}${d.result.costCentre ? ` · cost centre ${d.result.costCentre}` : ''}` : ''}
      >
        {d && <UiTag value={d.result.status} severity={resultSeverity(d.result.status)} />}
        <UiButton icon="file-pdf" label="Payslip PDF" severity="secondary" outlined onClick={slip} />
      </PageHeader>
      {d && (
        <>
          {d.result.message && (
            <UiMessage severity={d.result.status === 'Error' ? 'error' : 'warn'}>{d.result.message}</UiMessage>
          )}
          <div className="kpis">
            <StatCard label="Earnings" icon="wallet" value={fmtNumber(d.result.earnings, '1.2-2')} />
            <StatCard label="Deductions" icon="wallet" value={fmtNumber(d.result.deductions, '1.2-2')} />
            <StatCard label="Net pay" icon="wallet" value={fmtNumber(d.result.net, '1.2-2')} hint={`${d.result.paidDays} paid days of ${d.result.calendarDays}`} />
            <StatCard
              label="GOSI (employee / employer)"
              icon="wallet"
              value={`${fmtNumber(d.result.employeeGosi, '1.2-2')} / ${fmtNumber(d.result.employerGosi, '1.2-2')}`}
              hint={`Base ${fmtNumber(d.result.gosiBase, '1.2-2')}`}
            />
            <StatCard label="EOSB accrual" icon="wallet" value={fmtNumber(d.result.eosbAccrual, '1.2-2')} />
          </div>
          <UiTableWrap>
            <table className="ui-table">
              <thead>
                <tr>
                  <th>Component</th>
                  <th>Arabic</th>
                  <th>Kind</th>
                  <th className="num">Quantity</th>
                  <th className="num">Rate</th>
                  <th className="num">Amount</th>
                  <th>Note</th>
                </tr>
              </thead>
              <tbody>
                {d.lines.length ? (
                  d.lines.map((l) => (
                    <tr key={l.id}>
                      <td><b>{l.componentCode}</b> {l.componentName}</td>
                      <td dir="rtl">{l.nameAr}</td>
                      <td><UiTag value={l.kind} severity={l.kind === 'Earning' ? 'success' : 'warn'} /></td>
                      <td className="num">{l.quantity ? fmtNumber(l.quantity, '1.0-4') : ''}</td>
                      <td className="num">{fmtNumber(l.rate, '1.2-4')}</td>
                      <td className="num">{l.kind === 'Deduction' ? '-' : ''}{fmtNumber(l.amount, '1.2-2')}</td>
                      <td>{l.note}</td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={7}>
                      <EmptyState title="No lines" message="This employee has no salary lines in the run." />
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </UiTableWrap>
        </>
      )}
    </>
  );
}
