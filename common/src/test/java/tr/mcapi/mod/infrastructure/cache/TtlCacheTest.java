package tr.mcapi.mod.infrastructure.cache;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import tr.mcapi.mod.testsupport.MutableClock;

class TtlCacheTest {
	private static final Duration TTL = Duration.ofSeconds(60);
	private static final Duration MAX_STALE = Duration.ofMinutes(30);

	private final MutableClock clock = MutableClock.atEpochSecond(2_000_000);
	private final AtomicInteger loads = new AtomicInteger();

	private CompletableFuture<String> load(String value) {
		loads.incrementAndGet();
		return CompletableFuture.completedFuture(value);
	}

	@Test
	void returnsFreshValueWithoutReloading() throws Exception {
		TtlCache<String, String> cache = new TtlCache<>(10, clock);
		assertEquals("a", cache.getOrLoad("k", TTL, MAX_STALE, () -> load("a")).get().value());
		clock.advance(Duration.ofSeconds(59));
		CacheResult<String> second = cache.getOrLoad("k", TTL, MAX_STALE, () -> load("b")).get();
		assertEquals("a", second.value());
		assertFalse(second.stale());
		assertEquals(1, loads.get());
	}

	@Test
	void reloadsAfterExpiry() throws Exception {
		TtlCache<String, String> cache = new TtlCache<>(10, clock);
		cache.getOrLoad("k", TTL, MAX_STALE, () -> load("a")).get();
		clock.advance(Duration.ofSeconds(60));
		assertEquals("b", cache.getOrLoad("k", TTL, MAX_STALE, () -> load("b")).get().value());
		assertEquals(2, loads.get());
	}

	@Test
	void evictsLeastRecentlyUsed() throws Exception {
		TtlCache<String, String> cache = new TtlCache<>(2, clock);
		cache.getOrLoad("a", TTL, MAX_STALE, () -> load("A")).get();
		cache.getOrLoad("b", TTL, MAX_STALE, () -> load("B")).get();
		cache.getOrLoad("a", TTL, MAX_STALE, () -> load("A2")).get(); // touch a
		cache.getOrLoad("c", TTL, MAX_STALE, () -> load("C")).get(); // evicts b
		assertEquals(2, cache.size());
		assertEquals("A", cache.getOrLoad("a", TTL, MAX_STALE, () -> load("A3")).get().value());
		assertEquals("B2", cache.getOrLoad("b", TTL, MAX_STALE, () -> load("B2")).get().value());
		assertEquals(4, loads.get());
	}

	@Test
	void deduplicatesConcurrentLoads() throws Exception {
		TtlCache<String, String> cache = new TtlCache<>(10, clock);
		CompletableFuture<String> source = new CompletableFuture<>();
		CompletableFuture<CacheResult<String>> first = cache.getOrLoad("k", TTL, MAX_STALE, () -> {
			loads.incrementAndGet();
			return source;
		});
		CompletableFuture<CacheResult<String>> second = cache.getOrLoad("k", TTL, MAX_STALE, () -> load("other"));
		assertFalse(first.isDone());
		source.complete("shared");
		assertEquals("shared", first.get().value());
		assertEquals("shared", second.get().value());
		assertEquals(1, loads.get());
	}

	@Test
	void cancellingOneWaiterKeepsTheSharedLoad() throws Exception {
		TtlCache<String, String> cache = new TtlCache<>(10, clock);
		CompletableFuture<String> source = new CompletableFuture<>();
		CompletableFuture<CacheResult<String>> first = cache.getOrLoad("k", TTL, MAX_STALE, () -> source);
		CompletableFuture<CacheResult<String>> second = cache.getOrLoad("k", TTL, MAX_STALE, () -> load("x"));
		first.cancel(true);
		assertFalse(source.isCancelled());
		source.complete("v");
		assertEquals("v", second.get().value());
	}

	@Test
	void cancellingAllWaitersCancelsTheLoad() {
		TtlCache<String, String> cache = new TtlCache<>(10, clock);
		CompletableFuture<String> source = new CompletableFuture<>();
		CompletableFuture<CacheResult<String>> first = cache.getOrLoad("k", TTL, MAX_STALE, () -> source);
		CompletableFuture<CacheResult<String>> second = cache.getOrLoad("k", TTL, MAX_STALE, () -> load("x"));
		first.cancel(true);
		second.cancel(true);
		assertTrue(source.isCancelled());
		// A new caller starts a fresh load instead of joining the cancelled one.
		CompletableFuture<CacheResult<String>> third = cache.getOrLoad("k", TTL, MAX_STALE, () -> load("fresh"));
		assertEquals("fresh", third.join().value());
	}

	@Test
	void servesStaleValueWhenReloadFails() throws Exception {
		TtlCache<String, String> cache = new TtlCache<>(10, clock);
		cache.getOrLoad("k", TTL, MAX_STALE, () -> load("old")).get();
		clock.advance(Duration.ofMinutes(5));
		CacheResult<String> result = cache.getOrLoad("k", TTL, MAX_STALE,
				() -> CompletableFuture.failedFuture(new IllegalStateException("boom"))).get();
		assertEquals("old", result.value());
		assertTrue(result.stale());
		assertEquals(clock.instant().minus(Duration.ofMinutes(5)), result.storedAt());
	}

	@Test
	void failsWhenStaleValueIsTooOld() {
		TtlCache<String, String> cache = new TtlCache<>(10, clock);
		cache.getOrLoad("k", TTL, MAX_STALE, () -> load("old")).join();
		clock.advance(TTL.plus(MAX_STALE));
		IllegalStateException boom = new IllegalStateException("boom");
		CompletableFuture<CacheResult<String>> result = cache.getOrLoad("k", TTL, MAX_STALE,
				() -> CompletableFuture.failedFuture(boom));
		ExecutionException e = assertThrows(ExecutionException.class, result::get);
		assertSame(boom, e.getCause());
	}

	@Test
	void failsWithoutCachedValueAndDoesNotCacheFailures() throws Exception {
		TtlCache<String, String> cache = new TtlCache<>(10, clock);
		CompletableFuture<CacheResult<String>> failed = cache.getOrLoad("k", TTL, MAX_STALE,
				() -> CompletableFuture.failedFuture(new IllegalStateException("boom")));
		assertThrows(ExecutionException.class, failed::get);
		assertEquals("ok", cache.getOrLoad("k", TTL, MAX_STALE, () -> load("ok")).get().value());
	}

	@Test
	void loaderThatThrowsSynchronouslyFails() {
		TtlCache<String, String> cache = new TtlCache<>(10, clock);
		CompletableFuture<CacheResult<String>> result = cache.getOrLoad("k", TTL, MAX_STALE, () -> {
			throw new IllegalArgumentException("bad");
		});
		assertThrows(ExecutionException.class, result::get);
		assertEquals("next", cache.getOrLoad("k", TTL, MAX_STALE, () -> load("next")).join().value());
	}
}
