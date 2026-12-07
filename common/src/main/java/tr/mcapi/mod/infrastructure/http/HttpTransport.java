package tr.mcapi.mod.infrastructure.http;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.DoubleSupplier;

import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.config.ApiClientSettings;

/**
 * Asynchronous GET transport with bounded concurrency, a bounded wait queue, timeouts, a body size limit,
 * cancellation and limited retries.
 *
 * <p>Retries happen only for GET requests and only for connection-level I/O errors and HTTP 502/503/504.
 * Request timeouts and HTTP 429 are not retried. {@code Retry-After} is honoured up to
 * {@link ApiClientSettings#maxRetryAfter()}; a longer delay returns the response to the caller instead.
 * Redirects are never followed.
 */
public final class HttpTransport implements AutoCloseable {
	public record Response(int statusCode, HttpHeaders headers, byte[] body) {
		public Optional<String> header(String name) {
			return headers.firstValue(name);
		}
	}

	private final ApiClientSettings settings;
	private final String userAgent;
	private final HttpClient client;
	private final ScheduledExecutorService scheduler;
	private final DoubleSupplier jitter;
	private final Clock clock;

	private final Object lock = new Object();
	private final ArrayDeque<Call> pending = new ArrayDeque<>();
	private int running;
	private boolean closed;

	public HttpTransport(ApiClientSettings settings, String userAgent) {
		this(settings, userAgent, () -> java.util.concurrent.ThreadLocalRandom.current().nextDouble(), Clock.systemUTC());
	}

