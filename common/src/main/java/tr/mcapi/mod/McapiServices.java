package tr.mcapi.mod;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;

import tr.mcapi.mod.api.client.McapiApiClient;
import tr.mcapi.mod.api.endpoint.ApiEndpoints;
import tr.mcapi.mod.config.ApiClientSettings;
import tr.mcapi.mod.domain.service.ServerDataService;
import tr.mcapi.mod.infrastructure.http.HttpTransport;
import tr.mcapi.mod.infrastructure.ratelimit.TokenBucketRateLimiter;

/** Wires the platform-independent services together. Creating it sends no request. */
public final class McapiServices implements AutoCloseable {
	private final HttpTransport transport;
	private final ServerDataService serverData;

	public McapiServices(ApiClientSettings settings, String userAgent, Clock clock) {
		Objects.requireNonNull(settings, "settings");
		this.transport = new HttpTransport(settings, userAgent);
		TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(settings.requestsPerMinute(), Duration.ofMinutes(1), clock);
		McapiApiClient client = new McapiApiClient(transport, new ApiEndpoints(settings.baseUri()), limiter, clock);
		this.serverData = new ServerDataService(client, clock);
	}

	public ServerDataService serverData() {
		return serverData;
	}

	/** Cancels queued requests and shuts down the HTTP client and its threads. */
	@Override
	public void close() {
		transport.close();
	}
}
