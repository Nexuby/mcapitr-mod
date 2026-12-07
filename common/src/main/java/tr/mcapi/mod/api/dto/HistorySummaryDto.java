package tr.mcapi.mod.api.dto;

import com.google.gson.annotations.SerializedName;

/** {@code data.summary} of the history response. */
public record HistorySummaryDto(
		@SerializedName("samples") Integer samples,
		@SerializedName("online_samples") Integer onlineSamples,
		@SerializedName("offline_samples") Integer offlineSamples,
		@SerializedName("observed_online_percentage") Double observedOnlinePercentage,
		@SerializedName("peak_players") Double peakPlayers,
		@SerializedName("covered_buckets") Integer coveredBuckets,
		@SerializedName("total_buckets") Integer totalBuckets,
		@SerializedName("coverage_percentage") Double coveragePercentage
) {
}