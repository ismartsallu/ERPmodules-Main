/**
 * Positions a `position: fixed` panel under (or over, when there is no room) its anchor, clamped to the viewport.
 * Works inside <dialog> and scroll containers because it uses viewport coordinates only.
 */
export function placePanel(anchor, panel, opts = {}) {
  const a = anchor.getBoundingClientRect();
  const vw = document.documentElement.clientWidth, vh = window.innerHeight, gap = 4, pad = 8;
  panel.style.position = 'fixed';
  panel.style.maxHeight = '';
  panel.style.left = '0'; panel.style.top = '0';
  if (opts.matchWidth) panel.style.minWidth = a.width + 'px';
  const pw = panel.offsetWidth, ph = panel.offsetHeight;
  const below = vh - a.bottom - gap - pad, above = a.top - gap - pad;
  const up = ph > below && above > below;
  const room = up ? above : below;
  if (ph > room) panel.style.maxHeight = Math.max(room, 120) + 'px';
  const h = Math.min(ph, Math.max(room, 120));
  const rtl = getComputedStyle(anchor).direction === 'rtl';
  let left = rtl ? a.right - pw : a.left;
  left = Math.max(pad, Math.min(left, vw - pw - pad));
  panel.style.left = left + 'px';
  panel.style.top = (up ? a.top - gap - h : a.bottom + gap) + 'px';
}

/** Places the panel now and keeps it placed on scroll/resize. Returns the cleanup function. */
export function trackPanel(anchor, panel, opts = {}) {
  if (panel.hasAttribute('popover') && typeof panel.showPopover === 'function') {
    try { panel.showPopover(); } catch { /* already open */ }
  }
  const run = () => placePanel(anchor, panel, opts);
  run();
  window.addEventListener('resize', run);
  window.addEventListener('scroll', run, true);
  return () => {
    window.removeEventListener('resize', run);
    window.removeEventListener('scroll', run, true);
  };
}

let seq = 0;
/** Unique DOM id helper for aria wiring. */
export const uid = p => `${p}-${++seq}`;
