export const TOKEN_KEY = 'kb.token';

type MiniStorage = Pick<Storage, 'getItem' | 'setItem' | 'removeItem'>;

export function createTokenStore(storage: MiniStorage) {
  return {
    get(): string | null {
      return storage.getItem(TOKEN_KEY);
    },
    set(token: string): void {
      storage.setItem(TOKEN_KEY, token);
    },
    clear(): void {
      storage.removeItem(TOKEN_KEY);
    },
  };
}

const memoryData = new Map<string, string>();
const memoryStorage: MiniStorage = {
  getItem: (key: string) => memoryData.get(key) ?? null,
  setItem: (key: string, value: string) => { memoryData.set(key, value); },
  removeItem: (key: string) => { memoryData.delete(key); },
};

export const tokenStore = typeof localStorage !== 'undefined'
  ? createTokenStore(localStorage)
  : createTokenStore(memoryStorage);

export function tokenToHeader(token: string | null): string | null {
  return token ? `Bearer ${token}` : null;
}
