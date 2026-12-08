package tr.mcapi.mod.api.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static tr.mcapi.mod.testsupport.TestSettings.await;
import static tr.mcapi.mod.testsupport.TestSettings.failureOf;

import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import tr.mcapi.mod.api.dto.SavedServersResponseDto;
import tr.mcapi.mod.api.endpoint.ApiEndpoints;
import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.HistoryPeriod;
import tr.mcapi.mod.domain.model.ServerIconTest;
import tr.mcapi.mod.infrastructure.http.HttpTransport;
import tr.mcapi.mod.infrastructure.ratelimit.TokenBucketRateLimiter;
import tr.mcapi.mod.testsupport.MockApiServer;
import tr.mcapi.mod.testsupport.MutableClock;
import tr.mcapi.mod.testsupport.TestSettings;
import tr.mcapi.mod.validation.ServerAddress;

class McapiApiClientTest {
	private MockApiServer server;
	private HttpTransport transport;
	private MutableClock clock;
	private TokenBucketRateLimiter limiter;
	private McapiApiClient client;
	private ServerAddress address;

	@BeforeEach
	void setUp() throws Exception {
		server = MockApiServer.start();
		clock = MutableClock.atEpochSecond(1_800_000_000L);
		transport = new HttpTransport(TestSettings.forServer(server.baseUri()), "test-agent", () -> 0.5, clock);
		limiter = new TokenBucketRateLimiter(30, Duration.ofMinutes(1), clock);
		client = new McapiApiClient(transport, new ApiEndpoints(server.baseUri()), limiter, clock);
		address = ServerAddress.parse("play.example.net");
	}

	@AfterEach
	void tearDown() {
		transport.close();
		server.close();
	}

	@Test
	void fetchesServersPage() throws Exception {
		server.enqueueJson(200, """
				{"success":true,"data":[{"server_id":"00000000-0000-4000-8000-000000000001","hostname":"play.example.net",
				"port":25565,"address":"play.example.net:25565","status":"online","online":true,"stale":false,
				"checked_at":"2026-12-06T09:00:00Z"}],"meta":{"limit":25,"page":1,"nextPage":2,"hasNext":true}}
				""");
		SavedServersResponseDto dto = await(client.fetchServers(1, 25, ApiEndpoints.ServerSort.PLAYERS));
		assertEquals(1, dto.data().size());
		assertEquals("/api/v1/servers", server.requests().get(0).rawPath());
		assertEquals("limit=25&page=1&sort=players", server.requests().get(0).rawQuery());
	}

	private static MockApiServer.Responder image(String type, String source, byte[] body) {
		return exchange -> {
			exchange.getResponseHeaders().set("Content-Type", type);
			exchange.getResponseHeaders().set("X-MCAPI-Icon-Source", source);
			exchange.sendResponseHeaders(200, body.length);
			try (java.io.OutputStream out = exchange.getResponseBody()) {
				out.write(body);
			}
		};
	}

