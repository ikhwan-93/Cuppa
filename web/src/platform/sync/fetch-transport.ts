import type { SyncReply, SyncRequest, SyncTransport } from './contracts';

/** The slice of `fetch` used here, so a test supplies its own. */
export type FetchLike = (url: string, init?: RequestInit) => Promise<{
  status: number;
  text(): Promise<string>;
}>;

/**
 * The one browser call. A transport failure is `offline`, never a fabricated
 * status; an unreadable body is an empty body on a real status.
 */
export function fetchTransport(fetchImpl: FetchLike | null | undefined): SyncTransport {
  return {
    async call(request: SyncRequest): Promise<SyncReply> {
      if (fetchImpl === null || fetchImpl === undefined) return { kind: 'offline' };
      let response: { status: number; text(): Promise<string> };
      try {
        response = await fetchImpl(request.url, {
          method: request.method,
          headers: request.headers,
          body: request.body,
        });
      } catch {
        return { kind: 'offline' };
      }
      let body = '';
      try {
        body = await response.text();
      } catch {
        body = '';
      }
      return { kind: 'status', status: response.status, body };
    },
  };
}

/** The transport for a browser, or one that always reports offline. */
export function browserTransport(): SyncTransport {
  const impl = typeof fetch === 'function' ? (fetch as unknown as FetchLike) : null;
  return fetchTransport(impl);
}
