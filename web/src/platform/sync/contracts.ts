/**
 * The wire shapes the sync lane speaks, with no dependency on `fetch`, so every
 * rule is unit-testable with a fake and the browser call is one place.
 */

export interface SyncRequest {
  method: 'GET' | 'POST' | 'PATCH';
  url: string;
  headers: Record<string, string>;
  body?: string;
}

export type SyncReply =
  | { kind: 'status'; status: number; body: string }
  /** No reply at all: no network, a refused connection or a timeout. */
  | { kind: 'offline' };

export interface SyncTransport {
  call(request: SyncRequest): Promise<SyncReply>;
}

/** What the last sync did, which is the one line Settings shows. */
export type SyncStatus = 'synced' | 'offline' | 'signedOut' | 'notOnAccount' | 'unavailable';

/** The ids the device knew after the last successful sync, plus the row revision. */
export interface SyncState {
  syncedIds: string[];
  remoteRevision: number;
  hasAccountCopy: boolean;
}

export const EMPTY_SYNC_STATE: SyncState = { syncedIds: [], remoteRevision: 0, hasAccountCopy: false };

/** A signed-in session: exactly the values the app needs to keep. */
export interface AccountSession {
  userId: string;
  email: string;
  accessToken: string;
  refreshToken: string;
  expiresAtEpochSeconds: number;
}

/** Supabase's session payload, as the token endpoints return it. */
export function parseSession(body: string, nowSeconds: number): AccountSession | null {
  const parsed = parseObject(body);
  if (parsed === null) return null;
  const access = text(parsed.access_token);
  const refresh = text(parsed.refresh_token);
  const user = parseObject(JSON.stringify(parsed.user));
  const userId = user === null ? null : text(user.id);
  if (access === null || refresh === null || userId === null) return null;
  const email = user === null ? '' : (text(user.email) ?? '');
  const lifetime = typeof parsed.expires_in === 'number' ? parsed.expires_in : DEFAULT_LIFETIME_SECONDS;
  return { userId, email, accessToken: access, refreshToken: refresh, expiresAtEpochSeconds: nowSeconds + lifetime };
}

/** Supabase's auth error codes; a body that is not JSON yields null. */
export function errorCode(body: string): string | null {
  const parsed = parseObject(body);
  if (parsed === null) return null;
  return text(parsed.error_code) ?? text(parsed.code);
}

/** True when the server says this address already has an account. */
export function isDuplicateSignUp(body: string): boolean {
  const code = errorCode(body);
  if (code === 'user_already_exists' || code === 'email_exists') return true;
  const parsed = parseObject(body);
  const message = parsed === null ? null : text(parsed.message) ?? text(parsed.msg);
  return message !== null && message.toLowerCase().includes('already registered');
}

const DEFAULT_LIFETIME_SECONDS = 3600;

function parseObject(body: string): Record<string, unknown> | null {
  let value: unknown;
  try {
    value = JSON.parse(body) as unknown;
  } catch {
    return null;
  }
  if (typeof value !== 'object' || value === null || Array.isArray(value)) return null;
  return value as Record<string, unknown>;
}

function text(value: unknown): string | null {
  return typeof value === 'string' && value.length > 0 ? value : null;
}
