package tr.mcapi.mod.infrastructure.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static tr.mcapi.mod.testsupport.TestSettings.await;
import static tr.mcapi.mod.testsupport.TestSettings.failureOf;

import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.config.ApiClientSettings;
import tr.mcapi.mod.testsupport.MockApiServer;
import tr.mcapi.mod.testsupport.TestSettings;

class HttpTransportTest {
	private static final String UA = "LiveServerBrowser/1.0.0 (MCAPI.TR; Fabric; Minecraft/26.3)";

	private MockApiServer server;
	private HttpTransport transport;

	@BeforeEach
	void setUp() throws Exception {
		server = MockApiServer.start();
		transport = new HttpTransport(TestSettings.forServer(server.baseUri()), UA, () -> 0.5, Clock.systemUTC());
	}

	@AfterEach
	void tearDown() {
		transport.close();
		server.close();
	}

	private URI uri(String path) {
		return URI.create(server.baseUri() + path);
	}

	@Test
	void sendsGetWithUserAgentAndReturnsBody() throws Exception {
		server.enqueueJson(200, "{\"ok\":true}");
		HttpTransport.Response response = await(transport.get(uri("/status")));
		assertEquals(200, response.statusCode());
		assertEquals("{\"ok\":true}", new String(response.body(), StandardCharsets.UTF_8));
		MockApiServer.Recorded request = server.requests().get(0);
		assertEquals("GET", request.method());
		assertEquals("/api/v1/status", request.rawPath());
		assertEquals(UA, request.headers().getFirst("User-Agent"));
		assertEquals(0, transport.runningCount());
	}

	@Test
	void retries503ThenSucceeds() throws Exception {
		server.enqueueJson(503, "{\"error\":\"maintenance\"}")
				.enqueueJson(503, "{\"error\":\"maintenance\"}", "Retry-After", "0")
				.enqueueJson(200, "{}");
		assertEquals(200, await(transport.get(uri("/stats"))).statusCode());
		assertEquals(3, server.requestCount());
	}

	@Test
	void stopsRetryingAfterMaxRetries() throws Exception {
		for (int i = 0; i < 3; i++) {
			server.enqueueJson(503, "{}");
		}
		assertEquals(503, await(transport.get(uri("/stats"))).statusCode());
		assertEquals(3, server.requestCount(), "1 attempt + 2 retries");
	}

	@Test
	void doesNotRetryWhenRetryAfterExceedsCap() throws Exception {
		server.enqueueJson(503, "{}", "Retry-After", "120");
		HttpTransport.Response response = await(transport.get(uri("/stats")));
		assertEquals(503, response.statusCode());
		assertEquals("120", response.header("Retry-After").orElseThrow());
		assertEquals(1, server.requestCount());
	}

	@Test
	void doesNotRetry429Or404() throws Exception {
		server.enqueueJson(429, "{}", "Retry-After", "60").enqueueJson(404, "{}");
		assertEquals(429, await(transport.get(uri("/a"))).statusCode());
		assertEquals(404, await(transport.get(uri("/b"))).statusCode());
		assertEquals(2, server.requestCount());
	}

	@Test
	void doesNotFollowRedirects() throws Exception {
		server.enqueueJson(302, "", "Location", "https://evil.example/");
		assertEquals(302, await(transport.get(uri("/servers"))).statusCode());
		assertEquals(1, server.requestCount());
	}

	@Test
	void rejectsOversizedBody() {
		server.enqueueJson(200, "\"" + "x".repeat(70 * 1024) + "\"");
		assertEquals(McapiApiException.Kind.RESPONSE_TOO_LARGE, failureOf(transport.get(uri("/servers"))).kind());
		assertEquals(1, server.requestCount(), "oversized bodies are not retried");
	}

