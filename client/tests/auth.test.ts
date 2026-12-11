import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createTokenStore, tokenToHeader } from '../src/stores/auth.ts';

function memoryStorage(): Pick<Storage, 'getItem' | 'setItem' | 'removeItem'> {
  const data = new Map<string, string>();
  return {
    getItem: (key: string) => data.get(key) ?? null,
    setItem: (key: string, value: string) => { data.set(key, value); },
    removeItem: (key: string) => { data.delete(key); },
  };
}

test('token store round trips and clears', () => {
  const store = createTokenStore(memoryStorage());
  assert.equal(store.get(), null);
  store.set('jwt-1');
  assert.equal(store.get(), 'jwt-1');
  store.clear();
  assert.equal(store.get(), null);
});

test('tokenToHeader builds Bearer header only with token', () => {
  assert.equal(tokenToHeader('jwt-1'), 'Bearer jwt-1');
  assert.equal(tokenToHeader(null), null);
});
