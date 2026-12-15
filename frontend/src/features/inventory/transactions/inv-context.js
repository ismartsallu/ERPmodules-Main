import { useMemo, useSyncExternalStore } from 'react';
import { http } from '@/lib/api-client';

const KEY = 'erp.inv.orgId';

function readStored() {
  try {
    const v = Number(localStorage.getItem(KEY));
    return v > 0 ? v : null;
  } catch {
    return null;
  }
}

let state = { orgs: [], orgId: readStored() };
const listeners = new Set();
const notify = () => {
  for (const fn of listeners) fn();
};

let loaded = null;
const subCache = new Map();
const locCache = new Map();
const coaCache = new Map();
let uomsP = null;
let reasonsP = null;

function cached(m, k, make) {
  let p = m.get(k);
  if (!p) {
    p = Promise.resolve()
      .then(make)
      .catch(e => {
        m.delete(k);
        throw e;
      });
    m.set(k, p);
  }
  return p;
}

export const invContext = {
  get orgs() {
    return state.orgs;
  },
  get orgId() {
    return state.orgId;
  },
  get org() {
    return state.orgs.find(o => o.id === state.orgId) ?? null;
  },
  select(id) {
    state = { ...state, orgId: id };
    try {
      id === null ? localStorage.removeItem(KEY) : localStorage.setItem(KEY, String(id));
    } catch {
      /* storage blocked */
    }
    notify();
  },
  ensure() {
    return (loaded ??= http
      .get('/api/inv/orgs')
      .then(list => {
        state = { ...state, orgs: list };
        if (!list.some(o => o.id === state.orgId)) {
          const nextId = list[0]?.id ?? null;
          state = { ...state, orgId: nextId };
          try {
            nextId === null ? localStorage.removeItem(KEY) : localStorage.setItem(KEY, String(nextId));
          } catch {
            /* storage blocked */
          }
        }
        notify();
      })
      .catch(e => {
        loaded = null;
        throw e;
      }));
  },
  subInventories: orgId => cached(subCache, orgId, () => http.get(`/api/inv/orgs/${orgId}/sub-inventories`)),
  locators: subId => cached(locCache, subId, () => http.get(`/api/inv/sub-inventories/${subId}/locators`)),
  uoms: () => (uomsP ??= http.get('/api/inv/uoms')),
  reasons: () => (reasonsP ??= http.get('/api/inv/transaction-reasons')),
  coaId: orgId =>
    cached(coaCache, orgId, async () => {
      const ledgerId = state.orgs.find(o => o.id === orgId)?.ledgerId;
      try {
        return (await http.get('/api/org/ledgers')).find(l => l.id === ledgerId)?.coaId ?? null;
      } catch {
        return null;
      }
    }),
  subscribe: fn => {
    listeners.add(fn);
    return () => listeners.delete(fn);
  },
  getSnapshot: () => state,
};

export function useInvContext() {
  const snap = useSyncExternalStore(invContext.subscribe, invContext.getSnapshot, invContext.getSnapshot);
  return useMemo(
    () => ({
      orgs: snap.orgs,
      orgId: snap.orgId,
      org: snap.orgs.find(o => o.id === snap.orgId) ?? null,
      select: invContext.select,
      ensure: invContext.ensure,
      subInventories: invContext.subInventories,
      locators: invContext.locators,
      uoms: invContext.uoms,
      reasons: invContext.reasons,
      coaId: invContext.coaId,
    }),
    [snap],
  );
}
