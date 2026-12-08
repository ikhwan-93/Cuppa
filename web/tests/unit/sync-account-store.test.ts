import { describe, expect, test } from 'vitest';
import { createAccountStore, type AccountStore } from '@/platform/sync/account-store';
import type { KeyValueStore } from '@/platform/storage';
import { ACCOUNT_KEY } from '@/platform/sync/account-file';
import type { SyncRequest, SyncReply, SyncTransport } from '@/platform/sync/contracts';
import { createLibraryStore, type LibraryStore } from '@/platform/library-store';
import type { LockManagerLike } from '@/platform/locks';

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

class MemoryStore implements KeyValueStore {
  readonly values = new Map<string, string>();
  getItem(key: string): string | null {
    return this.values.get(key) ?? null;
  }
  setItem(key: string, value: string): void {
    this.values.set(key, value);
  }
  removeItem(key: string): void {
    this.values.delete(key);
  }
}

const NoLocks: LockManagerLike = {
  async request(_name, _options, callback) {
    await callback({ name: 'x' });
  },
};

const SESSION_BODY = JSON.stringify({
  access_token: 'access-1',
  refresh_token: 'refresh-1',
  expires_in: 3600,
  user: { id: '600d1fa0-d7c0-48a8-b2d4-7147da14525f', email: 'someone@example.com' },
});

function makeStore(options: { configured?: boolean; store?: MemoryStore | null } = {}): {
  account: AccountStore;
  transport: FakeTransport;
  library: LibraryStore;
  memory: MemoryStore | null;
} {
  const transport = new FakeTransport();
  const memory = options.store === undefined ? new MemoryStore() : options.store;
  const library = createLibraryStore({
    store: memory,
    locks: NoLocks,
    curatedIds: ['latte'],
    now: () => new Date('2026-02-02T02:02:02.002Z'),
  });
  const configured = options.configured ?? true;
  const account = createAccountStore({
    store: memory,
    transport,
    baseUrl: configured ? 'https://example.test' : '',
    anonKey: configured ? 'key' : '',
    library,
    curatedIds: () => ['latte'],
  });
  return { account, transport, library, memory };
}

describe('account store state', () => {
  test('an unconfigured build says so and never shows a sign-in form', () => {
    const { account } = makeStore({ configured: false });
    const state = account.getState();
    expect(state.configured).toBe(false);
    expect(state.session).toBeNull();
    expect(state.statusText).toBe('Accounts are not configured in this build.');
  });

  test('signed out reads as staying on this device', () => {
    const { account } = makeStore();
    expect(account.getState().statusText).toBe('Your recipes stay on this device.');
  });

  test('the state snapshot is the same object until something changes', async () => {
    const { account, transport } = makeStore();
    const first = account.getState();
    expect(account.getState()).toBe(first);
    transport.reply(200, SESSION_BODY);
    transport.reply(200, '[]');
    transport.reply(201, '[{"revision":1}]');
    await account.signIn('someone@example.com', 'longenough');
    expect(account.getState()).not.toBe(first);
  });
});

