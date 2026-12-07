package tr.mcapi.mod.domain.service;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import tr.mcapi.mod.api.client.McapiApiClient;
import tr.mcapi.mod.api.endpoint.ApiEndpoints;
import tr.mcapi.mod.api.mapper.DtoMapper;
import tr.mcapi.mod.domain.model.Diagnosis;
import tr.mcapi.mod.domain.model.DiscoverPage;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.GlobalStats;
import tr.mcapi.mod.domain.model.HistoryPeriod;
import tr.mcapi.mod.domain.model.ServerHistory;
import tr.mcapi.mod.domain.model.ServerStatus;
import tr.mcapi.mod.domain.model.TrendPage;
import tr.mcapi.mod.infrastructure.cache.CacheResult;
import tr.mcapi.mod.infrastructure.cache.TtlCache;
import tr.mcapi.mod.infrastructure.ratelimit.TokenBucketRateLimiter;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * Entry point for UI code: cached, de-duplicated access to discovery, status and history.
 * Callers receive futures that complete on HTTP client threads and must hop to their own thread.
 */
public final class ServerDataService {
	public static final int DISCOVER_PAGE_SIZE = 25;
	public static final ApiEndpoints.ServerSort DISCOVER_SORT = ApiEndpoints.ServerSort.PLAYERS;
	public static final int TREND_PAGE_SIZE = 25;
	/** The API allows 6 diagnostics per minute per IP; the mod stays below that. */
	public static final int DIAGNOSTICS_PER_MINUTE = 4;

	static final Duration STATUS_TTL = Duration.ofSeconds(60);
	static final Duration DISCOVER_TTL = Duration.ofMinutes(5);
	static final Duration HISTORY_TTL = Duration.ofMinutes(5);
	static final Duration TREND_TTL = Duration.ofMinutes(5);
	static final Duration STATS_TTL = Duration.ofMinutes(10);
	static final Duration DIAGNOSTICS_TTL = Duration.ofSeconds(60);
	/** How long after expiry an old value may be shown (flagged stale) when refreshing fails. */
	static final Duration MAX_STALE = Duration.ofMinutes(30);

	private final McapiApiClient client;
	private final TtlCache<Integer, DiscoverPage> discoverCache;
	private final TtlCache<String, ServerStatus> statusCache;
	private final TtlCache<String, ServerHistory> historyCache;
	private final TtlCache<Integer, TrendPage> trendCache;
	private final TtlCache<String, GlobalStats> statsCache;
	private final TtlCache<String, Diagnosis> diagnosticsCache;
	private final TokenBucketRateLimiter diagnosticsLimiter;

	public ServerDataService(McapiApiClient client, Clock clock) {
		this.client = Objects.requireNonNull(client, "client");
		// 40 + 200 + 200 + 40 + 1 + 19 = 500 entries in total (spec section 20).
		this.discoverCache = new TtlCache<>(40, clock);
		this.statusCache = new TtlCache<>(200, clock);
		this.historyCache = new TtlCache<>(200, clock);
		this.trendCache = new TtlCache<>(40, clock);
		this.statsCache = new TtlCache<>(1, clock);
		this.diagnosticsCache = new TtlCache<>(19, clock);
		this.diagnosticsLimiter = new TokenBucketRateLimiter(DIAGNOSTICS_PER_MINUTE, Duration.ofMinutes(1), clock);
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

	public CompletableFuture<CacheResult<TrendPage>> trends(int page) {
		if (page < 1) {
			throw new IllegalArgumentException("page must be >= 1");
		}
		return trendCache.getOrLoad(page, TREND_TTL, MAX_STALE,
				() -> client.fetchTrends(page, TREND_PAGE_SIZE).thenApply(dto -> DtoMapper.toTrendPage(dto, page, TREND_PAGE_SIZE)));
	}

	public CompletableFuture<CacheResult<GlobalStats>> stats() {
		return statsCache.getOrLoad("stats", STATS_TTL, MAX_STALE,
				() -> client.fetchStats().thenApply(DtoMapper::toGlobalStats));
	}

	/** One check from MCAPI.TR's probe location. Only call this when the player asks for it. */
	public CompletableFuture<CacheResult<Diagnosis>> diagnose(ServerAddress address, Edition edition) {
		return diagnosticsCache.getOrLoad(key(address, edition), DIAGNOSTICS_TTL, Duration.ZERO,
				() -> client.fetchDiagnostics(address, edition, diagnosticsLimiter).thenApply(DtoMapper::toDiagnosis));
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
		trendCache.clear();
		statsCache.clear();
		diagnosticsCache.clear();
	}

	private static String key(ServerAddress address, Edition edition) {
		return edition.name() + "|" + address.toApiAddress(edition.defaultPort());
	}
}
