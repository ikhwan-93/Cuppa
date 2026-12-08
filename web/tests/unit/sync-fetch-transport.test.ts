import { describe, expect, test } from 'vitest';
import { fetchTransport, type FetchLike } from '@/platform/sync/fetch-transport';
import type { SyncRequest } from '@/platform/sync/contracts';

function request(overrides: Partial<SyncRequest> = {}): SyncRequest {
  return {
    method: 'GET',
    url: 'https://example.test/rest/v1/cuppa_library',
    headers: { apikey: 'key' },
    ...overrides,
  };
}

describe('fetch transport', () => {
  test('passes the method, headers and body through and returns the text', async () => {
    const seen: Array<{ url: string; init: RequestInit }> = [];
    const fake: FetchLike = async (url, init) => {
      seen.push({ url, init: init ?? {} });
      return { status: 201, text: async () => '[{"revision":1}]' };
    };
    const reply = await fetchTransport(fake).call(request({ method: 'POST', body: '{"a":1}' }));
    expect(reply).toEqual({ kind: 'status', status: 201, body: '[{"revision":1}]' });
    expect(seen[0]?.init.method).toBe('POST');
    expect(seen[0]?.init.body).toBe('{"a":1}');
    expect((seen[0]?.init.headers as Record<string, string>).apikey).toBe('key');
  });

  test('a thrown fetch is offline, never a phantom status', async () => {
    const fake: FetchLike = async () => {
      throw new TypeError('Failed to fetch');
    };
    expect(await fetchTransport(fake).call(request())).toEqual({ kind: 'offline' });
  });

  test('a body that cannot be read is still a status, just empty', async () => {
    const fake: FetchLike = async () => ({
      status: 204,
      text: async () => {
        throw new Error('stream closed');
      },
    });
    expect(await fetchTransport(fake).call(request())).toEqual({ kind: 'status', status: 204, body: '' });
  });

  test('no fetch in the environment is offline', async () => {
    expect(await fetchTransport(null).call(request())).toEqual({ kind: 'offline' });
  });
});
