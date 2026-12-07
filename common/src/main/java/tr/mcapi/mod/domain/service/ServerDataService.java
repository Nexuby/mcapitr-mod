package tr.mcapi.mod.domain.service;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import tr.mcapi.mod.api.client.McapiApiClient;
import tr.mcapi.mod.api.endpoint.ApiEndpoints;
import tr.mcapi.mod.api.mapper.DtoMapper;
import tr.mcapi.mod.domain.model.DiscoverPage;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.HistoryPeriod;
import tr.mcapi.mod.domain.model.ServerHistory;
import tr.mcapi.mod.domain.model.ServerStatus;
import tr.mcapi.mod.infrastructure.cache.CacheResult;
import tr.mcapi.mod.infrastructure.cache.TtlCache;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * Entry point for UI code: cached, de-duplicated access to discovery, status and history.
 * Callers receive futures that complete on HTTP client threads and must hop to their own thread.
 */
public final class ServerDataService {
	public static final int DISCOVER_PAGE_SIZE = 25;
	public static final ApiEndpoints.ServerSort DISCOVER_SORT = ApiEndpoints.ServerSort.PLAYERS;

	static final Duration STATUS_TTL = Duration.ofSeconds(60);
	static final Duration DISCOVER_TTL = Duration.ofMinutes(5);
	static final Duration HISTORY_TTL = Duration.ofMinutes(5);
	/** How long after expiry an old value may be shown (flagged stale) when refreshing fails. */
	static final Duration MAX_STALE = Duration.ofMinutes(30);

	private final McapiApiClient client;
	private final TtlCache<Integer, DiscoverPage> discoverCache;
	private final TtlCache<String, ServerStatus> statusCache;
	private final TtlCache<String, ServerHistory> historyCache;

	public ServerDataService(McapiApiClient client, Clock clock) {
		this.client = Objects.requireNonNull(client, "client");
		// 50 + 225 + 225 = 500 entries in total (spec section 20).
		this.discoverCache = new TtlCache<>(50, clock);
		this.statusCache = new TtlCache<>(225, clock);
		this.historyCache = new TtlCache<>(225, clock);
	}

	public CompletableFuture<CacheResult<DiscoverPage>> discover(int page) {
		if (page < 1) {
			throw new IllegalArgumentException("page must be >= 1");
		}
		return discoverCache.getOrLoad(page, DISCOVER_TTL, MAX_STALE,
				() -> client.fetchServers(page, DISCOVER_PAGE_SIZE, DISCOVER_SORT)
						.thenApply(dto -> DtoMapper.toDiscoverPage(dto, page)));
	}

	public CompletableFuture<CacheResult<ServerStatus>> status(ServerAddress address, Edition edition) {
		String key = key(address, edition);
		return statusCache.getOrLoad(key, STATUS_TTL, MAX_STALE,
				() -> client.fetchStatus(address, edition).thenApply(DtoMapper::toServerStatus));
	}

	public CompletableFuture<CacheResult<ServerHistory>> history(ServerAddress address, Edition edition, HistoryPeriod period) {
		String key = key(address, edition) + "|" + period.apiValue();
		return historyCache.getOrLoad(key, HISTORY_TTL, MAX_STALE,
				() -> client.fetchHistory(address, edition, period).thenApply(dto -> DtoMapper.toServerHistory(dto, period)));
	}

	/** Drops cached status and history for one server so the next call goes to the API. */
	public void invalidateServer(ServerAddress address, Edition edition) {
		String key = key(address, edition);
		statusCache.invalidate(key);
		for (HistoryPeriod period : HistoryPeriod.values()) {
			historyCache.invalidate(key + "|" + period.apiValue());
		}
	}

	public void clearCaches() {
		discoverCache.clear();
		statusCache.clear();
		historyCache.clear();
	}

	private static String key(ServerAddress address, Edition edition) {
		return edition.name() + "|" + address.toApiAddress(edition.defaultPort());
	}
}
