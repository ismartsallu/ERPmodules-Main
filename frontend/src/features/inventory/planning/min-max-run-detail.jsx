import { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { breadcrumbService } from '@/components/layouts/breadcrumb';
import { PageHeader, UiTag, useToast } from '@/components/ui';
import { MinMaxResults } from './min-max-results';

/** One min-max run with all its lines and the documents it created. */
export function MinMaxRunDetail() {
  const { id } = useParams();
  const toast = useToast();
  const [run, setRun] = useState(null);

  useEffect(() => {
    http
      .get(`/api/inv/min-max/runs/${id}`)
      .then(r => {
        setRun(r);
        breadcrumbService.setDetail(r.number);
      })
      .catch(e => toast.add({ severity: 'error', summary: 'Could not load run', detail: errorText(e) }));
  }, [id, toast]);

  return (
    <>
      <PageHeader title={`Min-max run ${run?.number ?? ''}`} subtitle={run ? `${run.runDate} - ${run.level}` : ''}>
        {run && <UiTag value={run.createSupply ? 'Supply created' : 'Report only'} severity={run.createSupply ? 'success' : 'secondary'} />}
      </PageHeader>
      {run && <MinMaxResults lines={run.lines} />}
    </>
  );
}
