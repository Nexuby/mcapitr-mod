package tr.mcapi.mod.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * History points placed on a regular bucket grid so that charts can show gaps.
 *
 * <p>The grid starts at {@code from} rounded down to a bucket boundary and ends at the bucket containing
 * {@code to}. A bucket without a point, or with zero samples, is {@link SlotState#NO_DATA}. A bucket that only has
 * offline observations is {@link SlotState#OFFLINE}. Neither is ever drawn as zero players.
 */
public final class HistorySeries {
	/** Upper bound on grid size; the API returns at most 169 points per window. */
	public static final int MAX_SLOTS = 1000;

	public enum SlotState { NO_DATA, OFFLINE, ONLINE }

	public record Slot(Instant start, SlotState state, Double averagePlayers, Double minPlayers, Double maxPlayers,
			int onlineSamples, int offlineSamples) {
	}

	private final List<Slot> slots;
	private final Duration bucket;

	private HistorySeries(List<Slot> slots, Duration bucket) {
		this.slots = slots;
		this.bucket = bucket;
	}

	public static HistorySeries of(ServerHistory history) {
		long bucketSeconds = history.bucketSeconds();
		long fromEpoch = history.from().getEpochSecond();
		long toEpoch = history.to().getEpochSecond();
		long start = Math.floorDiv(fromEpoch, bucketSeconds) * bucketSeconds;
		long count = toEpoch < start ? 0 : Math.floorDiv(toEpoch - start, bucketSeconds) + 1;
		int size = (int) Math.min(count, MAX_SLOTS);

		HistoryPoint[] byIndex = new HistoryPoint[size];
		for (HistoryPoint point : history.points()) {
			long offset = point.timestamp().getEpochSecond() - start;
			if (offset < 0 || offset % bucketSeconds != 0) {
				continue; // not on the grid; ignore rather than guess
			}
			long index = offset / bucketSeconds;
			if (index < size) {
				byIndex[(int) index] = point;
			}
		}
		List<Slot> slots = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			Instant slotStart = Instant.ofEpochSecond(start + i * bucketSeconds);
			HistoryPoint point = byIndex[i];
			if (point == null || point.samples() <= 0) {
				slots.add(new Slot(slotStart, SlotState.NO_DATA, null, null, null, 0, 0));
			} else if (point.averagePlayers() == null) {
				SlotState state = point.offlineSamples() > 0 ? SlotState.OFFLINE : SlotState.NO_DATA;
				slots.add(new Slot(slotStart, state, null, null, null, point.onlineSamples(), point.offlineSamples()));
			} else {
				slots.add(new Slot(slotStart, SlotState.ONLINE, point.averagePlayers(), point.minPlayers(),
						point.maxPlayers(), point.onlineSamples(), point.offlineSamples()));
			}
		}
		return new HistorySeries(Collections.unmodifiableList(slots), Duration.ofSeconds(bucketSeconds));
	}

	public List<Slot> slots() {
		return slots;
	}

	public Duration bucket() {
		return bucket;
	}

	public boolean hasPlayerData() {
		return slots.stream().anyMatch(slot -> slot.state() == SlotState.ONLINE);
	}

	/** Largest observed value in the window (bucket maximum when reported, otherwise the average); 0 if none. */
	public double maxObservedPlayers() {
		double max = 0;
		for (Slot slot : slots) {
			if (slot.state() != SlotState.ONLINE) {
				continue;
			}
			double value = slot.maxPlayers() != null ? slot.maxPlayers() : slot.averagePlayers();
			max = Math.max(max, value);
		}
		return max;
	}
}
