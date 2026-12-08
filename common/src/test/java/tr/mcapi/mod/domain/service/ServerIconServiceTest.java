package tr.mcapi.mod.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.ServerIcon;
import tr.mcapi.mod.domain.model.ServerIconTest;
import tr.mcapi.mod.testsupport.MutableClock;
import tr.mcapi.mod.validation.ServerAddress;

class ServerIconServiceTest {
	private final List<CompletableFuture<Optional<ServerIcon>>> requests = new ArrayList<>();
	private MutableClock clock;
	private ServerIconService service;
	private ServerAddress address;
	private ServerIcon icon;

	@BeforeEach
	void setUp() throws Exception {
		clock = MutableClock.atEpochSecond(1_800_000_000L);
		service = new ServerIconService(a -> {
			CompletableFuture<Optional<ServerIcon>> request = new CompletableFuture<>();
			requests.add(request);
			return request;
		}, clock);
		address = ServerAddress.parse("play.example.net");
		icon = ServerIcon.fromPng(ServerIconTest.png(64, 64)).orElseThrow();
	}

	@Test
	void asksOnceThenServesTheIconUntilItExpires() {
		assertTrue(service.icon(address, Edition.JAVA).isEmpty());
		assertTrue(service.icon(address, Edition.UNKNOWN).isEmpty());
		assertEquals(1, requests.size());
		requests.get(0).complete(Optional.of(icon));
		assertEquals(icon, service.icon(address, Edition.JAVA).orElseThrow());
		clock.advance(ServerIconService.FOUND_TTL.plusSeconds(1));
		// The old icon stays visible while it is asked for again.
		assertEquals(icon, service.icon(address, Edition.JAVA).orElseThrow());
		assertEquals(2, requests.size());
	}

	@Test
	void bedrockIsNeverRequested() {
		assertTrue(service.icon(address, Edition.BEDROCK).isEmpty());
		assertTrue(requests.isEmpty());
	}

	@Test
	void missingIconIsRememberedForAWhile() {
		service.icon(address, Edition.JAVA);
		requests.get(0).complete(Optional.empty());
		clock.advance(ServerIconService.MISSING_TTL.minusSeconds(1));
		assertTrue(service.icon(address, Edition.JAVA).isEmpty());
		assertEquals(1, requests.size());
		clock.advance(Duration.ofSeconds(2));
		service.icon(address, Edition.JAVA);
		assertEquals(2, requests.size());
	}

	@Test
	void rateLimitWaitsForRetryAfter() {
		service.icon(address, Edition.JAVA);
		requests.get(0).completeExceptionally(new McapiApiException(McapiApiException.Kind.RATE_LIMITED, "limited", -1,
				Duration.ofSeconds(20), null, null));
		clock.advance(Duration.ofSeconds(19));
		service.icon(address, Edition.JAVA);
		assertEquals(1, requests.size());
		clock.advance(Duration.ofSeconds(2));
		service.icon(address, Edition.JAVA);
		assertEquals(2, requests.size());
	}

	@Test
	void otherFailuresRetryAfterAMinute() {
		service.icon(address, Edition.JAVA);
		requests.get(0).completeExceptionally(new McapiApiException(McapiApiException.Kind.NETWORK_UNAVAILABLE, "down"));
		service.icon(address, Edition.JAVA);
		assertEquals(1, requests.size());
		clock.advance(ServerIconService.FAILURE_RETRY.plusSeconds(1));
		service.icon(address, Edition.JAVA);
		assertEquals(2, requests.size());
	}

	@Test
	void rememberedIconNeedsNoRequest() {
		service.remember(address, Edition.JAVA, icon);
		assertEquals(icon, service.icon(address, Edition.JAVA).orElseThrow());
		assertTrue(requests.isEmpty());
	}
}
