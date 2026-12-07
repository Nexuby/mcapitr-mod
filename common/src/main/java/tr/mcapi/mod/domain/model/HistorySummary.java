package tr.mcapi.mod.domain.model;

/**
 * Summary of a history window as calculated by MCAPI.TR. {@code observedOnlinePercentage} is the share of
 * recorded observations that were online, not time-based uptime.
 */
public record HistorySummary(
		int samples,
		int onlineSamples,
		int offlineSamples,
		Double observedOnlinePercentage,
		Double peakPlayers,
		int coveredBuckets,
		int totalBuckets,
		Double coveragePercentage
) {
}