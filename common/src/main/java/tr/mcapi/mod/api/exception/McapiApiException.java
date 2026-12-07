package tr.mcapi.mod.api.exception;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * A failure while talking to the MCAPI.TR API. {@link Kind} keeps "the API could not be reached" separate from
 * "the Minecraft server is offline": an offline server is a successful API answer, not an exception.
 */
public final class McapiApiException extends RuntimeException {
	public enum Kind {
		/** No network route, DNS failure for mcapi.tr, connection refused or reset. */
		NETWORK_UNAVAILABLE,
		/** Connect or request timeout while talking to the API. */
		TIMEOUT,
		/** HTTP 429 from the API, or the mod's own request budget is used up. */
		RATE_LIMITED,
		/** HTTP 5xx or maintenance. */
		API_UNAVAILABLE,
		/** HTTP 400: the API rejected the address or a parameter. */
		BAD_REQUEST,
		/** HTTP 404 on an endpoint where it means "no record" (for example no saved history). */
		NOT_FOUND,
		/** The body was not the JSON the contract describes. */
		MALFORMED_RESPONSE,
		/** The body exceeded the configured size limit. */
		RESPONSE_TOO_LARGE,
		/** Too many requests are already waiting in the mod's bounded queue. */
		CLIENT_BUSY,
		/** Any other HTTP status, including redirects (which are never followed). */
		UNEXPECTED_STATUS
	}

	private final Kind kind;
	private final int httpStatus;
	private final Duration retryAfter;
	private final String reasonCode;

	public McapiApiException(Kind kind, String message) {
		this(kind, message, -1, null, null, null);
	}

	public McapiApiException(Kind kind, String message, Throwable cause) {
		this(kind, message, -1, null, null, cause);
	}

	public McapiApiException(Kind kind, String message, int httpStatus, Duration retryAfter, String reasonCode, Throwable cause) {
		super(message, cause);
		this.kind = Objects.requireNonNull(kind, "kind");
		this.httpStatus = httpStatus;
		this.retryAfter = retryAfter;
		this.reasonCode = reasonCode;
	}

	public Kind kind() {
		return kind;
	}

	/** HTTP status code, or -1 when no response was received. */
	public int httpStatus() {
		return httpStatus;
	}

	public Optional<Duration> retryAfter() {
		return Optional.ofNullable(retryAfter);
	}

	/** MCAPI.TR {@code reason_code} from the error body, when present. */
	public Optional<String> reasonCode() {
		return Optional.ofNullable(reasonCode);
	}

	/** Unwraps {@link java.util.concurrent.CompletionException} layers and maps foreign failures. */
	public static McapiApiException from(Throwable throwable) {
		Throwable current = throwable;
		while ((current instanceof java.util.concurrent.CompletionException
				|| current instanceof java.util.concurrent.ExecutionException) && current.getCause() != null) {
			current = current.getCause();
		}
		if (current instanceof McapiApiException apiException) {
			return apiException;
		}
		if (current instanceof java.net.http.HttpTimeoutException) {
			return new McapiApiException(Kind.TIMEOUT, "request timed out", current);
		}
		if (current instanceof java.io.IOException) {
			return new McapiApiException(Kind.NETWORK_UNAVAILABLE, "network error", current);
		}
		if (current instanceof java.util.concurrent.RejectedExecutionException) {
			return new McapiApiException(Kind.CLIENT_BUSY, "client is busy", current);
		}
		return new McapiApiException(Kind.UNEXPECTED_STATUS, "unexpected failure: " + current.getClass().getSimpleName(), current);
	}
}
