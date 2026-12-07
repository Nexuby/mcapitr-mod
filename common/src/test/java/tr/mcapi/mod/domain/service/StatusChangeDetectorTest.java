package tr.mcapi.mod.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import tr.mcapi.mod.domain.model.Availability;

class StatusChangeDetectorTest {
	private final StatusChangeDetector detector = new StatusChangeDetector();
	private final Instant t0 = Instant.parse("2026-12-07T12:00:00Z");

	@Test
	void firstAnswerOnlySetsBaseline() {
		assertTrue(detector.observe("a", Availability.OFFLINE, true, t0).isEmpty());
		assertEquals(Optional.of(StatusChangeDetector.Change.CAME_ONLINE),
				detector.observe("a", Availability.ONLINE, true, t0.plusSeconds(120)));
		assertTrue(detector.observe("a", Availability.ONLINE, true, t0.plusSeconds(240)).isEmpty());
	}

	@Test
	void staleOrUnknownAnswersNeverNotifyNorChangeBaseline() {
		detector.observe("a", Availability.ONLINE, true, t0);
		assertTrue(detector.observe("a", Availability.OFFLINE, false, t0.plusSeconds(120)).isEmpty());
		assertTrue(detector.observe("a", Availability.UNKNOWN, true, t0.plusSeconds(240)).isEmpty());
		assertTrue(detector.observe("a", Availability.STALE, true, t0.plusSeconds(360)).isEmpty());
		assertTrue(detector.observe("a", Availability.ONLINE, true, t0.plusSeconds(480)).isEmpty());
		assertEquals(Optional.of(StatusChangeDetector.Change.WENT_OFFLINE),
				detector.observe("a", Availability.OFFLINE, true, t0.plusSeconds(600)));
	}

	@Test
	void cooldownSuppressesFlappingButTracksState() {
		detector.observe("a", Availability.ONLINE, true, t0);
		assertTrue(detector.observe("a", Availability.OFFLINE, true, t0.plusSeconds(120)).isPresent());
		assertTrue(detector.observe("a", Availability.ONLINE, true, t0.plusSeconds(240)).isEmpty());
		// Still online after the cooldown: nothing new to say.
		assertTrue(detector.observe("a", Availability.ONLINE, true, t0.plus(Duration.ofMinutes(15))).isEmpty());
		assertEquals(Optional.of(StatusChangeDetector.Change.WENT_OFFLINE),
				detector.observe("a", Availability.OFFLINE, true, t0.plus(Duration.ofMinutes(17))));
	}

	@Test
	void serversAreIndependentAndRetainResetsBaseline() {
		detector.observe("a", Availability.ONLINE, true, t0);
		detector.observe("b", Availability.ONLINE, true, t0);
		assertTrue(detector.observe("b", Availability.OFFLINE, true, t0.plusSeconds(120)).isPresent());
		detector.retain(Set.of("b"));
		assertTrue(detector.observe("a", Availability.OFFLINE, true, t0.plusSeconds(240)).isEmpty());
	}
}
