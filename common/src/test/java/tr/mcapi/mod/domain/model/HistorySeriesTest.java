package tr.mcapi.mod.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

class HistorySeriesTest {
	private static final HistorySummary EMPTY_SUMMARY = new HistorySummary(0, 0, 0, null, null, 0, 0, null);

	private static HistoryPoint online(String time, double average, double min, double max) {
		return new HistoryPoint(Instant.parse(time), 2, 2, 0, average, min, max, 30.0);
	}

	@Test
	void buildsAlignedGridWithGapsForMissingBuckets() {
		ServerHistory history = new ServerHistory(HistoryPeriod.DAY,
				Instant.parse("2026-12-05T09:31:52Z"), Instant.parse("2026-12-06T09:31:52Z"), 3600, EMPTY_SUMMARY,
				List.of(
						online("2026-12-05T09:00:00Z", 10, 8, 12),
						new HistoryPoint(Instant.parse("2026-12-05T11:00:00Z"), 1, 0, 1, null, null, null, null),
						new HistoryPoint(Instant.parse("2026-12-05T12:00:00Z"), 0, 0, 0, null, null, null, null),
						online("2026-12-06T09:00:00Z", 20, 18, 25)),
				null);
		HistorySeries series = HistorySeries.of(history);

		assertEquals(25, series.slots().size(), "24h of hourly buckets from 09:00 to 09:00 inclusive");
		assertEquals(Instant.parse("2026-12-05T09:00:00Z"), series.slots().get(0).start());
		assertEquals(HistorySeries.SlotState.ONLINE, series.slots().get(0).state());
		assertEquals(HistorySeries.SlotState.NO_DATA, series.slots().get(1).state(), "missing bucket is a gap");
		assertEquals(HistorySeries.SlotState.OFFLINE, series.slots().get(2).state(), "offline-only bucket");
		assertNull(series.slots().get(2).averagePlayers(), "offline is never drawn as zero players");
		assertEquals(HistorySeries.SlotState.NO_DATA, series.slots().get(3).state(), "zero samples is a gap");
		assertEquals(HistorySeries.SlotState.ONLINE, series.slots().get(24).state());
		assertTrue(series.hasPlayerData());
		assertEquals(25.0, series.maxObservedPlayers());
	}

	@Test
	void ignoresPointsOutsideOrOffTheGrid() {
		ServerHistory history = new ServerHistory(HistoryPeriod.DAY,
				Instant.parse("2026-12-05T10:00:00Z"), Instant.parse("2026-12-05T12:30:00Z"), 3600, EMPTY_SUMMARY,
				List.of(
						online("2026-12-05T09:00:00Z", 1, 1, 1),
						online("2026-12-05T10:30:00Z", 2, 2, 2),
						online("2026-12-05T13:00:00Z", 3, 3, 3),
						online("2026-12-05T11:00:00Z", 4, 3, 5)),
				null);
		HistorySeries series = HistorySeries.of(history);
		assertEquals(3, series.slots().size());
		assertEquals(HistorySeries.SlotState.NO_DATA, series.slots().get(0).state());
		assertEquals(4.0, series.slots().get(1).averagePlayers());
		assertEquals(HistorySeries.SlotState.NO_DATA, series.slots().get(2).state());
	}

	@Test
	void emptyHistoryHasNoPlayerData() {
		ServerHistory history = new ServerHistory(HistoryPeriod.WEEK,
				Instant.parse("2026-11-29T00:00:00Z"), Instant.parse("2026-12-06T00:00:00Z"), 3600, EMPTY_SUMMARY,
				List.of(), null);
		HistorySeries series = HistorySeries.of(history);
		assertEquals(169, series.slots().size());
		assertFalse(series.hasPlayerData());
		assertEquals(0.0, series.maxObservedPlayers());
	}

	@Test
	void gridSizeIsBounded() {
		ServerHistory history = new ServerHistory(HistoryPeriod.MONTH,
				Instant.parse("2020-01-01T00:00:00Z"), Instant.parse("2026-01-01T00:00:00Z"), 60, EMPTY_SUMMARY,
				List.of(), null);
		assertEquals(HistorySeries.MAX_SLOTS, HistorySeries.of(history).slots().size());
	}
}
