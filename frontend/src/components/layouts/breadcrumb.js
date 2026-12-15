import { useSyncExternalStore } from 'react';

let detailState = null;
const listeners = new Set();

function notify() {
  for (const fn of listeners) fn();
}

export const breadcrumbService = {
  get detail() {
    return detailState;
  },
  setDetail(v) {
    if (detailState !== v) {
      detailState = v;
      notify();
    }
  },
  subscribe(fn) {
    listeners.add(fn);
    return () => listeners.delete(fn);
  },
  getSnapshot() {
    return detailState;
  },
};

export function useBreadcrumbDetail() {
  return useSyncExternalStore(breadcrumbService.subscribe, breadcrumbService.getSnapshot, breadcrumbService.getSnapshot);
}
