import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth';
import { errorText } from '@/lib/errors';
import { http } from '@/lib/api-client';
import { BrandLogo } from '@/components/layouts/brand';
import { UiIcon, UiSpinner } from '@/components/ui';

const FEATURES = [
  { icon: 'book', title: 'Finance & GL', text: 'Journals, budgets and period close' },
  { icon: 'box', title: 'Supply chain', text: 'Procure-to-pay and inventory' },
  { icon: 'shield', title: 'Audited & ZATCA-ready', text: 'Every change tracked' },
];

const ROLE_LABELS = {
  SUPER_ADMIN: 'Administrator',
  FIN_MANAGER: 'Finance manager',
  ACCOUNTANT: 'Accountant',
  BUYER: 'Buyer',
  STOREKEEPER: 'Storekeeper',
  HR_OFFICER: 'HR officer',
};

export function Login() {
  const auth = useAuth();
  const navigate = useNavigate();

  const [demoLogins, setDemoLogins] = useState(null);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [code, setCode] = useState('');
  const [showPw, setShowPw] = useState(false);
  const [needs2fa, setNeeds2fa] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  /** The server answers 404 unless this deployment turns demo logins on. */
  useEffect(() => {
    http.get('/api/demo/logins').then(setDemoLogins).catch(() => {});
  }, []);

  const submitCredentials = async (em, pw, twoFactorCode) => {
    setBusy(true);
    setError('');
    try {
      await auth.login(em, pw, twoFactorCode || undefined);
      navigate('/');
    } catch (e) {
      const nextNeeds2fa = e?.error?.detail === 'RequiresTwoFactor' || needs2fa;
      if (e?.error?.detail === 'RequiresTwoFactor') setNeeds2fa(true);
      setError(
        e?.status === 401
          ? nextNeeds2fa
            ? 'Enter your authenticator code.'
            : 'Invalid email or password.'
          : errorText(e),
      );
    } finally {
      setBusy(false);
    }
  };

  const submit = e => {
    e.preventDefault();
    return submitCredentials(email, password, code);
  };

  const demo = (em, pw) => {
    setEmail(em);
    setPassword(pw);
    return submitCredentials(em, pw, code);
  };

  return (
    <main className="login-page relative isolate flex min-h-screen items-center justify-center overflow-hidden bg-[#050d24] px-5 py-10 text-white">
      <style>{`
        .login-page .blob { position: absolute; border-radius: 50%; filter: blur(80px); opacity: .55; animation: login-drift 18s ease-in-out infinite alternate; }
        @keyframes login-drift { from { transform: translate(0, 0) scale(1); } to { transform: translate(40px, -30px) scale(1.12); } }
        .login-page .grid-bg { background-image: linear-gradient(rgb(255 255 255 / 4%) 1px, transparent 1px), linear-gradient(90deg, rgb(255 255 255 / 4%) 1px, transparent 1px); background-size: 44px 44px;
          mask-image: radial-gradient(ellipse at center, black 30%, transparent 75%); }
        .login-page .glass-input { width: 100%; height: 44px; padding: 0 14px; font: 400 14px var(--font); color: #fff; background: rgb(255 255 255 / 7%); border: 1px solid rgb(255 255 255 / 14%);
          border-radius: 10px; outline: none; transition: border-color .15s, background-color .15s, box-shadow .15s; }
        .login-page .glass-input::placeholder { color: rgb(191 219 254 / 45%); }
        .login-page .glass-input:hover { background: rgb(255 255 255 / 10%); }
        .login-page .glass-input:focus { border-color: #93c0ff; background: rgb(255 255 255 / 12%); box-shadow: 0 0 0 3px rgb(106 168 255 / 30%); }
        .login-page .glass-input:-webkit-autofill { -webkit-text-fill-color: #fff; -webkit-box-shadow: 0 0 0 40px #102a63 inset; caret-color: #fff; }
      `}</style>
      <div className="blob -start-32 -top-32 size-[520px] bg-blue-700" aria-hidden="true"></div>
      <div className="blob -bottom-40 -end-20 size-[560px] bg-sky-500 [animation-delay:-6s]" aria-hidden="true"></div>
      <div className="blob end-1/3 top-1/4 size-[380px] bg-indigo-900 [animation-delay:-12s]" aria-hidden="true"></div>
      <div className="grid-bg absolute inset-0 -z-0" aria-hidden="true"></div>

      <div className="relative z-10 grid w-full max-w-[1080px] items-center gap-12 lg:grid-cols-[minmax(0,1.1fr)_minmax(0,420px)]">
        <section className="max-lg:hidden" aria-hidden="true">
          <div className="mb-10">
            <BrandLogo tone="dark" size={40} />
          </div>
          <h2 className="m-0 text-[44px] font-bold leading-[1.1] tracking-tight text-white">
            One ledger.
            <br />
            <span className="bg-gradient-to-r from-white via-blue-100 to-sky-200 bg-clip-text text-transparent">
              Every decision, in control.
            </span>
          </h2>
          <p className="mt-5 max-w-md text-[16px] leading-relaxed text-blue-100/70">
            Finance, procurement, inventory and approvals on a single audited platform built for the Kingdom.
          </p>
          <ul className="mt-10 flex list-none flex-col gap-3 p-0">
            {FEATURES.map(f => (
              <li
                key={f.title}
                className="flex max-w-md items-center gap-4 rounded-2xl border border-white/10 bg-white/[0.04] p-3.5 backdrop-blur-md"
              >
                <span className="grid size-10 place-items-center rounded-xl bg-white/10 text-[18px] text-blue-100">
                  <UiIcon name={f.icon} />
                </span>
                <span>
                  <strong className="block text-[14px] font-semibold">{f.title}</strong>
                  <span className="text-[13px] text-blue-100/60">{f.text}</span>
                </span>
              </li>
            ))}
          </ul>
        </section>

        <form
          className="mx-auto w-full max-w-[420px] rounded-3xl border border-white/15 bg-white/[0.08] p-9 shadow-[0_30px_80px_-20px_rgb(0_0_0/60%)] backdrop-blur-2xl max-sm:p-6"
          onSubmit={submit}
        >
          <div className="mb-8 lg:hidden">
            <BrandLogo tone="dark" size={30} />
          </div>
          <h1 className="m-0 text-[26px] font-bold tracking-tight text-white">Welcome back</h1>
          <p className="mb-7 mt-1.5 text-[14px] text-blue-100/60">Sign in to continue to your workspace.</p>

          <div className="flex flex-col gap-5">
            <div className="flex flex-col gap-2">
              <label htmlFor="email" className="text-[13px] font-medium text-blue-100/80">
                Email
              </label>
              <input
                className="glass-input"
                id="email"
                name="email"
                type="email"
                autoComplete="username"
                placeholder="you@company.com"
                value={email}
                onChange={e => setEmail(e.target.value)}
                required
              />
            </div>
            <div className="flex flex-col gap-2">
              <label htmlFor="password" className="text-[13px] font-medium text-blue-100/80">
                Password
              </label>
              <div className="relative">
                <input
                  className="glass-input pe-11"
                  id="password"
                  name="password"
                  type={showPw ? 'text' : 'password'}
                  autoComplete="current-password"
                  placeholder="••••••••"
                  value={password}
                  onChange={e => setPassword(e.target.value)}
                  required
                />
                <button
                  type="button"
                  className="absolute inset-y-0 end-1 grid w-10 cursor-pointer place-items-center rounded-lg border-0 bg-transparent text-[17px] text-blue-100/60 hover:text-white"
                  aria-label={showPw ? 'Hide password' : 'Show password'}
                  aria-pressed={showPw}
                  onClick={() => setShowPw(!showPw)}
                >
                  <UiIcon name={showPw ? 'eye-slash' : 'eye'} />
                </button>
              </div>
            </div>
            {needs2fa && (
              <div className="flex flex-col gap-2">
                <label htmlFor="code" className="text-[13px] font-medium text-blue-100/80">
                  Authenticator code
                </label>
                <input
                  className="glass-input tracking-[.3em]"
                  id="code"
                  name="code"
                  inputMode="numeric"
                  autoComplete="one-time-code"
                  placeholder="000000"
                  value={code}
                  onChange={e => setCode(e.target.value)}
                />
              </div>
            )}
            {error && (
              <div
                className="flex items-center gap-2 rounded-xl border border-red-400/30 bg-red-500/15 px-3.5 py-2.5 text-[13px] text-red-100"
                role="alert"
              >
                <UiIcon name="exclamation-circle" />
                {error}
              </div>
            )}
            <button
              type="submit"
              disabled={busy}
              aria-busy={busy ? 'true' : undefined}
              className="mt-1 flex h-11 w-full cursor-pointer items-center justify-center gap-2 rounded-xl border-0 bg-white text-[14px] font-semibold text-[#0b2a6b] transition-colors hover:bg-blue-50 disabled:cursor-progress disabled:opacity-70 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-300"
            >
              {busy && <UiSpinner size="1em" />} Sign in
            </button>
          </div>

          {demoLogins && (
            <div className="mt-7 border-t border-white/10 pt-5">
              <p className="m-0 mb-3 text-[13px] font-medium text-blue-100/80">Demo login</p>
              <div className="grid grid-cols-2 gap-2">
                {demoLogins.users.map(u => (
                  <button
                    key={u.email}
                    type="button"
                    disabled={busy}
                    onClick={() => demo(u.email, demoLogins.password)}
                    className="min-h-11 cursor-pointer rounded-xl border border-white/15 bg-white/[0.07] px-3 py-2 text-start text-[13px] font-medium text-white transition-colors hover:bg-white/[0.14] disabled:cursor-progress disabled:opacity-70 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-300"
                  >
                    {ROLE_LABELS[u.role]}
                  </button>
                ))}
              </div>
            </div>
          )}

          <Link
            to="/walkthroughs"
            className="mt-6 flex items-center justify-center gap-2 text-[13px] font-medium text-blue-100/80 hover:text-white"
          >
            <UiIcon name="play" /> Watch the walkthrough videos
          </Link>
          <p className="mb-0 mt-6 text-center text-[12px] text-blue-100/40">© ERP Modules</p>
        </form>
      </div>
    </main>
  );
}
