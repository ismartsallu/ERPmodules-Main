import { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import QRCode from 'qrcode';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { PageHeader, UiButton, UiMessage } from '@/components/ui';

/** Authenticator-app (TOTP) enrolment via the Identity /api/auth/manage/2fa endpoint. */
export function Mfa() {
  const auth = useAuth();
  const navigate = useNavigate();

  const [key, setKey] = useState('');
  const [qr, setQr] = useState('');
  const [enabled, setEnabled] = useState(false);
  const [codes, setCodes] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [code, setCode] = useState('');

  const grouped = useMemo(() => key.match(/.{1,4}/g)?.join(' ') ?? '', [key]);

  const post = async body => {
    setError('');
    try {
      return await http.post('/api/auth/manage/2fa', body);
    } catch (e) {
      setError(e?.status === 400 ? 'Invalid code.' : errorText(e));
      return null;
    }
  };

  const load = async () => {
    const s = await post({});
    if (!s) return;
    setEnabled(s.isTwoFactorEnabled);
    setKey(s.sharedKey);
    const uri = `otpauth://totp/ERP:${encodeURIComponent(auth.me?.email ?? '')}?secret=${s.sharedKey}&issuer=ERP&digits=6`;
    setQr(await QRCode.toDataURL(uri));
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const enable = async e => {
    e?.preventDefault();
    setBusy(true);
    const s = await post({ enable: true, twoFactorCode: code.trim() });
    setBusy(false);
    if (!s) return;
    setEnabled(true);
    setCodes(s.recoveryCodes ?? []);
    await auth.loadMe();
  };

  const disable = async () => {
    if (!(await post({ enable: false }))) return;
    setEnabled(false);
    await auth.loadMe();
    await load();
  };

  return (
    <div className="p-security-mfa">
      <style>{`.p-security-mfa pre { background: var(--ui-field); padding: 12px; border-radius: var(--ui-radius-md); }`}</style>
      <PageHeader title="Account security" />
      {auth.mfaPending && (
        <UiMessage severity="warn">Two-factor authentication is mandatory for your role. Set it up to continue.</UiMessage>
      )}
      <div className="surface-card max-w-xl">
        {codes.length > 0 ? (
          <>
            <h3 className="card-title">Recovery codes</h3>
            <p>Store these somewhere safe. They are shown only once.</p>
            <pre>{codes.join('\n')}</pre>
            <UiButton label="Done" onClick={() => navigate('/')} />
          </>
        ) : enabled ? (
          <>
            <p>
              Two-factor authentication is <strong>enabled</strong>.
            </p>
            {!auth.me?.mfaRequired ? (
              <UiButton label="Disable 2FA" severity="danger" outlined onClick={disable} />
            ) : (
              <p>It cannot be disabled because your role requires it.</p>
            )}
          </>
        ) : key ? (
          <>
            <ol>
              <li>Scan the QR code, or enter the key manually in your authenticator app.</li>
              <li>Enter the 6-digit code it shows.</li>
            </ol>
            <img src={qr} alt="QR code for the authenticator app" width={200} height={200} />
            <p>
              Key: <code>{grouped}</code>
            </p>
            <form onSubmit={enable} className="flex gap-2">
              <input
                className="ui-input"
                name="code"
                inputMode="numeric"
                maxLength={6}
                autoComplete="one-time-code"
                placeholder="123456"
                aria-label="Authenticator code"
                value={code}
                onChange={e => setCode(e.target.value)}
              />
              <UiButton type="submit" label="Verify and enable" loading={busy} />
            </form>
          </>
        ) : null}
      </div>
      {error && <UiMessage severity="error">{error}</UiMessage>}
    </div>
  );
}
