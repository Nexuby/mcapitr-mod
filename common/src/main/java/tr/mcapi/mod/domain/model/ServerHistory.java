package tr.mcapi.mod.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Saved observation history for one period. */
public record ServerHistory(
		HistoryPeriod period,
		Instant from,
		Instant to,
		int bucketSeconds,
		HistorySummary summary,
		List<HistoryPoint> points,
		String measurementNote
) {
	public ServerHistory {
		Objects.requireNonNull(period, "period");
		Objects.requireNonNull(from, "from");
		Objects.requireNonNull(to, "to");
		Objects.requireNonNull(summary, "summary");
		if (bucketSeconds <= 0) {
			throw new IllegalArgumentException("bucketSeconds must be positive");
		}
		points = List.copyOf(points);
	}
}