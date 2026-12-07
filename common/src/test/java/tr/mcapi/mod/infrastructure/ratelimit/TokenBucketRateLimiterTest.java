package tr.mcapi.mod.infrastructure.ratelimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import tr.mcapi.mod.testsupport.MutableClock;

class TokenBucketRateLimiterTest {
	private final MutableClock clock = MutableClock.atEpochSecond(1_000_000);

	@Test
	void allowsBurstUpToCapacityThenRefuses() {
		TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(30, Duration.ofMinutes(1), clock);
		for (int i = 0; i < 30; i++) {
			assertTrue(limiter.tryAcquire(), "token " + i);
		}
		assertFalse(limiter.tryAcquire());
		Duration wait = limiter.timeUntilAvailable();
		assertTrue(wait.toMillis() >= 1990 && wait.toMillis() <= 2010, wait.toString());
	}

	@Test
	void refillsOverTimeWithoutExceedingCapacity() {
		TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(30, Duration.ofMinutes(1), clock);
		for (int i = 0; i < 30; i++) {
			limiter.tryAcquire();
		}
		clock.advance(Duration.ofSeconds(4));
		assertTrue(limiter.tryAcquire());
		assertTrue(limiter.tryAcquire());
		assertFalse(limiter.tryAcquire());

		clock.advance(Duration.ofHours(1));
		int granted = 0;
		while (limiter.tryAcquire()) {
			granted++;
		}
		assertEquals(30, granted);
	}

	@Test
	void blockForStopsAllRequestsUntilDeadline() {
		TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(30, Duration.ofMinutes(1), clock);
		limiter.blockFor(Duration.ofSeconds(60));
		assertFalse(limiter.tryAcquire());
		assertEquals(Duration.ofSeconds(60), limiter.timeUntilAvailable());
		clock.advance(Duration.ofSeconds(59));
		assertFalse(limiter.tryAcquire());
		clock.advance(Duration.ofSeconds(1));
		assertTrue(limiter.tryAcquire());
	}

	@Test
	void shorterBlockDoesNotShortenLongerBlock() {
		TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, Duration.ofMinutes(1), clock);
		limiter.blockFor(Duration.ofSeconds(60));
		limiter.blockFor(Duration.ofSeconds(5));
		clock.advance(Duration.ofSeconds(10));
		assertFalse(limiter.tryAcquire());
	}
}
