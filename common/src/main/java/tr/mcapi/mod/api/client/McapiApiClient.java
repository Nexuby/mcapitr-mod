package tr.mcapi.mod.api.client;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import tr.mcapi.mod.api.dto.DiagnosticsResponseDto;
import tr.mcapi.mod.api.dto.ErrorResponseDto;
import tr.mcapi.mod.api.dto.HistoryResponseDto;
import tr.mcapi.mod.api.dto.SavedServersResponseDto;
import tr.mcapi.mod.api.dto.ServerStatusDto;
import tr.mcapi.mod.api.dto.StatsDto;
import tr.mcapi.mod.api.dto.TrendResponseDto;
import tr.mcapi.mod.api.endpoint.ApiEndpoints;
import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.HistoryPeriod;
import tr.mcapi.mod.domain.model.ServerIcon;
import tr.mcapi.mod.infrastructure.http.HttpTransport;
import tr.mcapi.mod.infrastructure.http.RetryAfter;
import tr.mcapi.mod.infrastructure.ratelimit.TokenBucketRateLimiter;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * Typed access to the MCAPI.TR endpoints used by the mod. Every call takes one token from the local budget;
 * HTTP 429 blocks the budget until {@code Retry-After} (60 s when absent, as documented by the API).
 * Parsing runs on the HTTP client's threads, never on the caller's thread.
 */
public final class McapiApiClient {
	/** Body of {@code GET /status/{address}} together with its HTTP status (200 or 404). */
	public record StatusResponse(int httpStatus, ServerStatusDto body) {
	}

	private static final Duration DEFAULT_RATE_LIMIT_BLOCK = Duration.ofSeconds(60);

	private final HttpTransport transport;
	private final ApiEndpoints endpoints;
	private final TokenBucketRateLimiter rateLimiter;
	private final Clock clock;
	private final Gson gson = new GsonBuilder().disableHtmlEscaping().create();

	public McapiApiClient(HttpTransport transport, ApiEndpoints endpoints, TokenBucketRateLimiter rateLimiter, Clock clock) {
		this.transport = Objects.requireNonNull(transport, "transport");
		this.endpoints = Objects.requireNonNull(endpoints, "endpoints");
		this.rateLimiter = Objects.requireNonNull(rateLimiter, "rateLimiter");
		this.clock = Objects.requireNonNull(clock, "clock");
	}

	public CompletableFuture<SavedServersResponseDto> fetchServers(int page, int limit, ApiEndpoints.ServerSort sort) {
		URI uri = endpoints.servers(page, limit, sort);
		return send(uri, response -> {
			if (response.statusCode() != 200) {
				throw failure(response);
			}
			return parse(response, SavedServersResponseDto.class);
		});
	}

	public CompletableFuture<TrendResponseDto> fetchTrends(int page, int limit) {
		return send(endpoints.trends(page, limit), response -> ok(response, TrendResponseDto.class));
	}

	public CompletableFuture<StatsDto> fetchStats() {
		return send(endpoints.stats(), response -> ok(response, StatsDto.class));
	}

	/**
	 * Runs one user-requested connection check. Besides the general budget it uses {@code diagnosticsLimiter},
	 * because the API allows only a few diagnostics per minute.
	 */
	public CompletableFuture<DiagnosticsResponseDto> fetchDiagnostics(ServerAddress address, Edition edition,
			TokenBucketRateLimiter diagnosticsLimiter) {
		if (!diagnosticsLimiter.tryAcquire()) {
			return CompletableFuture.failedFuture(new McapiApiException(McapiApiException.Kind.RATE_LIMITED,
					"local diagnostics budget exhausted", -1, diagnosticsLimiter.timeUntilAvailable(), null, null));
		}
		return send(endpoints.diagnostics(address, edition), response -> ok(response, DiagnosticsResponseDto.class));
	}

	/** 404 is returned as a successful {@link StatusResponse}: the API reached no usable Minecraft status. */
	public CompletableFuture<StatusResponse> fetchStatus(ServerAddress address, Edition edition) {
		URI uri = endpoints.status(address, edition);
		return send(uri, response -> {
			int status = response.statusCode();
			if (status == 200 || status == 404) {
				return new StatusResponse(status, parse(response, ServerStatusDto.class));
			}
			throw failure(response);
		});
	}

