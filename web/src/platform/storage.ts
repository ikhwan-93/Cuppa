import { parseStrictJson } from '../core/strict-json';
import { isCuratedId, isCustomId, validateCustomRecipe } from '../core/validate';
import { isSessionSnapshot, type SessionSnapshot } from '../core/timer';
import type { LibraryRecord } from '../core/library';
import type { CustomRecipe } from '../core/model';

export const LIBRARY_KEY = 'cuppa.library.v1';
export const SETTINGS_KEY = 'cuppa.settings.v1';
export const SESSION_KEY = 'cuppa.session.v1';

export interface KeyValueStore {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
  removeItem(key: string): void;
}

export type ReadOutcome<T> =
  | { kind: 'ok'; value: T }
  | { kind: 'empty' }
  | { kind: 'corrupt'; raw: string }
  | { kind: 'unavailable' };

export type WriteOutcome =
  | { ok: true }
  | { ok: false; code: 'unavailable' | 'quota_exceeded' | 'storage_failed' };

export interface Settings {
  sound: boolean;
}

export const DEFAULT_SETTINGS: Settings = { sound: true };

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function readRaw(store: KeyValueStore | null, key: string): ReadOutcome<string> {
  if (store === null) return { kind: 'unavailable' };
  let raw: string | null;
  try {
    raw = store.getItem(key);
  } catch {
    return { kind: 'unavailable' };
  }
  if (raw === null) return { kind: 'empty' };
  return { kind: 'ok', value: raw };
}

function parseJson(raw: string): unknown | null {
  const result = parseStrictJson(new TextEncoder().encode(raw));
  return result.ok ? result.value : null;
}

export function parseLibraryRecord(raw: string): LibraryRecord | null {
  const parsed = parseJson(raw);
  if (!isPlainObject(parsed)) return null;

  const revision = parsed.revision;
  if (typeof revision !== 'number' || !Number.isInteger(revision) || revision < 0) return null;
  if (!Array.isArray(parsed.recipes) || !Array.isArray(parsed.favoriteIds)) return null;

  const recipes: CustomRecipe[] = [];
  const recipeIds = new Set<string>();
  for (const candidate of parsed.recipes) {
    const validated = validateCustomRecipe(candidate);
    if (!validated.ok) return null;
    if (recipeIds.has(validated.value.id)) return null;
    recipeIds.add(validated.value.id);
    recipes.push(validated.value);
  }

  const favoriteIds: string[] = [];
  const seenFavorites = new Set<string>();
  for (const id of parsed.favoriteIds) {
    if (typeof id !== 'string' || (!isCuratedId(id) && !isCustomId(id))) return null;
    if (seenFavorites.has(id)) return null;
    seenFavorites.add(id);
    favoriteIds.push(id);
  }

  return { revision, recipes, favoriteIds };
}

export function readLibrary(store: KeyValueStore | null): ReadOutcome<LibraryRecord> {
  const raw = readRaw(store, LIBRARY_KEY);
  if (raw.kind !== 'ok') return raw;
  const record = parseLibraryRecord(raw.value);
  if (record === null) return { kind: 'corrupt', raw: raw.value };
  return { kind: 'ok', value: record };
}

function classifyWriteError(error: unknown): 'quota_exceeded' | 'storage_failed' {
  if (typeof error === 'object' && error !== null) {
    const name = (error as { name?: unknown }).name;
    const code = (error as { code?: unknown }).code;
    if (name === 'QuotaExceededError' || name === 'NS_ERROR_DOM_QUOTA_REACHED') return 'quota_exceeded';
    if (code === 22 || code === 1014) return 'quota_exceeded';
  }
  return 'storage_failed';
}

function writeRaw(store: KeyValueStore | null, key: string, value: string): WriteOutcome {
  if (store === null) return { ok: false, code: 'unavailable' };
  try {
    store.setItem(key, value);
    return { ok: true };
  } catch (error) {
    return { ok: false, code: classifyWriteError(error) };
  }
}

export function writeLibrary(store: KeyValueStore | null, record: LibraryRecord): WriteOutcome {
  return writeRaw(store, LIBRARY_KEY, JSON.stringify(record));
}

export function clearLibrary(store: KeyValueStore | null): WriteOutcome {
  if (store === null) return { ok: false, code: 'unavailable' };
  try {
    store.removeItem(LIBRARY_KEY);
    return { ok: true };
  } catch {
    return { ok: false, code: 'storage_failed' };
  }
}

export function readSettings(store: KeyValueStore | null): ReadOutcome<Settings> {
  const raw = readRaw(store, SETTINGS_KEY);
  if (raw.kind !== 'ok') return raw;
  const parsed = parseJson(raw.value);
  if (!isPlainObject(parsed)) return { kind: 'corrupt', raw: raw.value };
  // A stored `theme` from an older build is read and discarded: the app has one
  // appearance now, so it is not validated and never breaks a returning user.
  const { sound } = parsed;
  if (typeof sound !== 'boolean') {
    return { kind: 'corrupt', raw: raw.value };
  }
  return { kind: 'ok', value: { sound } };
}

export function writeSettings(store: KeyValueStore | null, settings: Settings): WriteOutcome {
  return writeRaw(store, SETTINGS_KEY, JSON.stringify(settings));
}

export function readSession(store: KeyValueStore | null): ReadOutcome<SessionSnapshot> {
  const raw = readRaw(store, SESSION_KEY);
  if (raw.kind !== 'ok') return raw;
  const parsed = parseJson(raw.value);
  if (!isSessionSnapshot(parsed)) return { kind: 'corrupt', raw: raw.value };
  return { kind: 'ok', value: parsed };
}

export function writeSession(store: KeyValueStore | null, snapshot: SessionSnapshot): WriteOutcome {
  return writeRaw(store, SESSION_KEY, JSON.stringify(snapshot));
}

export function clearSession(store: KeyValueStore | null): WriteOutcome {
  if (store === null) return { ok: false, code: 'unavailable' };
  try {
    store.removeItem(SESSION_KEY);
    return { ok: true };
  } catch {
    return { ok: false, code: 'storage_failed' };
  }
}

/** Browser storage access that never throws, so SSR and blocked storage are safe. */
export function getBrowserStore(): KeyValueStore | null {
  if (typeof window === 'undefined') return null;
  try {
    const storage = window.localStorage;
    const probe = '__cuppa_probe__';
    storage.setItem(probe, '1');
    storage.removeItem(probe);
    return storage;
  } catch {
    return null;
  }
}
