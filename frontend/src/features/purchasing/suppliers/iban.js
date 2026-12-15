const SHAPE = /^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$/;

/** Strips spaces and upper-cases an IBAN as typed. */
export const normaliseIban = v => v.replace(/\s+/g, '').toUpperCase();

/**
 * ISO 7064 mod 97-10 check plus the Saudi layout (SA + 22 digits). Mirrors SupplierRules.IsValidIban on the server,
 * so the user sees a mistake before the save call.
 */
export function isValidIban(raw) {
  const iban = normaliseIban(raw ?? '');
  if (!SHAPE.test(iban)) return false;
  if (iban.startsWith('SA') && !/^SA[0-9]{22}$/.test(iban)) return false;
  let rem = 0;
  for (const ch of iban.slice(4) + iban.slice(0, 4)) {
    rem = /[0-9]/.test(ch) ? (rem * 10 + Number(ch)) % 97 : (rem * 100 + ch.charCodeAt(0) - 55) % 97;
  }
  return rem === 1;
}

/** Bank numbers are shown masked everywhere in lists: only the last four characters stay visible. */
export const maskAccount = v => (v ? '•••• ' + v.slice(-4) : '');