	public HttpTransport(ApiClientSettings settings, String userAgent, DoubleSupplier jitter, Clock clock) {
		this.settings = Objects.requireNonNull(settings, "settings");
		this.userAgent = Objects.requireNonNull(userAgent, "userAgent");
		this.jitter = Objects.requireNonNull(jitter, "jitter");
		this.clock = Objects.requireNonNull(clock, "clock");
		this.client = HttpClient.newBuilder()
				.connectTimeout(settings.connectTimeout())
				.followRedirects(HttpClient.Redirect.NEVER)
				.build();
		this.scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
			Thread thread = new Thread(runnable, "liveserverbrowser-http-retry");
			thread.setDaemon(true);
			return thread;
		});
	}

	/** Sends a GET request. Cancelling the returned future aborts the request or removes it from the queue. */
	public CompletableFuture<Response> get(URI uri) {
		Objects.requireNonNull(uri, "uri");
		requireApiUri(uri);
		Call call = new Call(uri);
		call.result.whenComplete((response, error) -> onFinished(call));
		boolean startNow = false;
		synchronized (lock) {
			if (closed) {
				call.result.completeExceptionally(new McapiApiException(McapiApiException.Kind.CLIENT_BUSY, "transport is closed"));
				return call.result;
			}
			if (running < settings.maxConcurrentRequests()) {
				running++;
				call.holdsSlot = true;
				startNow = true;
			} else if (pending.size() < settings.maxPendingRequests()) {
				pending.addLast(call);
			} else {
				call.result.completeExceptionally(new McapiApiException(McapiApiException.Kind.CLIENT_BUSY, "too many queued requests"));
				return call.result;
			}
		}
		if (startNow) {
			attempt(call, 0);
		}
		return call.result;
	}

	/** Number of requests currently holding a concurrency slot. Visible for tests. */
	int runningCount() {
		synchronized (lock) {
			return running;
		}
	}

	private void requireApiUri(URI uri) {
		URI base = settings.baseUri();
		boolean sameOrigin = Objects.equals(base.getScheme(), uri.getScheme())
				&& Objects.equals(base.getHost(), uri.getHost())
				&& base.getPort() == uri.getPort()
				&& uri.getRawPath() != null
				&& uri.getRawPath().startsWith(base.getRawPath() + "/");
		if (!sameOrigin || uri.getRawUserInfo() != null || uri.getRawFragment() != null) {
			throw new IllegalArgumentException("request URI is outside the configured API base");
		}
	}

	private void attempt(Call call, int attemptNumber) {
		if (call.result.isDone()) {
			return;
		}
		HttpRequest request = HttpRequest.newBuilder(call.uri)
				.GET()
				.timeout(settings.requestTimeout())
				.header("User-Agent", userAgent)
				.header("Accept", "application/json")
				.build();
		CompletableFuture<HttpResponse<byte[]>> future;
		try {
			future = client.sendAsync(request, LimitedBodySubscriber.handler(settings.maxBodyBytes()));
		} catch (RuntimeException e) {
			call.result.completeExceptionally(McapiApiException.from(e));
			return;
		}
		call.inFlight = future;
		if (call.result.isCancelled()) {
			future.cancel(true);
			return;
		}
		future.whenComplete((response, error) -> {
			if (call.result.isDone()) {
				return;
			}
			if (error != null) {
				handleFailure(call, attemptNumber, unwrap(error));
				return;
			}
			int status = response.statusCode();
			if ((status == 502 || status == 503 || status == 504) && attemptNumber < settings.maxRetries()) {
				Optional<Duration> retryAfter = RetryAfter.parse(response.headers().firstValue("Retry-After").orElse(null), clock.instant());
				if (retryAfter.isPresent() && retryAfter.get().compareTo(settings.maxRetryAfter()) > 0) {
					call.result.complete(new Response(status, response.headers(), response.body()));
					return;
				}
				scheduleRetry(call, attemptNumber, retryAfter.orElseGet(() -> backoff(attemptNumber)));
				return;
			}
			call.result.complete(new Response(status, response.headers(), response.body()));
		});
	}

	private void handleFailure(Call call, int attemptNumber, Throwable cause) {
		if (cause instanceof LimitedBodySubscriber.ResponseTooLargeException) {
			call.result.completeExceptionally(new McapiApiException(McapiApiException.Kind.RESPONSE_TOO_LARGE, cause.getMessage(), cause));
			return;
		}
		boolean retryable = cause instanceof IOException && !(cause instanceof HttpTimeoutException);
		if (retryable && attemptNumber < settings.maxRetries()) {
			scheduleRetry(call, attemptNumber, backoff(attemptNumber));
			return;
		}
		call.result.completeExceptionally(McapiApiException.from(cause));
	}

	private void scheduleRetry(Call call, int attemptNumber, Duration delay) {
		try {
			scheduler.schedule(() -> attempt(call, attemptNumber + 1), Math.max(0, delay.toMillis()), TimeUnit.MILLISECONDS);
		} catch (RejectedExecutionException e) {
			call.result.completeExceptionally(new McapiApiException(McapiApiException.Kind.CLIENT_BUSY, "transport is closed", e));
		}
	}

	/** Exponential backoff with jitter: base * 2^attempt * [0.5, 1.5). */
	Duration backoff(int attemptNumber) {
		long base = settings.retryBaseDelay().toMillis();
		double factor = Math.pow(2, attemptNumber) * (0.5 + Math.min(Math.max(jitter.getAsDouble(), 0.0), 1.0));
		return Duration.ofMillis(Math.round(base * factor));
	}

	private void onFinished(Call call) {
		if (call.result.isCancelled()) {
			CompletableFuture<?> inFlight = call.inFlight;
			if (inFlight != null) {
				inFlight.cancel(true);
			}
		}
		Call next = null;
		synchronized (lock) {
			if (call.holdsSlot) {
				call.holdsSlot = false;
				while ((next = pending.pollFirst()) != null && next.result.isDone()) {
					// skip calls that finished while queued
				}
				if (next != null) {
					next.holdsSlot = true;
				} else {
					running--;
				}
			} else {
				pending.remove(call);
			}
		}
		if (next != null) {
			attempt(next, 0);
		}
	}

	private static Throwable unwrap(Throwable error) {
		Throwable current = error;
		while (current instanceof CompletionException && current.getCause() != null) {
			current = current.getCause();
		}
		return current;
	}

	@Override
	public void close() {
		ArrayDeque<Call> toFail;
		synchronized (lock) {
			if (closed) {
				return;
			}
			closed = true;
			toFail = new ArrayDeque<>(pending);
			pending.clear();
		}
		McapiApiException closedError = new McapiApiException(McapiApiException.Kind.CLIENT_BUSY, "transport is closed");
		for (Call call : toFail) {
			call.result.completeExceptionally(closedError);
		}
		scheduler.shutdownNow();
		client.shutdownNow();
	}

	private static final class Call {
		final URI uri;
		final CompletableFuture<Response> result = new CompletableFuture<>();
		volatile CompletableFuture<?> inFlight;
		/** Guarded by the transport lock. */
		boolean holdsSlot;

		Call(URI uri) {
			this.uri = uri;
		}
	}
}
