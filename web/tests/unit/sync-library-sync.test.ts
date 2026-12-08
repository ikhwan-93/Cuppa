import { beforeEach, describe, expect, test } from 'vitest';
import { LibrarySync } from '@/platform/sync/library-sync';
import type { AccountSession, SyncRequest, SyncReply, SyncTransport } from '@/platform/sync/contracts';
import { EMPTY_SYNC_STATE, type SyncState } from '@/platform/sync/contracts';
import type { LibraryRecord } from '@/core/library';
import type { CustomRecipe } from '@/core/model';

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
const BASE = '2026-01-02T03:04:05.006Z';

const A = 'custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192';

function recipe(id: string, updatedAt = BASE): CustomRecipe {
  return {
    id,
    title: id,
    summary: 'A short bench note.',
    category: 'espresso',
    temperature: 'hot',
    doseGrams: 18,
    method: { yieldGrams: 36, waterTempCelsius: 93, shotTargetSeconds: 28 },
    preparation: ['Prepare.'],
    assembly: ['Serve.'],
    createdAt: BASE,
    updatedAt,
  };
}

interface Harness {
  transport: FakeTransport;
  sync: LibrarySync;
  written: SyncState[];
  applied: LibraryRecord[];
  library: LibraryRecord;
  session: AccountSession | null;
}

function session(accessToken = 'access-1'): AccountSession {
  return {
    userId: USER_ID,
    email: 'someone@example.com',
    accessToken,
    refreshToken: 'refresh-1',
    expiresAtEpochSeconds: 9999999999,
  };
}

function makeHarness(options: { library?: LibraryRecord; state?: SyncState; configured?: boolean } = {}): Harness {
  const transport = new FakeTransport();
  const harness: Harness = {
    transport,
    sync: undefined as unknown as LibrarySync,
    written: [],
    applied: [],
    library: options.library ?? { revision: 2, recipes: [], favoriteIds: [] },
    session: session(),
  };
  let state = options.state ?? EMPTY_SYNC_STATE;
  const configured = options.configured ?? true;
  harness.sync = new LibrarySync({
    transport,
    baseUrl: configured ? 'https://example.test' : '',
    anonKey: configured ? 'key' : '',
    session: () => harness.session,
    replaceSession: (next) => {
      harness.session = next;
    },
    readLibrary: () => harness.library,
    applyMerge: (merged) => {
      harness.applied.push(merged);
      harness.library = merged;
      return true;
    },
    readState: () => state,
    writeState: (next) => {
      harness.written.push(next);
      state = next;
    },
    curatedIds: () => ['latte'],
  });
  return harness;
}

