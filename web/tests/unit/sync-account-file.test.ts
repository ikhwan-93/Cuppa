import { describe, expect, test } from 'vitest';
import {
  ACCOUNT_KEY,
  createAccountFile,
  type AccountFile,
} from '@/platform/sync/account-file';
import type { KeyValueStore } from '@/platform/storage';
import type { AccountSession, SyncState } from '@/platform/sync/contracts';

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

const SESSION: AccountSession = {
  userId: '600d1fa0-d7c0-48a8-b2d4-7147da14525f',
  email: 'someone@example.com',
  accessToken: 'a',
  refreshToken: 'r',
  expiresAtEpochSeconds: 1,
};

const STATE: SyncState = { syncedIds: ['custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192'], remoteRevision: 7, hasAccountCopy: true };

function makeFile(values = new Map<string, string>()): { file: AccountFile; store: MemoryStore } {
  const store = new MemoryStore();
  store.values = values;
  return { file: createAccountFile(store), store };
}

describe('account file', () => {
  test('starts with no session and an empty arrival state', () => {
    const { file } = makeFile();
    expect(file.session()).toBeNull();
    expect(file.state()).toEqual({ syncedIds: [], remoteRevision: 0, hasAccountCopy: false });
  });

  test('keeps the session and the arrival state apart from settings and the library', () => {
    const { file, store } = makeFile();
    file.replace(SESSION);
    file.write(STATE);
    expect(file.session()).toEqual(SESSION);
    expect(file.state()).toEqual(STATE);
    expect([...store.values.keys()]).toEqual([ACCOUNT_KEY]);
  });

  test('writing the arrival state keeps the session', () => {
    const { file } = makeFile();
    file.replace(SESSION);
    file.write(STATE);
    expect(file.session()).toEqual(SESSION);
  });

  test('sign-out drops the session and the arrival state together', () => {
    const { file, store } = makeFile();
    file.replace(SESSION);
    file.write(STATE);
    file.clear();
    expect(file.session()).toBeNull();
    expect(file.state()).toEqual({ syncedIds: [], remoteRevision: 0, hasAccountCopy: false });
    const text = store.values.get(ACCOUNT_KEY) ?? '';
    expect(text).not.toContain('accessToken');
    expect(text).not.toContain('"a"');
  });

  test('an unreadable file reads as signed out and is not rewritten on read', () => {
    const values = new Map<string, string>([[ACCOUNT_KEY, '{"session":']]);
    const { file, store } = makeFile(values);
    expect(file.session()).toBeNull();
    expect(file.state()).toEqual({ syncedIds: [], remoteRevision: 0, hasAccountCopy: false });
    expect(store.values.get(ACCOUNT_KEY)).toBe('{"session":');
  });

  test('a session with a missing field is refused rather than half-read', () => {
    const values = new Map<string, string>([[ACCOUNT_KEY, JSON.stringify({ session: { userId: 'u' }, state: null })]]);
    const { file } = makeFile(values);
    expect(file.session()).toBeNull();
  });

  test('unavailable storage keeps the session in memory for this visit', () => {
    const file = createAccountFile(null);
    file.replace(SESSION);
    expect(file.session()).toEqual(SESSION);
    file.clear();
    expect(file.session()).toBeNull();
  });
});
