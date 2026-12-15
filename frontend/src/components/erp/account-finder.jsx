import { useEffect, useMemo, useState } from 'react';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { UiButton, UiDialog, UiSelect } from '@/components/ui';

/**
 * Account search pop-up: one searchable list per segment (value and description). "Use account" returns the
 * existing combination, or creates it when it does not exist yet (the same rules as the COA screen).
 */
export function AccountFinder({ visible = false, onVisibleChange, coaId = null, initial = '', onPicked }) {
  const [segments, setSegments] = useState([]);
  const [opts, setOpts] = useState([]);
  const [picks, setPicks] = useState([]);
  const [exists, setExists] = useState(null);
  const [error, setError] = useState('');
  const [loadError, setLoadError] = useState('');
  const [busy, setBusy] = useState(false);
  const [chart, setChart] = useState(null);

  const complete = useMemo(
    () => segments.length > 0 && picks.length === segments.length && picks.every(p => !!p),
    [segments.length, picks],
  );
  const code = useMemo(
    () => (complete ? picks.join(chart?.delimiter ?? '.') : ''),
    [complete, picks, chart?.delimiter],
  );
  const description = useMemo(
    () => picks.map((p, i) => opts[i]?.find(o => o.value === p)?.description ?? '').join(' · '),
    [picks, opts],
  );

  const checkCode = async (nextCode, nextChartId) => {
    setExists(null);
    if (!nextCode || !nextChartId) return;
    const found = await http.get('/api/gl/combinations', { params: { coaId: nextChartId, q: nextCode } }).catch(() => []);
    setExists(found.some(f => f.code === nextCode));
  };

  useEffect(() => {
    if (!visible) return;
    let active = true;
    (async () => {
      setError('');
      setLoadError('');
      setExists(null);
      try {
        const st = await http.get('/api/gl/account-structure', { params: coaId ? { coaId } : {} });
        if (!active) return;
        setChart(st);
        const lists = await Promise.all(
          st.segments.map(s =>
            http.get(`/api/gl/segments/${s.id}/values`).then(vs =>
              vs
                .filter(v => !v.isSummary && v.isActive)
                .map(v => ({ label: `${v.value} · ${v.description}`, value: v.value, description: v.description })),
            ),
          ),
        );
        if (!active) return;
        const parts = initial ? initial.split(st.delimiter) : [];
        const initPicks = st.segments.map((_, i) => (lists[i].some(o => o.value === parts[i]) ? parts[i] : null));
        setSegments(st.segments);
        setOpts(lists);
        setPicks(initPicks);
        const initComplete = st.segments.length > 0 && initPicks.every(p => !!p);
        if (initComplete) {
          checkCode(initPicks.join(st.delimiter ?? '.'), st.coaId);
        }
      } catch (e) {
        if (active) setLoadError(errorText(e));
      }
    })();
    return () => {
      active = false;
    };
  }, [visible, coaId, initial]);

  const pick = (i, v) => {
    const next = picks.map((x, n) => (n === i ? v : x));
    setPicks(next);
    const nextComplete = segments.length > 0 && next.length === segments.length && next.every(p => !!p);
    checkCode(nextComplete ? next.join(chart?.delimiter ?? '.') : '', chart?.coaId);
  };

  const use = async () => {
    setError('');
    setBusy(true);
    try {
      const cc = await http.post('/api/gl/combinations', { coaId: chart.coaId, code });
      onPicked?.({ id: cc.id, code: cc.code });
      onVisibleChange?.(false);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <UiDialog
      header="Find account"
      visible={visible}
      onVisibleChange={onVisibleChange}
      width="min(640px, 95vw)"
      footer={
        <>
          <UiButton label="Cancel" severity="secondary" text onClick={() => onVisibleChange?.(false)} />
          <UiButton label="Use account" disabled={!complete} loading={busy} onClick={use} />
        </>
      }
    >
      {loadError && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      <div className="form-grid cols-1">
        {segments.map((s, i) => (
          <div key={s.id} className="field">
            <label htmlFor={`af-${s.id}`}>{s.name}</label>
            <UiSelect
              inputId={`af-${s.id}`}
              options={opts[i] ?? []}
              optionLabel="label"
              optionValue="value"
              filter
              value={picks[i] ?? null}
              onChange={v => pick(i, v)}
              placeholder="Search value or description"
              ariaLabel={s.name}
            />
          </div>
        ))}
      </div>
      {complete && (
        <>
          <p className="mb-1">
            <strong>{code}</strong> ·{' '}
            {exists === null ? 'checking…' : exists ? 'existing account' : 'new account, created when you use it'}
          </p>
          <p className="m-0 text-muted text-[13px]">{description}</p>
        </>
      )}
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
    </UiDialog>
  );
}