describe('pushAfterLocalWrite', () => {
  test('an unconfigured build makes no request', async () => {
    const harness = makeHarness({ configured: false });
    const status = await harness.sync.pushAfterLocalWrite();
    expect(status).toBe('unavailable');
    expect(harness.transport.requests).toHaveLength(0);
  });

  test('no session is signed out', async () => {
    const harness = makeHarness();
    harness.session = null;
    expect(await harness.sync.pushAfterLocalWrite()).toBe('signedOut');
  });

  test('with no account copy yet it falls back to the arrival cycle', async () => {
    const harness = makeHarness();
    harness.transport.reply(200, '[]');
    harness.transport.reply(201, '[{"revision":1}]');
    expect(await harness.sync.pushAfterLocalWrite()).toBe('synced');
    expect(harness.transport.requests[0]?.method).toBe('GET');
  });

  test('a save is pushed with the revision the device last saw', async () => {
    const harness = makeHarness({
      library: { revision: 5, recipes: [recipe(A)], favoriteIds: [A] },
      state: { syncedIds: [A], remoteRevision: 4, hasAccountCopy: true },
    });
    harness.transport.reply(200, '[{"revision":5}]');
    expect(await harness.sync.pushAfterLocalWrite()).toBe('synced');

    const push = harness.transport.requests[0];
    expect(push?.method).toBe('PATCH');
    expect(push?.url).toBe('https://example.test/rest/v1/cuppa_library?revision=eq.4');
    expect(push?.headers.Prefer).toBe('return=representation');
    const body = JSON.parse(push?.body ?? '{}') as { revision: number; library: LibraryRecord };
    expect(body.revision).toBe(5);
    expect(body.library.recipes.map((r) => r.id)).toEqual([A]);
    expect(body.library.favoriteIds).toEqual([A]);
    expect(harness.written.at(-1)).toEqual({
      syncedIds: [A],
      remoteRevision: 5,
      hasAccountCopy: true,
    });
  });

  test('a refused write is not an error: the local write stands', async () => {
    const harness = makeHarness({
      library: { revision: 5, recipes: [recipe(A)], favoriteIds: [] },
      state: { syncedIds: [], remoteRevision: 4, hasAccountCopy: true },
    });
    harness.transport.reply(200, '[]');
    expect(await harness.sync.pushAfterLocalWrite()).toBe('notOnAccount');
    expect(harness.written).toHaveLength(0);
  });

  test('a network failure keeps the change local and says so', async () => {
    const harness = makeHarness({
      library: { revision: 5, recipes: [recipe(A)], favoriteIds: [] },
      state: { syncedIds: [], remoteRevision: 4, hasAccountCopy: true },
    });
    harness.transport.replies.push(() => ({ kind: 'offline' }));
    expect(await harness.sync.pushAfterLocalWrite()).toBe('offline');
  });
});

