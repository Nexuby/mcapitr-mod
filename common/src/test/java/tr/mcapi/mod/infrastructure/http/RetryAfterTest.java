package tr.mcapi.mod.infrastructure.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class RetryAfterTest {
	private final Instant now = Instant.parse("2026-12-06T09:00:00Z");

	@Test
	void parsesDelaySeconds() {
		assertEquals(Optional.of(Duration.ofSeconds(60)), RetryAfter.parse("60", now));
		assertEquals(Optional.of(Duration.ofSeconds(5)), RetryAfter.parse(" 5 ", now));
	}

	@Test
	void parsesHttpDate() {
		assertEquals(Optional.of(Duration.ofSeconds(90)), RetryAfter.parse("Sun, 06 Dec 2026 09:01:30 GMT", now));
		assertEquals(Optional.of(Duration.ZERO), RetryAfter.parse("Sun, 06 Dec 2026 08:00:00 GMT", now));
	}

	@Test
	void capsHugeValuesAndIgnoresGarbage() {
		assertEquals(Optional.of(Duration.ofHours(24)), RetryAfter.parse("99999999999", now));
		assertTrue(RetryAfter.parse("soon", now).isEmpty());
		assertTrue(RetryAfter.parse("-5", now).isEmpty());
		assertTrue(RetryAfter.parse(null, now).isEmpty());
		assertTrue(RetryAfter.parse("", now).isEmpty());
	}
}