describe('sign in', () => {
  test('signs in, merges quietly, and reports one line', async () => {
    const { account, transport, library } = makeStore();
    transport.reply(200, SESSION_BODY);
    transport.reply(200, '[]');
    transport.reply(201, '[{"revision":1}]');

    const outcome = await account.signIn('someone@example.com', 'longenough');
    expect(outcome.kind).toBe('signedIn');
    expect(account.getState().session?.userId).toBe('600d1fa0-d7c0-48a8-b2d4-7147da14525f');
    expect(account.getState().status).toBe('synced');
    expect(account.getState().statusText).toBe('Your recipes are in step with the account.');
    expect(library.getState().status).toBe('ready');
  });

  test('a refused sign-in keeps the device signed out and says why', async () => {
    const { account, transport } = makeStore();
    transport.reply(400, '{"error_code":"invalid_credentials"}');
    const outcome = await account.signIn('someone@example.com', 'wrongpassword');
    expect(outcome.kind).toBe('wrongPassword');
    expect(account.getState().session).toBeNull();
    expect(account.getState().message).toBe('That email and password do not match.');
  });

  test('a signed-in session survives a reload', async () => {
    const memory = new MemoryStore();
    const first = makeStore({ store: memory });
    first.transport.reply(200, SESSION_BODY);
    first.transport.reply(200, '[]');
    first.transport.reply(201, '[{"revision":1}]');
    await first.account.signIn('someone@example.com', 'longenough');

    const second = makeStore({ store: memory });
    expect(second.account.getState().session?.userId).toBe('600d1fa0-d7c0-48a8-b2d4-7147da14525f');
  });

  test('a merged remote record is written through the library store', async () => {
    const { account, transport, library } = makeStore();
    const remote = {
      revision: 4,
      library: {
        recipes: [
          {
            id: 'custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192',
            title: 'From the account',
            summary: 'A short bench note.',
            category: 'espresso',
            temperature: 'hot',
            doseGrams: 18,
            method: { yieldGrams: 36, waterTempCelsius: 93, shotTargetSeconds: 28 },
            preparation: ['Prepare.'],
            assembly: ['Serve.'],
            createdAt: '2026-01-02T03:04:05.006Z',
            updatedAt: '2026-01-02T03:04:05.006Z',
          },
        ],
        favoriteIds: [],
      },
    };
    transport.reply(200, SESSION_BODY);
    transport.reply(200, JSON.stringify([remote]));
    transport.reply(200, '[{"revision":5}]');
    await account.signIn('someone@example.com', 'longenough');
    expect(library.getState().library.recipes.map((r) => r.title)).toEqual(['From the account']);
  });
});

describe('sign out', () => {
  test('drops the session, keeps the recipes, and stops syncing', async () => {
    const { account, transport, library } = makeStore();
    transport.reply(200, SESSION_BODY);
    transport.reply(200, '[]');
    transport.reply(201, '[{"revision":1}]');
    await account.signIn('someone@example.com', 'longenough');

    transport.reply(204, '');
    await account.signOut();
    expect(account.getState().session).toBeNull();
    expect(account.getState().statusText).toBe('Signed out. Your recipes stay on this device.');
    expect(library.getState().library.revision).toBeGreaterThanOrEqual(0);
  });

  test('sign-out clears the stored tokens', async () => {
    const memory = new MemoryStore();
    const { account, transport } = makeStore({ store: memory });
    transport.reply(200, SESSION_BODY);
    transport.reply(200, '[]');
    transport.reply(201, '[{"revision":1}]');
    await account.signIn('someone@example.com', 'longenough');
    transport.reply(204, '');
    await account.signOut();
    expect(memory.values.get(ACCOUNT_KEY) ?? '').not.toContain('access-1');
  });
});

describe('push after a local write', () => {
  test('a favorite change is pushed once the account copy exists', async () => {
    const { account, transport } = makeStore();
    transport.reply(200, SESSION_BODY);
    transport.reply(200, '[]');
    transport.reply(201, '[{"revision":1}]');
    await account.signIn('someone@example.com', 'longenough');

    transport.reply(200, '[{"revision":2}]');
    await account.pushAfterLocalWrite();
    const push = transport.requests.at(-1);
    expect(push?.method).toBe('PATCH');
    expect(push?.url).toContain('revision=eq.1');
    expect(account.getState().status).toBe('synced');
  });

  test('a signed-out device makes no request', async () => {
    const { account, transport } = makeStore();
    await account.pushAfterLocalWrite();
    expect(transport.requests).toHaveLength(0);
  });
});

describe('refresh', () => {
  test('pulls and merges when signed in', async () => {
    const { account, transport } = makeStore();
    transport.reply(200, SESSION_BODY);
    transport.reply(200, '[]');
    transport.reply(201, '[{"revision":1}]');
    await account.signIn('someone@example.com', 'longenough');

    transport.reply(200, '[{"revision":1,"library":{"recipes":[],"favoriteIds":[]}}]');
    transport.reply(200, '[{"revision":2}]');
    await account.refresh();
    expect(transport.requests.at(-2)?.method).toBe('GET');
    expect(account.getState().status).toBe('synced');
  });

  test('a signed-out refresh does nothing', async () => {
    const { account, transport } = makeStore();
    await account.refresh();
    expect(transport.requests).toHaveLength(0);
  });
});
