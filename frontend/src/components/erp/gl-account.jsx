import { useEffect, useState } from 'react';
import { http } from '@/lib/api-client';
import { UiAutocomplete, UiButton } from '@/components/ui';
import { AccountFinder } from './account-finder';

/** GL account combination field: search by code or pick segment by segment in the finder; stores the combination id. */
export function GlAccount({
  value = null,
  onChange,
  coaId = null,
  ariaLabel = 'GL account',
  inputId = '',
  disabled = false,
  defaultCode = '',
  defaultId = null,
}) {
  const [templateCode, setTemplateCode] = useState('');
  const [found, setFound] = useState([]);
  const [picked, setPicked] = useState(null);
  const [finderOpen, setFinderOpen] = useState(false);

  useEffect(() => {
    if (!value) {
      setPicked(null);
      return undefined;
    }
    if (picked?.id === value) return undefined;
    let active = true;
    http
      .get('/api/gl/combinations', { params: { ids: value } })
      .then(r => {
        if (active) setPicked(r[0] ?? { id: value, code: `#${value}` });
      })
      .catch(() => {
        if (active) setPicked({ id: value, code: `#${value}` });
      });
    return () => {
      active = false;
    };
  }, [value, picked?.id]);

  useEffect(() => {
    setTemplateCode('');
    if (!defaultId) return undefined;
    let active = true;
    http
      .get('/api/gl/combinations', { params: { ids: defaultId } })
      .then(r => {
        if (active) setTemplateCode(r[0]?.code ?? '');
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [defaultId]);

  const changed = v => {
    const a = v && typeof v === 'object' ? v : null;
    setPicked(a);
    onChange?.(a?.id ?? null);
  };

  const search = async q => {
    try {
      setFound(await http.get('/api/gl/combinations', { params: coaId ? { coaId, q } : { q } }));
    } catch {
      setFound([]);
    }
  };

  return (
    <div className="flex items-center gap-[2px] w-full">
      <div className="flex-1 min-w-0">
        <UiAutocomplete
          className="w-full"
          value={picked}
          onChange={changed}
          suggestions={found}
          optionLabel="code"
          forceSelection
          completeMethod={search}
          placeholder="Search account combination"
          ariaLabel={ariaLabel}
          inputId={inputId}
          disabled={disabled}
        />
      </div>
      {!disabled && (
        <>
          <UiButton
            icon="search"
            text
            severity="secondary"
            ariaLabel={`Find ${ariaLabel} by segment`}
            onClick={() => setFinderOpen(true)}
          />
          <AccountFinder
            visible={finderOpen}
            onVisibleChange={setFinderOpen}
            coaId={coaId}
            initial={picked?.code || defaultCode || templateCode}
            onPicked={changed}
          />
        </>
      )}
    </div>
  );
}
