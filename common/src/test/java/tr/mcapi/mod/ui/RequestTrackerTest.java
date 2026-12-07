package tr.mcapi.mod.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.infrastructure.cache.CacheResult;

class RequestTrackerTest {
	/** Collects UI tasks so the test decides when the "UI thread" runs them. */
	private final ArrayDeque<Runnable> uiQueue = new ArrayDeque<>();
	private final RequestTracker<String> tracker = new RequestTracker<>(uiQueue::add);
	private final List<LoadState<String>> states = new ArrayList<>();

	private void runUi() {
		Runnable task;
		while ((task = uiQueue.poll()) != null) {
			task.run();
		}
	}

	@Test
	void reportsLoadingThenLoadedOnUiThread() {
		CompletableFuture<CacheResult<String>> future = new CompletableFuture<>();
		tracker.start(() -> future, states::add);
		assertInstanceOf(LoadState.Loading.class, states.get(0));
		future.complete(new CacheResult<>("value", true, Instant.EPOCH));
		assertEquals(1, states.size(), "nothing is delivered until the UI thread runs");
		runUi();
		assertInstanceOf(LoadState.Loaded.class, states.get(1));
		LoadState.Loaded<String> loaded = (LoadState.Loaded<String>) states.get(1);
		assertEquals("value", loaded.value());
		assertTrue(loaded.stale());
		assertFalse(tracker.isRunning());
	}

	@Test
	void supersededResultIsDroppedAndOldRequestCancelled() {
		CompletableFuture<CacheResult<String>> first = new CompletableFuture<>();
		CompletableFuture<CacheResult<String>> second = new CompletableFuture<>();
		tracker.start(() -> first, states::add);
		tracker.start(() -> second, states::add);
		assertTrue(first.isCancelled());
		second.complete(new CacheResult<>("new", false, Instant.EPOCH));
		runUi();
		assertEquals(3, states.size());
		assertEquals("new", ((LoadState.Loaded<String>) states.get(2)).value());
	}

	@Test
	void cancelDropsLateResult() {
		CompletableFuture<CacheResult<String>> future = new CompletableFuture<>();
		tracker.start(() -> future, states::add);
		tracker.cancel();
		future.complete(new CacheResult<>("late", false, Instant.EPOCH));
		runUi();
		assertEquals(1, states.size(), "only the initial Loading state");
	}

	@Test
	void failureIsMappedToApiException() {
		tracker.start(() -> CompletableFuture.failedFuture(new java.net.ConnectException("refused")), states::add);
		runUi();
		assertInstanceOf(LoadState.Failed.class, states.get(1));
		LoadState.Failed<String> failed = (LoadState.Failed<String>) states.get(1);
		assertEquals(McapiApiException.Kind.NETWORK_UNAVAILABLE, failed.error().kind());
	}

	@Test
	void synchronousExceptionBecomesFailedState() {
		tracker.start(() -> {
			throw new McapiApiException(McapiApiException.Kind.CLIENT_BUSY, "busy");
		}, states::add);
		assertEquals(McapiApiException.Kind.CLIENT_BUSY, ((LoadState.Failed<String>) states.get(1)).error().kind());
	}
}
