package tr.mcapi.mod.ui;

import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.infrastructure.cache.CacheResult;

/**
 * Runs at most one request per UI section and delivers its result on the UI thread.
 *
 * <p>{@link #start} and {@link #cancel} must be called on the UI thread. Each start increments a generation
 * counter; results from an older generation (a superseded or cancelled request, or a closed screen) are dropped,
 * so a late callback can never overwrite newer state.
 */
public final class RequestTracker<T> {
	private final Executor uiExecutor;
	private int generation;
	private CompletableFuture<CacheResult<T>> current;

	public RequestTracker(Executor uiExecutor) {
		this.uiExecutor = Objects.requireNonNull(uiExecutor, "uiExecutor");
	}

	/** Cancels any running request, reports {@link LoadState.Loading}, then starts {@code request}. */
	public void start(Supplier<CompletableFuture<CacheResult<T>>> request, Consumer<LoadState<T>> onState) {
		cancel();
		int myGeneration = generation;
		onState.accept(new LoadState.Loading<>());
		CompletableFuture<CacheResult<T>> future;
		try {
			future = Objects.requireNonNull(request.get(), "request returned null");
		} catch (RuntimeException e) {
			onState.accept(new LoadState.Failed<>(McapiApiException.from(e)));
			return;
		}
		current = future;
		future.whenComplete((result, error) -> uiExecutor.execute(() -> {
			if (myGeneration != generation) {
				return;
			}
			current = null;
			if (error != null) {
				if (unwrap(error) instanceof CancellationException) {
					return;
				}
				onState.accept(new LoadState.Failed<>(McapiApiException.from(error)));
			} else {
				onState.accept(new LoadState.Loaded<>(result.value(), result.stale(), result.storedAt()));
			}
		}));
	}

	/** Drops the running request's future result and cancels it. */
	public void cancel() {
		generation++;
		CompletableFuture<CacheResult<T>> running = current;
		current = null;
		if (running != null) {
			running.cancel(true);
		}
	}

	public boolean isRunning() {
		return current != null;
	}

	private static Throwable unwrap(Throwable error) {
		Throwable current = error;
		while (current instanceof CompletionException && current.getCause() != null) {
			current = current.getCause();
		}
		return current;
	}
}
