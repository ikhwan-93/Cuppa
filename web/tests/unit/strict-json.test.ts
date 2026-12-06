import { describe, expect, test } from 'vitest';
import { parseStrictJson } from '@/core/strict-json';

const enc = new TextEncoder();

function bytes(text: string): Uint8Array {
  return enc.encode(text);
}

describe('parseStrictJson framing', () => {
  test('accepts a plain object', () => {
    const result = parseStrictJson(bytes('{"a":1,"b":[true,null,"x"]}'));
    expect(result).toEqual({ ok: true, value: { a: 1, b: [true, null, 'x'] } });
  });

  test('accepts a single UTF-8 BOM', () => {
    const withBom = new Uint8Array([0xef, 0xbb, 0xbf, ...bytes('{"a":1}')]);
    expect(parseStrictJson(withBom)).toEqual({ ok: true, value: { a: 1 } });
  });

  test('rejects two BOMs', () => {
    const twice = new Uint8Array([0xef, 0xbb, 0xbf, 0xef, 0xbb, 0xbf, ...bytes('{}')]);
    const result = parseStrictJson(twice);
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('invalid_json');
  });

  test('rejects duplicate object keys', () => {
    const result = parseStrictJson(bytes('{"id":"a","id":"b"}'));
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('invalid_json');
  });

  test('rejects escape-equivalent duplicate keys', () => {
    const result = parseStrictJson(bytes('{"id":"a","\\u0069d":"b"}'));
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('invalid_json');
  });

  test('rejects duplicate keys in a nested object', () => {
    const result = parseStrictJson(bytes('{"outer":{"k":1,"k":2}}'));
    expect(result.ok).toBe(false);
  });

  test('allows the same key in sibling objects', () => {
    const result = parseStrictJson(bytes('{"a":{"k":1},"b":{"k":2}}'));
    expect(result.ok).toBe(true);
  });

  test('rejects depth above 12', () => {
    const deep = `${'{"a":'.repeat(12)}1${'}'.repeat(12)}`;
    expect(parseStrictJson(bytes(deep)).ok).toBe(true);
    const tooDeep = `${'{"a":'.repeat(13)}1${'}'.repeat(13)}`;
    const result = parseStrictJson(bytes(tooDeep));
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('invalid_json');
  });

  test('rejects payloads above 2 MiB with too_large', () => {
    const filler = 'x'.repeat(2 * 1024 * 1024);
    const result = parseStrictJson(bytes(`{"a":"${filler}"}`));
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('too_large');
  });

  test('accepts a payload of exactly 2 MiB', () => {
    const prefix = '{"a":"';
    const suffix = '"}';
    const filler = 'x'.repeat(2 * 1024 * 1024 - prefix.length - suffix.length);
    const result = parseStrictJson(bytes(`${prefix}${filler}${suffix}`));
    expect(result.ok).toBe(true);
  });

  test('rejects malformed UTF-8', () => {
    const bad = new Uint8Array([0x7b, 0x22, 0x61, 0x22, 0x3a, 0x22, 0xff, 0x22, 0x7d]);
    const result = parseStrictJson(bad);
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('invalid_json');
  });

  test('rejects an unpaired surrogate escape', () => {
    const result = parseStrictJson(bytes('{"a":"\\ud800"}'));
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('invalid_json');
  });

  test('accepts a valid surrogate pair escape', () => {
    const result = parseStrictJson(bytes('{"a":"\\ud83d\\ude00"}'));
    expect(result).toEqual({ ok: true, value: { a: '\u{1F600}' } });
  });

  test('rejects NaN and Infinity literals', () => {
    expect(parseStrictJson(bytes('{"a":NaN}')).ok).toBe(false);
    expect(parseStrictJson(bytes('{"a":Infinity}')).ok).toBe(false);
    expect(parseStrictJson(bytes('{"a":-Infinity}')).ok).toBe(false);
  });

  test('rejects trailing content', () => {
    expect(parseStrictJson(bytes('{} {}')).ok).toBe(false);
    expect(parseStrictJson(bytes('{}x')).ok).toBe(false);
  });

  test('rejects an empty document', () => {
    expect(parseStrictJson(bytes('')).ok).toBe(false);
    expect(parseStrictJson(bytes('   ')).ok).toBe(false);
  });

  test('normalizes integral number nodes', () => {
    const result = parseStrictJson(bytes('{"a":1.0,"b":1e2}'));
    expect(result).toEqual({ ok: true, value: { a: 1, b: 100 } });
  });
});
