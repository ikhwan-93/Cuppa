import { describe, expect, test } from 'vitest';
import { SupabaseAuth, authSentence, validatedEmail, type AuthOutcome } from '@/platform/sync/auth';
import type { SyncRequest, SyncReply, SyncTransport } from '@/platform/sync/contracts';

class FakeTransport implements SyncTransport {
  readonly requests: SyncRequest[] = [];
  readonly replies: Array<(request: SyncRequest) => SyncReply> = [];
  async call(request: SyncRequest): Promise<SyncReply> {
    this.requests.push(request);
    const next = this.replies.shift();
    return next === undefined ? { kind: 'offline' } : next(request);
  }
  reply(status: number, body: string): void {
    this.replies.push(() => ({ kind: 'status', status, body }));
  }
}

const USER_ID = '600d1fa0-d7c0-48a8-b2d4-7147da14525f';

const SESSION_BODY = JSON.stringify({
  access_token: 'access-1',
  refresh_token: 'refresh-1',
  expires_in: 3600,
  user: { id: USER_ID, email: 'someone@example.com' },
});

function makeAuth(transport: FakeTransport, now = 1000): SupabaseAuth {
  return new SupabaseAuth({ transport, baseUrl: 'https://example.test', anonKey: 'key', now: () => now });
}

describe('email input', () => {
  test('trims a good address and rejects a malformed one', () => {
    expect(validatedEmail('  someone@example.com ')).toBe('someone@example.com');
    for (const bad of ['', 'someone', 'someone@', '@example.com', 'someone@example', 'a b@example.com']) {
      expect(validatedEmail(bad)).toBeNull();
    }
  });

  test('a malformed address spends no request', async () => {
    const transport = new FakeTransport();
    const outcome = await makeAuth(transport).signIn('not-an-address', 'longenough');
    expect(outcome.kind).toBe('invalidEmail');
    expect(transport.requests).toHaveLength(0);
  });

  test('a short password is refused before any request', async () => {
    const transport = new FakeTransport();
    const outcome = await makeAuth(transport).signIn('someone@example.com', 'short');
    expect(outcome.kind).toBe('shortPassword');
    expect(transport.requests).toHaveLength(0);
  });
});

describe('sign in', () => {
  test('keeps the session the server returned', async () => {
    const transport = new FakeTransport();
    transport.reply(200, SESSION_BODY);
    const outcome = await makeAuth(transport, 1000).signIn('someone@example.com', 'longenough');
    expect(outcome.kind).toBe('signedIn');
    if (outcome.kind !== 'signedIn') return;
    expect(outcome.session.userId).toBe(USER_ID);
    expect(outcome.session.accessToken).toBe('access-1');
    expect(outcome.session.refreshToken).toBe('refresh-1');
    expect(outcome.session.expiresAtEpochSeconds).toBe(4600);

    const request = transport.requests[0];
    expect(request?.method).toBe('POST');
    expect(request?.url).toBe('https://example.test/auth/v1/token?grant_type=password');
    expect(request?.headers.apikey).toBe('key');
    expect(request?.body).toContain('"password":"longenough"');
  });

  test('names each refusal', async () => {
    const cases: Array<[number, string, string]> = [
      [400, '{"error_code":"email_not_confirmed"}', 'unconfirmedEmail'],
      [400, '{"error_code":"invalid_credentials"}', 'wrongPassword'],
      [401, '{"error_code":"invalid_credentials"}', 'wrongPassword'],
      [429, '{"error_code":"over_request_rate_limit"}', 'rateLimited'],
      [500, '{}', 'failed'],
    ];
    for (const [status, body, expected] of cases) {
      const transport = new FakeTransport();
      transport.reply(status, body);
      const outcome = await makeAuth(transport).signIn('someone@example.com', 'longenough');
      expect(outcome.kind).toBe(expected);
    }
  });

  test('a transport failure is offline, not a refusal', async () => {
    const transport = new FakeTransport();
    transport.replies.push(() => ({ kind: 'offline' }));
    const outcome = await makeAuth(transport).signIn('someone@example.com', 'longenough');
    expect(outcome.kind).toBe('offline');
  });
});

describe('sign up', () => {
  test('a duplicate address is named', async () => {
    const transport = new FakeTransport();
    transport.reply(422, '{"error_code":"user_already_exists","msg":"User already registered"}');
    const outcome = await makeAuth(transport).signUp('someone@example.com', 'longenough');
    expect(outcome.kind).toBe('duplicateSignUp');
  });

  test('a confirmation-only sign-up is not signed in', async () => {
    const transport = new FakeTransport();
    transport.reply(200, JSON.stringify({ id: USER_ID, email: 'someone@example.com' }));
    const outcome = await makeAuth(transport).signUp('someone@example.com', 'longenough');
    expect(outcome.kind).toBe('unconfirmedEmail');
  });
});

describe('refresh', () => {
  test('a 429 is a wait that never ends the session', async () => {
    const transport = new FakeTransport();
    transport.reply(429, '{}');
    const outcome = await makeAuth(transport).refresh('refresh-1');
    expect(outcome.kind).toBe('rateLimited');
  });

  test('a refused refresh is expired', async () => {
    const transport = new FakeTransport();
    transport.reply(400, '{"error_code":"invalid_grant"}');
    const outcome = await makeAuth(transport).refresh('refresh-1');
    expect(outcome.kind).toBe('expired');
  });
});

describe('copy', () => {
  test('every outcome has its own sentence and none is empty', () => {
    const outcomes: AuthOutcome[] = [
      { kind: 'signedIn', session: { userId: USER_ID, email: '', accessToken: '', refreshToken: '', expiresAtEpochSeconds: 0 } },
      { kind: 'invalidEmail' },
      { kind: 'shortPassword' },
      { kind: 'wrongPassword' },
      { kind: 'unconfirmedEmail' },
      { kind: 'duplicateSignUp' },
      { kind: 'offline' },
      { kind: 'expired' },
      { kind: 'rateLimited' },
      { kind: 'failed', status: 500 },
    ];
    const sentences = outcomes.map((outcome) => authSentence(outcome));
    expect(new Set(sentences).size).toBe(outcomes.length);
    for (const sentence of sentences) expect(sentence.length).toBeGreaterThan(0);
  });
});
