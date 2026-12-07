package tr.mcapi.mod.ui;

import java.time.Instant;
import java.util.Objects;

import tr.mcapi.mod.api.exception.McapiApiException;

/** State of one asynchronous UI section. */
public sealed interface LoadState<T> {
	record Loading<T>() implements LoadState<T> {
	}

	/** {@code stale} is true when a refresh failed and an older cached value is shown instead. */
	record Loaded<T>(T value, boolean stale, Instant storedAt) implements LoadState<T> {
		public Loaded {
			Objects.requireNonNull(value, "value");
		}
	}

	record Failed<T>(McapiApiException error) implements LoadState<T> {
		public Failed {
			Objects.requireNonNull(error, "error");
		}
	}
}
