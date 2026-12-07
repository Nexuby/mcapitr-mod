package tr.mcapi.mod.testsupport;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.config.ApiClientSettings;

public final class TestSettings {
	private TestSettings() {
	}

	/** Fast timeouts and tiny retry delays so integration tests finish quickly. */
	public static ApiClientSettings forServer(URI baseUri) {
		return new ApiClientSettings(baseUri, Duration.ofSeconds(2), Duration.ofSeconds(2), 64 * 1024,
				2, 2, 2, Duration.ofMillis(10), Duration.ofSeconds(1), 60);
	}

	public static McapiApiException failureOf(CompletableFuture<?> future) {
		ExecutionException e = assertThrows(ExecutionException.class, () -> future.get(10, TimeUnit.SECONDS));
		return McapiApiException.from(e);
	}

	public static <T> T await(CompletableFuture<T> future) throws Exception {
		return future.get(10, TimeUnit.SECONDS);
	}
}
