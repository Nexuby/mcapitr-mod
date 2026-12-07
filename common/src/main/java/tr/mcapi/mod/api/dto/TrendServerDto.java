package tr.mcapi.mod.api.dto;

import com.google.gson.annotations.SerializedName;

/** One item of {@code GET /trends} ({@code TrendResponse.data[]}). All fields may be missing. */
public record TrendServerDto(
		@SerializedName("server_id") String serverId,
		@SerializedName("hostname") String hostname,
		@SerializedName("address") String address,
		@SerializedName("port") Integer port,
		@SerializedName("edition") String edition,
		@SerializedName("trend_score") Double trendScore,
		@SerializedName("daily_growth") Double dailyGrowth,
		@SerializedName("is_online") Boolean online,
		@SerializedName("stale") Boolean stale,
		@SerializedName("checked_at") String checkedAt,
		@SerializedName("players_online") Integer playersOnline,
		@SerializedName("players_max") Integer playersMax,
		@SerializedName("version") String version,
		@SerializedName("record_players") Integer recordPlayers,
		@SerializedName("uptime_percentage") Double observedOnlinePercentage
) {
}