	@Test
	void iconIsTheStoredPngAndEmptyForTheBrandFallback() throws Exception {
		server.enqueue(image("image/png", "stored", ServerIconTest.png(64, 64)));
		server.enqueue(image("image/webp", "brand-fallback", new byte[] {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'}));
		assertEquals(64, await(client.fetchIcon(address)).orElseThrow().width());
		assertTrue(await(client.fetchIcon(address)).isEmpty());
		assertEquals("/api/v1/icon/dynamic", server.requests().get(0).rawPath());
		assertEquals("server=play.example.net", server.requests().get(0).rawQuery());
	}

	@Test
	void status404IsOfflineNotAnError() throws Exception {
		server.enqueueJson(404, """
				{"error":"Minecraft server did not return a usable status.","online":false,"stale":false,
				"reason_code":"TIMEOUT","observed_at":null,"last_attempt_at":"2026-11-08T12:00:00.000Z"}
				""");
		McapiApiClient.StatusResponse response = await(client.fetchStatus(address, Edition.JAVA));
		assertEquals(404, response.httpStatus());
		assertEquals("TIMEOUT", response.body().reasonCode());
		assertEquals("edition=java", server.requests().get(0).rawQuery());
	}

	@Test
	void status404WithNonJsonBodyIsMalformed() {
		server.enqueue(exchange -> MockApiServer.send(exchange, 404, "<html>Not found</html>"));
		assertEquals(McapiApiException.Kind.MALFORMED_RESPONSE, failureOf(client.fetchStatus(address, Edition.JAVA)).kind());
	}

	@Test
	void history404MeansNoSavedHistory() {
		server.enqueueJson(404, "{\"error\":\"not found\"}");
		McapiApiException e = failureOf(client.fetchHistory(address, Edition.JAVA, HistoryPeriod.DAY));
		assertEquals(McapiApiException.Kind.NOT_FOUND, e.kind());
		assertEquals(404, e.httpStatus());
		assertEquals("period=24h", server.requests().get(0).rawQuery());
	}

	@Test
	void badRequestKeepsReasonCode() {
		server.enqueueJson(400, "{\"status\":\"error\",\"error\":\"invalid address\",\"reason_code\":\"PRIVATE_TARGET\"}");
		McapiApiException e = failureOf(client.fetchStatus(address, Edition.UNKNOWN));
		assertEquals(McapiApiException.Kind.BAD_REQUEST, e.kind());
		assertEquals("PRIVATE_TARGET", e.reasonCode().orElseThrow());
	}

	@Test
	void serverErrorAfterRetriesIsApiUnavailable() {
		for (int i = 0; i < 3; i++) {
			server.enqueueJson(503, "{\"error\":\"Server status lookup timed out.\",\"reason_code\":\"LOOKUP_DEADLINE\"}");
		}
		McapiApiException e = failureOf(client.fetchStatus(address, Edition.JAVA));
		assertEquals(McapiApiException.Kind.API_UNAVAILABLE, e.kind());
		assertEquals("LOOKUP_DEADLINE", e.reasonCode().orElseThrow());
	}

	@Test
	void rateLimitBlocksFurtherRequestsLocally() {
		server.enqueueJson(429, "{\"status\":\"error\",\"error\":\"Rate limit exceeded, retry in 1 minute\"}", "Retry-After", "60");
		McapiApiException first = failureOf(client.fetchServers(1, 25, ApiEndpoints.ServerSort.PLAYERS));
		assertEquals(McapiApiException.Kind.RATE_LIMITED, first.kind());
		assertEquals(Duration.ofSeconds(60), first.retryAfter().orElseThrow());

		McapiApiException second = failureOf(client.fetchServers(1, 25, ApiEndpoints.ServerSort.PLAYERS));
		assertEquals(McapiApiException.Kind.RATE_LIMITED, second.kind());
		assertEquals(-1, second.httpStatus(), "refused locally without contacting the API");
		assertEquals(1, server.requestCount());

		clock.advance(Duration.ofSeconds(61));
		server.enqueueJson(200, "{\"success\":true,\"data\":[],\"meta\":{}}");
		assertTrue(client.fetchServers(1, 25, ApiEndpoints.ServerSort.PLAYERS).join().data().isEmpty());
	}

	@Test
	void localBudgetIsEnforced() throws Exception {
		TokenBucketRateLimiter tiny = new TokenBucketRateLimiter(1, Duration.ofMinutes(1), clock);
		McapiApiClient limited = new McapiApiClient(transport, new ApiEndpoints(server.baseUri()), tiny, clock);
		server.enqueueJson(200, "{\"success\":true,\"data\":[]}");
		await(limited.fetchServers(1, 25, ApiEndpoints.ServerSort.ID));
		McapiApiException e = failureOf(limited.fetchServers(2, 25, ApiEndpoints.ServerSort.ID));
		assertEquals(McapiApiException.Kind.RATE_LIMITED, e.kind());
		assertFalse(e.retryAfter().orElseThrow().isNegative());
		assertEquals(1, server.requestCount());
	}

	@Test
	void malformedJsonIsReported() {
		server.enqueueJson(200, "{\"success\":true,\"data\":[");
		server.enqueueJson(200, "[1,2,3]");
		server.enqueueJson(200, "");
		server.enqueueJson(200, "{\"success\":true,\"data\":[{\"port\":\"not-a-number\"}]}");
		for (int i = 0; i < 4; i++) {
			assertEquals(McapiApiException.Kind.MALFORMED_RESPONSE,
					failureOf(client.fetchServers(1, 25, ApiEndpoints.ServerSort.ID)).kind(), "case " + i);
		}
	}
}
