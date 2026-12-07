package tr.mcapi.mod.domain.model;

import java.time.Instant;
import java.util.Objects;

/** One history bucket. Null player values mean "no online observation in this bucket", never zero players. */
public record HistoryPoint(
		Instant timestamp,
		int samples,
		int onlineSamples,
		int offlineSamples,
		Double averagePlayers,
		Double minPlayers,
		Double maxPlayers,
		Double averagePing
) {
	public HistoryPoint {
		Objects.requireNonNull(timestamp, "timestamp");
	}
}