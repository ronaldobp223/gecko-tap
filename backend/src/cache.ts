interface CacheEntry<T> {
  value: T;
  expiresAt: number;
  storedAt: number;
}

export class TtlCache {
  private readonly store = new Map<string, CacheEntry<unknown>>();
  private hits = 0;
  private misses = 0;

  constructor(private readonly defaultTtlMs: number = 45_000) {}

  get<T>(key: string): T | null {
    const entry = this.store.get(key);
    if (!entry) {
      this.misses++;
      return null;
    }
    if (Date.now() > entry.expiresAt) {
      this.misses++;
      return null;
    }
    this.hits++;
    return entry.value as T;
  }

  getStale<T>(key: string): T | null {
    const entry = this.store.get(key);
    return entry ? (entry.value as T) : null;
  }

  set<T>(key: string, value: T, ttlMs?: number): void {
    const now = Date.now();
    this.store.set(key, {
      value,
      storedAt: now,
      expiresAt: now + (ttlMs ?? this.defaultTtlMs),
    });
  }

  async getOrLoad<T>(key: string, loader: () => Promise<T>, ttlMs?: number): Promise<T> {
    const fresh = this.get<T>(key);
    if (fresh !== null) return fresh;

    try {
      const value = await loader();
      this.set(key, value, ttlMs);
      return value;
    } catch (err) {
      const stale = this.getStale<T>(key);
      if (stale !== null) {
        return stale;
      }
      throw err;
    }
  }

  stats() {
    return {
      entries: this.store.size,
      hits: this.hits,
      misses: this.misses,
    };
  }
}