	/** 404 fails with {@link McapiApiException.Kind#NOT_FOUND}: the address has no saved history. */
	public CompletableFuture<HistoryResponseDto> fetchHistory(ServerAddress address, Edition edition, HistoryPeriod period) {
		URI uri = endpoints.history(address, edition, period);
		return send(uri, response -> {
			if (response.statusCode() != 200) {
				throw failure(response);
			}
			return parse(response, HistoryResponseDto.class);
		});
	}

	/**
	 * The favicon MCAPI.TR has stored for a Java server. Empty when MCAPI.TR answers with its own logo (marked by
	 * {@code X-MCAPI-Icon-Source: brand-*} and sent as WebP), or when the PNG fails {@link ServerIcon#fromPng}.
	 */
	public CompletableFuture<Optional<ServerIcon>> fetchIcon(ServerAddress address) {
		return send(endpoints.icon(address), response -> {
			if (response.statusCode() != 200) {
				throw failure(response);
			}
			String source = response.header("X-MCAPI-Icon-Source").orElse("");
			String type = response.header("Content-Type").orElse("");
			if (source.startsWith("brand") || !type.toLowerCase(java.util.Locale.ROOT).startsWith("image/png")) {
				return Optional.empty();
			}
			return ServerIcon.fromPng(response.body());
		});
	}

	private <T> CompletableFuture<T> send(URI uri, Function<HttpTransport.Response, T> handler) {
		if (!rateLimiter.tryAcquire()) {
			return CompletableFuture.failedFuture(new McapiApiException(McapiApiException.Kind.RATE_LIMITED,
					"local request budget exhausted", -1, rateLimiter.timeUntilAvailable(), null, null));
		}
		CompletableFuture<HttpTransport.Response> request = transport.get(uri);
		CompletableFuture<T> result = request.thenApply(response -> {
			if (response.statusCode() == 429) {
				Duration retryAfter = RetryAfter.parse(response.header("Retry-After").orElse(null), clock.instant())
						.orElse(DEFAULT_RATE_LIMIT_BLOCK);
				rateLimiter.blockFor(retryAfter);
				throw new McapiApiException(McapiApiException.Kind.RATE_LIMITED, "rate limited by MCAPI.TR", 429,
						retryAfter, reasonCode(response), null);
			}
			return handler.apply(response);
		});
		// Propagate cancellation from the caller to the HTTP request.
		result.whenComplete((value, error) -> {
			if (result.isCancelled()) {
				request.cancel(true);
			}
		});
		return result;
	}

	private McapiApiException failure(HttpTransport.Response response) {
		int status = response.statusCode();
		String reason = reasonCode(response);
		Duration retryAfter = RetryAfter.parse(response.header("Retry-After").orElse(null), clock.instant()).orElse(null);
		McapiApiException.Kind kind;
		if (status == 400) {
			kind = McapiApiException.Kind.BAD_REQUEST;
		} else if (status == 404) {
			kind = McapiApiException.Kind.NOT_FOUND;
		} else if (status >= 500 && status <= 599) {
			kind = McapiApiException.Kind.API_UNAVAILABLE;
		} else {
			kind = McapiApiException.Kind.UNEXPECTED_STATUS;
		}
		return new McapiApiException(kind, "HTTP " + status, status, retryAfter, reason, null);
	}

	/** Best-effort read of {@code reason_code} from an error body; never throws. */
	private String reasonCode(HttpTransport.Response response) {
		if (response.body().length == 0) {
			return null;
		}
		try {
			ErrorResponseDto error = gson.fromJson(new String(response.body(), StandardCharsets.UTF_8), ErrorResponseDto.class);
			return error == null ? null : error.reasonCode();
		} catch (JsonParseException | IllegalStateException e) {
			return null;
		}
	}

	private <T> T ok(HttpTransport.Response response, Class<T> type) {
		if (response.statusCode() != 200) {
			throw failure(response);
		}
		return parse(response, type);
	}

	private <T> T parse(HttpTransport.Response response, Class<T> type) {
		String body = new String(response.body(), StandardCharsets.UTF_8);
		T value;
		try {
			value = gson.fromJson(body, type);
		} catch (JsonParseException | IllegalStateException e) {
			throw new McapiApiException(McapiApiException.Kind.MALFORMED_RESPONSE, "invalid JSON", response.statusCode(), null, null, e);
		}
		if (value == null) {
			throw new McapiApiException(McapiApiException.Kind.MALFORMED_RESPONSE, "empty body", response.statusCode(), null, null, null);
		}
		return value;
	}
}
