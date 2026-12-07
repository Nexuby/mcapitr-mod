package tr.mcapi.mod.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static tr.mcapi.mod.testsupport.TestSettings.await;
import static tr.mcapi.mod.testsupport.TestSettings.failureOf;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import tr.mcapi.mod.api.client.McapiApiClient;
import tr.mcapi.mod.api.endpoint.ApiEndpoints;
import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.DiscoverPage;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.HistoryPeriod;
import tr.mcapi.mod.domain.model.ServerHistory;
import tr.mcapi.mod.domain.model.ServerStatus;
import tr.mcapi.mod.infrastructure.cache.CacheResult;
import tr.mcapi.mod.infrastructure.http.HttpTransport;
import tr.mcapi.mod.infrastructure.ratelimit.TokenBucketRateLimiter;
import tr.mcapi.mod.testsupport.MockApiServer;
import tr.mcapi.mod.testsupport.MutableClock;
import tr.mcapi.mod.testsupport.TestSettings;
import tr.mcapi.mod.validation.ServerAddress;

class ServerDataServiceTest {
	private static final String PAGE_JSON = """
			{"success":true,"data":[{"server_id":"00000000-0000-4000-8000-000000000001","hostname":"play.example.net",
			"port":25565,"address":"play.example.net:25565","edition":"java","status":"online","online":true,"stale":false,
			"checked_at":"2026-12-06T09:00:00Z","players_online":12,"players_max":50}],
			"meta":{"limit":25,"page":1,"nextPage":2,"hasNext":true,"as_of":"2026-12-06T09:00:00Z"}}
			""";

	private MockApiServer server;
	private HttpTransport transport;
	private MutableClock clock;
	private ServerDataService service;
	private ServerAddress address;

	@BeforeEach
	void setUp() throws Exception {
		server = MockApiServer.start();
		clock = MutableClock.atEpochSecond(1_800_000_000L);
		transport = new HttpTransport(TestSettings.forServer(server.baseUri()), "test-agent", () -> 0.5, clock);
		TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(60, Duration.ofMinutes(1), clock);
		service = new ServerDataService(new McapiApiClient(transport, new ApiEndpoints(server.baseUri()), limiter, clock), clock);
		address = ServerAddress.parse("play.example.net");
	}

	@AfterEach
	void tearDown() {
		transport.close();
		server.close();
	}

	@Test
	void discoverRequestsConfiguredPageSizeAndCachesResult() throws Exception {
		server.enqueueJson(200, PAGE_JSON);
		CacheResult<DiscoverPage> first = await(service.discover(1));
		assertEquals(1, first.value().servers().size());
		assertFalse(first.stale());
		assertEquals("limit=" + ServerDataService.DISCOVER_PAGE_SIZE + "&page=1&sort=players", server.requests().get(0).rawQuery());

		clock.advance(Duration.ofMinutes(4));
		assertEquals(1, await(service.discover(1)).value().servers().size());
		assertEquals(1, server.requestCount(), "second call within the TTL is served from cache");
	}

	@Test
	void concurrentRequestsForSamePageShareOneHttpCall() throws Exception {
		CountDownLatch release = new CountDownLatch(1);
		server.enqueue(exchange -> {
			try {
				release.await(5, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			MockApiServer.json(200, PAGE_JSON).respond(exchange);
		});
		CompletableFuture<CacheResult<DiscoverPage>> a = service.discover(1);
		CompletableFuture<CacheResult<DiscoverPage>> b = service.discover(1);
		release.countDown();
		assertEquals(await(a).value(), await(b).value());
		assertEquals(1, server.requestCount());
	}

	@Test
	void showsStaleDataWhenRefreshFails() throws Exception {
		server.enqueueJson(200, PAGE_JSON);
		await(service.discover(1));
		clock.advance(Duration.ofMinutes(6));
		for (int i = 0; i < 3; i++) {
			server.enqueueJson(503, "{\"error\":\"This service is temporarily unavailable. Please retry.\"}");
		}
		CacheResult<DiscoverPage> stale = await(service.discover(1));
		assertTrue(stale.stale());
		assertEquals(12, stale.value().servers().get(0).playersOnline());
	}

	@Test
	void statusOfflineIsCachedLikeAnyAnswer() throws Exception {
		server.enqueueJson(404, "{\"online\":false,\"stale\":false,\"reason_code\":\"CONNECTION_REFUSED\",\"last_attempt_at\":\"2026-12-06T09:00:00Z\"}");
		ServerStatus status = await(service.status(address, Edition.JAVA)).value();
		assertEquals(Availability.OFFLINE, status.availability());
		assertEquals("CONNECTION_REFUSED", status.reasonCode());
		await(service.status(address, Edition.JAVA));
		assertEquals(1, server.requestCount());

		service.invalidateServer(address, Edition.JAVA);
		server.enqueueJson(200, "{\"online\":true,\"stale\":false,\"players\":{\"online\":3,\"max\":20}}");
		assertEquals(Availability.ONLINE, await(service.status(address, Edition.JAVA)).value().availability());
		assertEquals(2, server.requestCount());
	}

	@Test
	void historyIsMappedAndMissingHistoryIsNotFound() throws Exception {
		server.enqueueJson(200, """
				{"success":true,"data":{"from":"2026-12-05T09:31:52Z","to":"2026-12-06T09:31:52Z","bucket_seconds":3600,
				"summary":{"samples":1,"online_samples":1,"offline_samples":0,"observed_online_percentage":100,
				"peak_players":12,"covered_buckets":1,"total_buckets":25,"coverage_percentage":4},
				"points":[{"timestamp":"2026-12-06T09:00:00Z","samples":1,"online_samples":1,"offline_samples":0,
				"average_players":12,"min_players":12,"max_players":12,"average_ping":30}],"transitions":[]}}
				""");
		ServerHistory history = await(service.history(address, Edition.JAVA, HistoryPeriod.DAY)).value();
		assertEquals(1, history.points().size());
		assertEquals(25, history.summary().totalBuckets());

		ServerAddress other = ServerAddress.parse("unknown.example.net");
		server.enqueueJson(404, "{\"error\":\"not found\"}");
		assertEquals(McapiApiException.Kind.NOT_FOUND, failureOf(service.history(other, Edition.JAVA, HistoryPeriod.DAY)).kind());
	}
}
