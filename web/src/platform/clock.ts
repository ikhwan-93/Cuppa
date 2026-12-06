export interface Clock {
  monoNow(): number;
  wallNow(): number;
  timeOriginEpochMs(): number;
}

/** Browser clock: monotonic `performance.now()` plus wall-clock fallbacks. */
export function createBrowserClock(): Clock {
  return {
    monoNow: () => performance.now(),
    wallNow: () => Date.now(),
    timeOriginEpochMs: () => performance.timeOrigin,
  };
}
