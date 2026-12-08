package tr.mcapi.mod;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import tr.mcapi.mod.api.client.McapiApiClient;
import tr.mcapi.mod.api.endpoint.ApiEndpoints;
import tr.mcapi.mod.config.ApiClientSettings;
import tr.mcapi.mod.config.SettingsRepository;
import tr.mcapi.mod.domain.repository.FavoritesRepository;
import tr.mcapi.mod.domain.repository.SessionHistoryRepository;
import tr.mcapi.mod.domain.service.CompareSet;
import tr.mcapi.mod.domain.service.RecentServers;
import tr.mcapi.mod.domain.service.ServerDataService;
import tr.mcapi.mod.domain.service.ServerIconService;
import tr.mcapi.mod.infrastructure.http.HttpTransport;
import tr.mcapi.mod.infrastructure.ratelimit.TokenBucketRateLimiter;
import tr.mcapi.mod.infrastructure.storage.JsonFileStore;

/**
 * Wires the platform-independent services together. Creating it sends no request; it reads the settings,
 * favorites and session files once (a few KB each) on the calling thread.
 */
public final class McapiServices implements AutoCloseable {
	private final HttpTransport transport;
	private final HttpTransport iconTransport;
	private final ServerIconService icons;
	private final ServerDataService serverData;
	private final FavoritesRepository favorites;
	private final RecentServers recent = new RecentServers();
	private final CompareSet compare = new CompareSet();
	private final SettingsRepository settings;
	private final SessionHistoryRepository sessions;
	private final ExecutorService ioExecutor;

	public McapiServices(ApiClientSettings settings, String userAgent, Clock clock, Path configDir, Consumer<String> warn) {
		Objects.requireNonNull(settings, "settings");
		Objects.requireNonNull(configDir, "configDir");
		this.transport = new HttpTransport(settings, userAgent);
		TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(settings.requestsPerMinute(), Duration.ofMinutes(1), clock);
		McapiApiClient client = new McapiApiClient(transport, new ApiEndpoints(settings.baseUri()), limiter, clock);
		this.serverData = new ServerDataService(client, clock);
		// Icons use their own transport and budget: a list page asks for up to 25 of them, which must not use up
		// the 30 requests per minute the player's own actions need.
		this.iconTransport = new HttpTransport(settings.forIcons(), userAgent);
		TokenBucketRateLimiter iconLimiter = new TokenBucketRateLimiter(ServerIconService.ICONS_PER_MINUTE, Duration.ofMinutes(1), clock);
		McapiApiClient iconClient = new McapiApiClient(iconTransport, new ApiEndpoints(settings.baseUri()), iconLimiter, clock);
		this.icons = new ServerIconService(iconClient::fetchIcon, clock);
		this.ioExecutor = Executors.newSingleThreadExecutor(runnable -> {
			Thread thread = new Thread(runnable, "liveserverbrowser-io");
			thread.setDaemon(true);
			return thread;
		});
		this.favorites = new FavoritesRepository(new JsonFileStore(configDir.resolve("favorites.json"), clock), ioExecutor, clock, warn);
		this.favorites.load();
		this.settings = new SettingsRepository(new JsonFileStore(configDir.resolve("config.json"), clock), ioExecutor, warn);
		this.settings.load();
		this.sessions = new SessionHistoryRepository(new JsonFileStore(configDir.resolve("sessions.json"), clock), ioExecutor, clock, warn);
		this.sessions.load();
	}

	public ServerDataService serverData() {
		return serverData;
	}

	public ServerIconService icons() {
		return icons;
	}

	public FavoritesRepository favorites() {
		return favorites;
	}

	public RecentServers recent() {
		return recent;
	}

	public CompareSet compare() {
		return compare;
	}

	public SettingsRepository settings() {
		return settings;
	}

	public SessionHistoryRepository sessions() {
		return sessions;
	}

	/** Cancels queued requests, shuts down the HTTP client and waits briefly for pending file writes. */
	@Override
	public void close() {
		transport.close();
		iconTransport.close();
		ioExecutor.shutdown();
		try {
			ioExecutor.awaitTermination(2, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
