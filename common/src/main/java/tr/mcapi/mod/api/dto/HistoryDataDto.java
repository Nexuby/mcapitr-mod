package tr.mcapi.mod.api.dto;

import java.util.List;

import com.google.gson.annotations.SerializedName;

/** {@code data} of the history response. */
public record HistoryDataDto(
		@SerializedName("server_id") String serverId,
		@SerializedName("address") String address,
		@SerializedName("period") String period,
		@SerializedName("from") String from,
		@SerializedName("to") String to,
		@SerializedName("bucket_seconds") Integer bucketSeconds,
		@SerializedName("summary") HistorySummaryDto summary,
		@SerializedName("points") List<HistoryPointDto> points,
		@SerializedName("transitions") List<HistoryTransitionDto> transitions,
		@SerializedName("measurement") String measurement
) {
}