package tr.mcapi.mod.api.dto;

import com.google.gson.annotations.SerializedName;

/** One bucket of {@code data.points}. */
public record HistoryPointDto(
		@SerializedName("timestamp") String timestamp,
		@SerializedName("samples") Integer samples,
		@SerializedName("online_samples") Integer onlineSamples,
		@SerializedName("offline_samples") Integer offlineSamples,
		@SerializedName("average_players") Double averagePlayers,
		@SerializedName("min_players") Double minPlayers,
		@SerializedName("max_players") Double maxPlayers,
		@SerializedName("average_ping") Double averagePing
) {
}