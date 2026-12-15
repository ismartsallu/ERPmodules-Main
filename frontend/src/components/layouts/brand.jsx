export function BrandLogo({ size = 26, tone = 'light', wordmark = true }) {
  return (
    <span className={`app-brand inline-flex items-center gap-[10px] ${tone === 'dark' ? 'dark' : ''}`.trim()}>
      <span
        className="inline-grid place-items-center flex-none rounded-[22%] bg-gradient-to-br from-[#2a8af0] via-[#1a5fd0] to-[#0b2a6b] text-white font-extrabold tracking-[-0.02em] leading-none"
        style={{ width: size * 1.25, height: size * 1.25, fontSize: size * 0.5 }}
        aria-hidden="true"
      >
        EM
      </span>
      {wordmark && (
        <span
          className={`brand-text font-bold tracking-[-0.01em] leading-[1.1] whitespace-nowrap ${tone === 'dark' ? 'text-white' : 'text-[#0d1b4c] [.app-dark_&]:text-white'}`}
          style={{ fontSize: size * 0.72 }}
        >
          ERP Modules
        </span>
      )}
    </span>
  );
}