describe('syncOnArrival', () => {
  beforeEach(() => {
    // Each test builds its own harness.
  });

  test('an empty account gets the device library pushed with its owner', async () => {
    const harness = makeHarness({
      library: { revision: 1, recipes: [recipe(A)], favoriteIds: [] },
    });
    harness.transport.reply(200, '[]');
    harness.transport.reply(201, '[{"revision":1}]');
    expect(await harness.sync.syncOnArrival()).toBe('synced');

    const pull = harness.transport.requests[0];
    expect(pull?.method).toBe('GET');
    expect(pull?.url).toBe('https://example.test/rest/v1/cuppa_library?select=library,revision');

    const push = harness.transport.requests[1];
    expect(push?.method).toBe('POST');
    expect(push?.url).toBe('https://example.test/rest/v1/cuppa_library');
    const body = JSON.parse(push?.body ?? '{}') as {
      user_id?: string;
      revision: number;
      library: { recipes: { id: string }[] };
    };
    expect(body.user_id).toBe(USER_ID);
    expect(body.revision).toBe(1);
    expect(body.library.recipes.map((r) => r.id)).toEqual([A]);
    // The merge equals the device copy, so no write happened: the revision did
    // not churn before the push.
    expect(harness.applied).toHaveLength(0);
    expect(harness.library.revision).toBe(1);
  });

  test('a stale revision pulls again and retries once', async () => {
    const row = '[{"revision":4,"library":{"recipes":[],"favoriteIds":[]}}]';
    const harness = makeHarness({
      library: { revision: 2, recipes: [recipe(A)], favoriteIds: [] },
      state: { syncedIds: [], remoteRevision: 0, hasAccountCopy: false },
    });
    harness.transport.reply(200, row);
    harness.transport.reply(200, '[]');
    harness.transport.reply(200, row);
    harness.transport.reply(200, '[{"revision":5}]');
    expect(await harness.sync.syncOnArrival()).toBe('synced');

    expect(harness.transport.requests).toHaveLength(4);
    expect(harness.transport.requests[2]?.url).toBe(
      'https://example.test/rest/v1/cuppa_library?select=library,revision',
    );
    expect(harness.transport.requests[3]?.url).toContain('revision=eq.4');
  });

  test('a second refusal is reported, not retried forever', async () => {
    const row = '[{"revision":4,"library":{"recipes":[],"favoriteIds":[]}}]';
    const harness = makeHarness({
      library: { revision: 2, recipes: [recipe(A)], favoriteIds: [] },
    });
    harness.transport.reply(200, row);
    harness.transport.reply(200, '[]');
    harness.transport.reply(200, row);
    harness.transport.reply(200, '[]');
    expect(await harness.sync.syncOnArrival()).toBe('notOnAccount');
  });

  test('the remote later edit replaces the device copy and is written', async () => {
    const mine = recipe(A, '2026-01-01T00:00:00.000Z');
    const theirs = { ...recipe(A, '2026-06-01T00:00:00.000Z'), title: 'Their edit' };
    const row = JSON.stringify([{ revision: 9, library: { recipes: [theirs], favoriteIds: [] } }]);
    const harness = makeHarness({ library: { revision: 1, recipes: [mine], favoriteIds: [] } });
    harness.transport.reply(200, row);
    harness.transport.reply(200, '[{"revision":10}]');
    expect(await harness.sync.syncOnArrival()).toBe('synced');
    expect(harness.applied[0]?.recipes[0]?.title).toBe('Their edit');
    expect(harness.written.at(-1)).toEqual({ syncedIds: [A], remoteRevision: 10, hasAccountCopy: true });
  });

  test('a record this build cannot validate refuses the pull', async () => {
    const bad = JSON.stringify([{ revision: 3, library: { recipes: [{ id: 'nope' }], favoriteIds: [] } }]);
    const harness = makeHarness();
    harness.transport.reply(200, bad);
    expect(await harness.sync.syncOnArrival()).toBe('notOnAccount');
    expect(harness.applied).toHaveLength(0);
  });

  test('a 401 refreshes once and repeats the request', async () => {
    const harness = makeHarness();
    harness.transport.reply(401, '{}');
    harness.transport.reply(200, JSON.stringify({
      access_token: 'access-2',
      refresh_token: 'refresh-2',
      expires_in: 3600,
      user: { id: USER_ID, email: 'someone@example.com' },
    }));
    harness.transport.reply(200, '[]');
    harness.transport.reply(201, '[{"revision":1}]');
    expect(await harness.sync.syncOnArrival()).toBe('synced');
    expect(harness.session?.accessToken).toBe('access-2');
    expect(harness.transport.requests[2]?.headers.Authorization).toBe('Bearer access-2');
  });

  test('a rate-limited refresh keeps the session and reports offline', async () => {
    const harness = makeHarness();
    harness.transport.reply(401, '{}');
    harness.transport.reply(429, '{}');
    expect(await harness.sync.syncOnArrival()).toBe('offline');
    expect(harness.session).not.toBeNull();
  });

  test('a refused refresh signs out and leaves the device library alone', async () => {
    const original = { revision: 2, recipes: [recipe(A)], favoriteIds: [] };
    const harness = makeHarness({ library: original });
    harness.transport.reply(401, '{}');
    harness.transport.reply(400, '{"error_code":"invalid_grant"}');
    expect(await harness.sync.syncOnArrival()).toBe('signedOut');
    expect(harness.session).toBeNull();
    expect(harness.applied).toHaveLength(0);
    expect(harness.library).toEqual(original);
  });

  test('an unconfigured build reports unavailable and writes nothing', async () => {
    const harness = makeHarness({ configured: false });
    expect(await harness.sync.syncOnArrival()).toBe('unavailable');
    expect(harness.written).toHaveLength(0);
  });
});

describe('signOut', () => {
  test('drops the session and never touches the library', async () => {
    const harness = makeHarness({ library: { revision: 2, recipes: [recipe(A)], favoriteIds: [] } });
    harness.transport.reply(204, '');
    await harness.sync.signOut();
    expect(harness.session).toBeNull();
    expect(harness.library.recipes.map((r) => r.id)).toEqual([A]);
    expect(harness.transport.requests[0]?.url).toBe('https://example.test/auth/v1/logout');
  });
});
