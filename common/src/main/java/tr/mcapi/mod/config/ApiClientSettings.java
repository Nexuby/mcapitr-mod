package tr.mcapi.mod.config;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.Objects;

/**
 * Network settings for the API client. The production base URL is fixed; other base URLs are accepted only
 * for loopback hosts so that tests can inject a local mock server.
 */
public record ApiClientSettings(
		URI baseUri,
		Duration connectTimeout,
		Duration requestTimeout,
		int maxBodyBytes,
		int maxConcurrentRequests,
		int maxPendingRequests,
		int maxRetries,
		Duration retryBaseDelay,
		Duration maxRetryAfter,
		int requestsPerMinute
) {
	public static final URI PRODUCTION_BASE_URI = URI.create("https://mcapi.tr/api/v1");

	public ApiClientSettings {
		Objects.requireNonNull(baseUri, "baseUri");
		Objects.requireNonNull(connectTimeout, "connectTimeout");
		Objects.requireNonNull(requestTimeout, "requestTimeout");
		Objects.requireNonNull(retryBaseDelay, "retryBaseDelay");
		Objects.requireNonNull(maxRetryAfter, "maxRetryAfter");
		if (!baseUri.equals(PRODUCTION_BASE_URI) && !isLoopback(baseUri)) {
			throw new IllegalArgumentException("only the production API or a loopback test server is allowed");
		}
		if (baseUri.getRawQuery() != null || baseUri.getRawFragment() != null) {
			throw new IllegalArgumentException("base URI must not have a query or fragment");
		}
		requirePositive(connectTimeout, "connectTimeout");
		requirePositive(requestTimeout, "requestTimeout");
		if (retryBaseDelay.isNegative() || maxRetryAfter.isNegative()) {
			throw new IllegalArgumentException("delays must not be negative");
		}
		if (maxBodyBytes < 1024 || maxBodyBytes > 16 * 1024 * 1024) {
			throw new IllegalArgumentException("maxBodyBytes out of range");
		}
		if (maxConcurrentRequests < 1 || maxConcurrentRequests > 8) {
			throw new IllegalArgumentException("maxConcurrentRequests out of range");
		}
		if (maxPendingRequests < 0 || maxPendingRequests > 256) {
			throw new IllegalArgumentException("maxPendingRequests out of range");
		}
		if (maxRetries < 0 || maxRetries > 3) {
			throw new IllegalArgumentException("maxRetries out of range");
		}
		if (requestsPerMinute < 1 || requestsPerMinute > 60) {
			throw new IllegalArgumentException("requestsPerMinute out of range");
		}
	}

	/** Defaults from docs/TECHNICAL_DECISIONS.md: 4 concurrent, 30 requests per minute, 1 MiB bodies. */
	public static ApiClientSettings production() {
		return new ApiClientSettings(
				PRODUCTION_BASE_URI,
				Duration.ofSeconds(5),
				Duration.ofSeconds(10),
				1024 * 1024,
				4,
				32,
				2,
				Duration.ofMillis(500),
				Duration.ofSeconds(30),
				30);
	}

	/**
	 * Settings for the separate icon transport: same API base and timeouts, at most 2 requests at a time and no
	 * retries, so list icons never hold up the requests the player is waiting for. A favicon is well under 64 KiB.
	 */
	public ApiClientSettings forIcons() {
		return new ApiClientSettings(baseUri, connectTimeout, requestTimeout, 64 * 1024, 2, 128, 0, retryBaseDelay,
				maxRetryAfter, requestsPerMinute);
	}

	public ApiClientSettings withBaseUri(URI uri) {
		return new ApiClientSettings(uri, connectTimeout, requestTimeout, maxBodyBytes, maxConcurrentRequests,
				maxPendingRequests, maxRetries, retryBaseDelay, maxRetryAfter, requestsPerMinute);
	}

	private static boolean isLoopback(URI uri) {
		String host = uri.getHost();
		if (host == null || (!"http".equals(uri.getScheme()) && !"https".equals(uri.getScheme()))) {
			return false;
		}
		String literal = host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host;
		if (!literal.matches("[0-9.]+") && !literal.contains(":")) {
			return false; // only IP literals, so no DNS lookup happens here
		}
		try {
			return InetAddress.getByName(literal).isLoopbackAddress();
		} catch (UnknownHostException e) {
			return false;
		}
	}

	private static void requirePositive(Duration duration, String name) {
		if (duration.isZero() || duration.isNegative()) {
			throw new IllegalArgumentException(name + " must be positive");
		}
	}
}
