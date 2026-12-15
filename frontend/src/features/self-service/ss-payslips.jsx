import { useEffect, useState } from 'react';
import { errorText } from '@/lib/errors';
import { EmptyState, PageHeader, UiButton, UiTableWrap, fmtNumber, useToast } from '@/components/ui';
import { selfServiceApi } from './self-service.api';

const pad = n => String(n).padStart(2, '0');

/** My payslips: list of posted / paid runs and the PDF. */
export function SsPayslips() {
  const toast = useToast();
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    selfServiceApi
      .payslips()
      .then(list => setRows([...list].sort((a, b) => b.year * 100 + b.month - (a.year * 100 + a.month))))
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load payslips', detail: errorText(e) }))
      .finally(() => setLoading(false));
  }, [toast]);

  const pdf = async s => {
    try {
      window.open(URL.createObjectURL(await selfServiceApi.payslipPdf(s.resultId)), '_blank');
    } catch (e) {
      toast.add({ severity: 'error', summary: 'Could not open the payslip', detail: errorText(e) });
    }
  };

  return (
    <>
      <PageHeader title="My Payslips" subtitle="Payslips become available once the payroll run is posted" />
      <UiTableWrap loading={loading}>
        <table className="ui-table">
          <thead>
            <tr>
              <th>Period</th>
              <th>Pay date</th>
              <th className="num">Earnings</th>
              <th className="num">Deductions</th>
              <th className="num">Net</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {rows.map(s => (
              <tr key={s.resultId}>
                <td>
                  <b>
                    {s.year}-{pad(s.month)}
                  </b>
                </td>
                <td>{s.payDate}</td>
                <td className="num">{fmtNumber(s.earnings, '1.2-2')}</td>
                <td className="num">{fmtNumber(s.deductions, '1.2-2')}</td>
                <td className="num"><b>{fmtNumber(s.net, '1.2-2')}</b></td>
                <td>
                  <UiButton label="PDF" icon="file-pdf" severity="secondary" text onClick={() => pdf(s)} />
                </td>
              </tr>
            ))}
            {!rows.length && !loading && (
              <tr>
                <td colSpan={6}>
                  <EmptyState title="No payslips" message="You have no payslips yet." />
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </UiTableWrap>
    </>
  );
}
