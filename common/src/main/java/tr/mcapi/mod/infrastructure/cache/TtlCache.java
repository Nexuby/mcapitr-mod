package tr.mcapi.mod.infrastructure.cache;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

/**
 * Bounded LRU cache with per-call TTL, in-flight request de-duplication and stale-if-error.
 *
 * <p>Concurrent callers for the same key share one load. Each caller gets its own future; cancelling it never
 * affects other callers, and the underlying load is cancelled only when every caller has cancelled.
 */
public final class TtlCache<K, V> {
	private final Object lock = new Object();
	private final Clock clock;
	private final Map<K, CachedValue<V>> entries;
	private final Map<K, Load> loads = new HashMap<>();

	public TtlCache(int maxEntries, Clock clock) {
		if (maxEntries < 1) {
			throw new IllegalArgumentException("maxEntries must be positive");
		}
		this.clock = Objects.requireNonNull(clock, "clock");
		this.entries = new LinkedHashMap<>(16, 0.75f, true) {
			@Override
			protected boolean removeEldestEntry(Map.Entry<K, CachedValue<V>> eldest) {
				return size() > maxEntries;
			}
		};
	}

	/**
	 * Returns a fresh cached value, joins an in-flight load, or starts {@code loader}.
	 *
	 * @param ttl      how long a loaded value counts as fresh
	 * @param maxStale how long after expiry an old value may still be returned (flagged stale) when a load fails
	 */
	public CompletableFuture<CacheResult<V>> getOrLoad(K key, Duration ttl, Duration maxStale,
			Supplier<? extends CompletableFuture<V>> loader) {
		Objects.requireNonNull(key, "key");
		Objects.requireNonNull(ttl, "ttl");
		Objects.requireNonNull(maxStale, "maxStale");
		Objects.requireNonNull(loader, "loader");
		synchronized (lock) {
			Instant now = clock.instant();
			CachedValue<V> entry = entries.get(key);
			if (entry != null && now.isBefore(entry.storedAt.plus(ttl))) {
				return CompletableFuture.completedFuture(new CacheResult<>(entry.value, false, entry.storedAt));
			}
			Load load = loads.get(key);
			if (load == null) {
				load = new Load(key);
				loads.put(key, load);
				CompletableFuture<V> source;
				try {
					source = Objects.requireNonNull(loader.get(), "loader returned null");
				} catch (RuntimeException e) {
					loads.remove(key);
					return CompletableFuture.failedFuture(e);
				}
				load.source = source;
				Load started = load;
				source.whenComplete((value, error) -> finish(started, value, error, ttl, maxStale));
			}
			return load.newWaiter();
		}
	}

	public void invalidate(K key) {
		synchronized (lock) {
			entries.remove(key);
		}
	}

	public void clear() {
		synchronized (lock) {
			entries.clear();
		}
	}

	public int size() {
		synchronized (lock) {
			return entries.size();
		}
	}

	private void finish(Load load, V value, Throwable error, Duration ttl, Duration maxStale) {
		CacheResult<V> result = null;
		Throwable failure = null;
		synchronized (lock) {
			if (loads.get(load.key) == load) {
				loads.remove(load.key);
			}
			Instant now = clock.instant();
			if (error == null) {
				entries.put(load.key, new CachedValue<>(value, now));
				result = new CacheResult<>(value, false, now);
			} else {
				CachedValue<V> old = entries.get(load.key);
				boolean cancelled = unwrap(error) instanceof CancellationException;
				if (old != null && !cancelled && now.isBefore(old.storedAt.plus(ttl).plus(maxStale))) {
					result = new CacheResult<>(old.value, true, old.storedAt);
				} else {
					failure = error;
				}
			}
		}
		// Complete outside the lock: waiters may run caller code.
		if (failure != null) {
			load.shared.completeExceptionally(unwrap(failure));
		} else {
			load.shared.complete(result);
		}
	}

	private void onWaiterCancelled(Load load) {
		CompletableFuture<V> toCancel = null;
		synchronized (lock) {
			load.waiters--;
			if (load.waiters == 0 && !load.shared.isDone()) {
				if (loads.get(load.key) == load) {
					loads.remove(load.key);
				}
				toCancel = load.source;
			}
		}
		if (toCancel != null) {
			toCancel.cancel(true);
		}
	}

	private static Throwable unwrap(Throwable error) {
		Throwable current = error;
		while (current instanceof CompletionException && current.getCause() != null) {
			current = current.getCause();
		}
		return current;
	}

	private record CachedValue<V>(V value, Instant storedAt) {
	}

	private final class Load {
		final K key;
		final CompletableFuture<CacheResult<V>> shared = new CompletableFuture<>();
		CompletableFuture<V> source;
		/** Guarded by the cache lock. */
		int waiters;

		Load(K key) {
			this.key = key;
		}

		/** Must be called while holding the cache lock. */
		CompletableFuture<CacheResult<V>> newWaiter() {
			waiters++;
			CompletableFuture<CacheResult<V>> waiter = new CompletableFuture<>();
			shared.whenComplete((result, error) -> {
				if (error != null) {
					waiter.completeExceptionally(error);
				} else {
					waiter.complete(result);
				}
			});
			waiter.whenComplete((result, error) -> {
				if (waiter.isCancelled()) {
					onWaiterCancelled(this);
				}
			});
			return waiter;
		}
	}
}
