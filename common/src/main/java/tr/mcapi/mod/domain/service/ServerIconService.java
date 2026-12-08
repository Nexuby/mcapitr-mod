package tr.mcapi.mod.domain.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Function;

import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.ServerIcon;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * Server icons for list rows. {@link #icon} never blocks: it returns what is known and, the first time a Java
 * server is asked for, starts one request in the background. Only rows that are drawn ask, so a page of 25 servers
 * costs at most 25 requests, and each address is asked again only after its entry expires.
 *
 * <p>Bedrock servers have no favicon in MCAPI.TR, so they are never requested. Thread-safe: rows ask on the render
 * thread, answers arrive on HTTP threads.
 */
public final class ServerIconService {
	public static final int MAX_ENTRIES = 300;
	/** Icons per minute; the API allows 5000 icon requests per minute per IP. */
	public static final int ICONS_PER_MINUTE = 120;
	static final Duration FOUND_TTL = Duration.ofHours(1);
	static final Duration MISSING_TTL = Duration.ofMinutes(15);
	static final Duration FAILURE_RETRY = Duration.ofMinutes(1);
	static final Duration MIN_RETRY = Duration.ofSeconds(2);

	private final Function<ServerAddress, CompletableFuture<Optional<ServerIcon>>> fetcher;
	private final Clock clock;
	private final Object lock = new Object();
	private final Map<String, Known> entries = new LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Known> eldest) {
			return size() > MAX_ENTRIES;
		}
	};

	/** {@code icon == null} with {@code until == null} means a request is running. */
	private record Known(ServerIcon icon, Instant until) {
	}

	public ServerIconService(Function<ServerAddress, CompletableFuture<Optional<ServerIcon>>> fetcher, Clock clock) {
		this.fetcher = Objects.requireNonNull(fetcher, "fetcher");
		this.clock = Objects.requireNonNull(clock, "clock");
	}

	/** The icon if it is known; otherwise starts at most one request for it and returns empty. */
	public Optional<ServerIcon> icon(ServerAddress address, Edition edition) {
		if (address == null || edition == Edition.BEDROCK) {
			return Optional.empty();
		}
		String key = key(address);
		Instant now = clock.instant();
		synchronized (lock) {
			Known entry = entries.get(key);
			if (entry != null && (entry.until() == null || now.isBefore(entry.until()))) {
				return Optional.ofNullable(entry.icon());
			}
			entries.put(key, new Known(entry == null ? null : entry.icon(), null));
		}
		CompletableFuture<Optional<ServerIcon>> request;
		try {
			request = Objects.requireNonNull(fetcher.apply(address), "fetcher returned null");
		} catch (RuntimeException e) {
			request = CompletableFuture.failedFuture(e);
		}
		request.whenComplete((icon, error) -> finish(key, icon, error));
		synchronized (lock) {
			Known entry = entries.get(key);
			return entry == null ? Optional.empty() : Optional.ofNullable(entry.icon());
		}
	}

	/** Remembers an icon that arrived another way (for example with {@code /status}). */
	public void remember(ServerAddress address, Edition edition, ServerIcon icon) {
		if (address == null || icon == null || edition == Edition.BEDROCK) {
			return;
		}
		synchronized (lock) {
			entries.put(key(address), new Known(icon, clock.instant().plus(FOUND_TTL)));
		}
	}

	public void clear() {
		synchronized (lock) {
			entries.clear();
		}
	}

	private void finish(String key, Optional<ServerIcon> icon, Throwable error) {
		Instant now = clock.instant();
		synchronized (lock) {
			Known previous = entries.get(key);
			ServerIcon old = previous == null ? null : previous.icon();
			Known next;
			if (error == null) {
				ServerIcon found = icon == null ? null : icon.orElse(null);
				next = new Known(found, now.plus(found == null ? MISSING_TTL : FOUND_TTL));
			} else {
				// Keep an older icon on screen; ask again when the local or the API's limit allows.
				next = new Known(old, now.plus(retryDelay(error)));
			}
			entries.put(key, next);
		}
	}

	private static Duration retryDelay(Throwable error) {
		Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
		if (cause instanceof McapiApiException api && api.kind() == McapiApiException.Kind.RATE_LIMITED) {
			Duration wait = api.retryAfter().orElse(FAILURE_RETRY);
			return wait.compareTo(MIN_RETRY) < 0 ? MIN_RETRY : wait;
		}
		return FAILURE_RETRY;
	}

	private static String key(ServerAddress address) {
		return address.toApiAddress(Edition.JAVA.defaultPort()).toLowerCase(java.util.Locale.ROOT);
	}
}
