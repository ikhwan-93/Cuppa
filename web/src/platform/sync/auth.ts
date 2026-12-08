import {
  errorCode,
  isDuplicateSignUp,
  parseSession,
  type AccountSession,
  type SyncRequest,
  type SyncReply,
  type SyncTransport,
} from './contracts';

/** One of the spec's named refusals, plus the cases that are not the server's fault. */
export type AuthOutcome =
  | { kind: 'signedIn'; session: AccountSession }
  | { kind: 'invalidEmail' }
  | { kind: 'shortPassword' }
  | { kind: 'wrongPassword' }
  | { kind: 'unconfirmedEmail' }
  | { kind: 'duplicateSignUp' }
  | { kind: 'offline' }
  | { kind: 'expired' }
  /** The server asks us to wait. Not a refusal: nothing is wrong with the input. */
  | { kind: 'rateLimited' }
  | { kind: 'failed'; status: number };

/** The shortest password Supabase's default policy accepts. */
export const MIN_PASSWORD = 8;

const EMAIL = /^[^@\s]+@[^@\s.]+(\.[^@\s.]+)+$/;

/** A trimmed address, or null when nothing usable was entered. */
export function validatedEmail(raw: string): string | null {
  const trimmed = raw.trim();
  return EMAIL.test(trimmed) ? trimmed : null;
}

export interface SupabaseAuthDeps {
  transport: SyncTransport;
  baseUrl: string;
  anonKey: string;
  /** Epoch seconds; supplied so a test nails the expiry. */
  now?: () => number;
}

/**
 * Supabase's email/password endpoints. Input is validated before a request is
 * made, so an absent or malformed address never spends a round trip. No method
 * logs or returns the password, the anon key or a token as text.
 */
export class SupabaseAuth {
  private readonly transport: SyncTransport;
  private readonly baseUrl: string;
  private readonly anonKey: string;
  private readonly now: () => number;

  constructor(deps: SupabaseAuthDeps) {
    this.transport = deps.transport;
    this.baseUrl = deps.baseUrl;
    this.anonKey = deps.anonKey;
    this.now = deps.now ?? (() => Math.floor(Date.now() / 1000));
  }

  async signIn(email: string, password: string): Promise<AuthOutcome> {
    const address = validatedEmail(email);
    if (address === null) return { kind: 'invalidEmail' };
    if (password.length < MIN_PASSWORD) return { kind: 'shortPassword' };

    const reply = await this.transport.call(
      this.request('POST', '/auth/v1/token?grant_type=password', { email: address, password }),
    );
    if (reply.kind === 'offline') return { kind: 'offline' };
    const { status, body } = reply;
    if (status >= 200 && status <= 299) {
      const session = parseSession(body, this.now());
      return session === null ? { kind: 'failed', status } : { kind: 'signedIn', session };
    }
    if (errorCode(body) === 'email_not_confirmed') return { kind: 'unconfirmedEmail' };
    if (status === 429) return { kind: 'rateLimited' };
    if (status === 400 || status === 401) return { kind: 'wrongPassword' };
    return { kind: 'failed', status };
  }

  async signUp(email: string, password: string): Promise<AuthOutcome> {
    const address = validatedEmail(email);
    if (address === null) return { kind: 'invalidEmail' };
    if (password.length < MIN_PASSWORD) return { kind: 'shortPassword' };

    const reply = await this.transport.call(
      this.request('POST', '/auth/v1/signup', { email: address, password }),
    );
    if (reply.kind === 'offline') return { kind: 'offline' };
    const { status, body } = reply;
    if (status >= 200 && status <= 299) {
      // Supabase answers a confirmation-only sign-up with a bare user, no session.
      const session = parseSession(body, this.now());
      return session === null ? { kind: 'unconfirmedEmail' } : { kind: 'signedIn', session };
    }
    if (isDuplicateSignUp(body)) return { kind: 'duplicateSignUp' };
    if (errorCode(body) === 'email_not_confirmed') return { kind: 'unconfirmedEmail' };
    if (status === 429) return { kind: 'rateLimited' };
    return { kind: 'failed', status };
  }

  async refresh(refreshToken: string): Promise<AuthOutcome> {
    const reply = await this.transport.call(
      this.request('POST', '/auth/v1/token?grant_type=refresh_token', { refresh_token: refreshToken }),
    );
    if (reply.kind === 'offline') return { kind: 'offline' };
    const { status, body } = reply;
    if (status >= 200 && status <= 299) {
      const session = parseSession(body, this.now());
      return session === null ? { kind: 'expired' } : { kind: 'signedIn', session };
    }
    if (status === 429) return { kind: 'rateLimited' };
    if (status === 400 || status === 401) return { kind: 'expired' };
    return { kind: 'failed', status };
  }

  /** Best effort: a failed sign-out still clears the device's copy. */
  async signOut(accessToken: string): Promise<boolean> {
    const reply = await this.transport.call({
      method: 'POST',
      url: `${this.baseUrl}/auth/v1/logout`,
      headers: { ...this.headers(), Authorization: `Bearer ${accessToken}` },
      body: '{}',
    });
    return reply.kind !== 'offline';
  }

  private request(method: SyncRequest['method'], path: string, body: unknown): SyncRequest {
    return {
      method,
      url: `${this.baseUrl}${path}`,
      headers: this.headers(),
      body: JSON.stringify(body),
    };
  }

  private headers(): Record<string, string> {
    return { apikey: this.anonKey, 'Content-Type': 'application/json', Accept: 'application/json' };
  }
}

/** The one sentence Settings shows for each refusal. */
export function authSentence(outcome: AuthOutcome): string {
  switch (outcome.kind) {
    case 'signedIn':
      return 'Signed in.';
    case 'invalidEmail':
      return 'That does not look like an email address.';
    case 'shortPassword':
      return 'Use at least 8 characters for the password.';
    case 'wrongPassword':
      return 'That email and password do not match.';
    case 'unconfirmedEmail':
      return 'Confirm your email address first, then sign in.';
    case 'duplicateSignUp':
      return 'An account already uses that email address. Sign in instead.';
    case 'offline':
      return 'No connection. Your recipes stay on this device.';
    case 'expired':
      return 'Your sign-in expired. Sign in again.';
    case 'rateLimited':
      return 'Too many attempts. Wait a minute and try again.';
    case 'failed':
      return `The account server refused that (${outcome.status}). Try again.`;
  }
}

export type { SyncReply };