	@Test
	void requestTimeoutIsReportedAndNotRetried() throws Exception {
		ApiClientSettings fast = new ApiClientSettings(server.baseUri(), Duration.ofSeconds(2), Duration.ofMillis(300),
				64 * 1024, 2, 2, 2, Duration.ofMillis(10), Duration.ofSeconds(1), 60);
		try (HttpTransport timeoutTransport = new HttpTransport(fast, UA, () -> 0.5, Clock.systemUTC())) {
			CountDownLatch release = new CountDownLatch(1);
			server.enqueue(exchange -> {
				try {
					release.await(5, TimeUnit.SECONDS);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				MockApiServer.send(exchange, 200, "{}");
			});
			McapiApiException failure = failureOf(timeoutTransport.get(uri("/slow")));
			release.countDown();
			assertEquals(McapiApiException.Kind.TIMEOUT, failure.kind());
			assertEquals(1, server.requestCount());
		}
	}

	@Test
	void connectionFailureIsRetriedThenReportedAsNetworkUnavailable() throws Exception {
		int closedPort;
		try (ServerSocket socket = new ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
			closedPort = socket.getLocalPort();
		}
		URI base = URI.create("http://127.0.0.1:" + closedPort + "/api/v1");
		try (HttpTransport offline = new HttpTransport(TestSettings.forServer(base), UA, () -> 0.5, Clock.systemUTC())) {
			McapiApiException failure = failureOf(offline.get(URI.create(base + "/status")));
			assertEquals(McapiApiException.Kind.NETWORK_UNAVAILABLE, failure.kind());
		}
	}

	@Test
	void cancellationAbortsRequestAndFreesSlot() throws Exception {
		CountDownLatch received = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		server.enqueue(exchange -> {
			received.countDown();
			try {
				release.await(5, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			MockApiServer.send(exchange, 200, "{}");
		});
		CompletableFuture<HttpTransport.Response> future = transport.get(uri("/slow"));
		assertTrue(received.await(5, TimeUnit.SECONDS));
		future.cancel(true);
		assertThrows(CancellationException.class, future::join);
		assertEquals(0, transport.runningCount());
		release.countDown();
	}

	@Test
	void queueIsBoundedAndQueuedRequestsRunLater() throws Exception {
		CountDownLatch release = new CountDownLatch(1);
		MockApiServer.Responder slow = exchange -> {
			try {
				release.await(5, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			MockApiServer.send(exchange, 200, "{}");
		};
		for (int i = 0; i < 4; i++) {
			server.enqueue(slow);
		}
		// 2 running + 2 queued are accepted, the fifth is refused.
		CompletableFuture<?>[] accepted = new CompletableFuture<?>[4];
		for (int i = 0; i < 4; i++) {
			accepted[i] = transport.get(uri("/q" + i));
		}
		assertEquals(McapiApiException.Kind.CLIENT_BUSY, failureOf(transport.get(uri("/q5"))).kind());
		release.countDown();
		CompletableFuture.allOf(accepted).get(10, TimeUnit.SECONDS);
		assertEquals(4, server.requestCount());
		assertEquals(0, transport.runningCount());
	}

	@Test
	void rejectsUrisOutsideTheApiBase() {
		assertThrows(IllegalArgumentException.class, () -> transport.get(URI.create("https://evil.example/api/v1/status")));
		assertThrows(IllegalArgumentException.class, () -> transport.get(URI.create(server.baseUri().toString().replace("/api/v1", "/other"))));
	}

	@Test
	void backoffGrowsExponentiallyWithJitter() {
		ApiClientSettings settings = TestSettings.forServer(server.baseUri());
		try (HttpTransport low = new HttpTransport(settings, UA, () -> 0.0, Clock.systemUTC());
				HttpTransport high = new HttpTransport(settings, UA, () -> 0.999, Clock.systemUTC())) {
			assertEquals(Duration.ofMillis(5), low.backoff(0));
			assertEquals(Duration.ofMillis(20), low.backoff(2));
			assertEquals(Duration.ofMillis(15), high.backoff(0));
			assertEquals(Duration.ofMillis(60), high.backoff(2));
		}
	}

	@Test
	void closedTransportRefusesRequests() {
		transport.close();
		assertEquals(McapiApiException.Kind.CLIENT_BUSY, failureOf(transport.get(uri("/status"))).kind());
	}
}
