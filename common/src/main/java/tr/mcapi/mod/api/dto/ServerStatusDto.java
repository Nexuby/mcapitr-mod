package tr.mcapi.mod.api.dto;

import com.google.gson.annotations.SerializedName;

/**
 * Body of a 200 {@code GET /status/{address}} ({@code ServerStatus} / {@code CompactServerStatus}) and, for a 404,
 * the offline error body which shares {@code online}, {@code stale}, {@code reason_code}, {@code error} and the
 * timestamps. {@code mods}, {@code plugins} and {@code query_data} are not read.
 */
public record ServerStatusDto(
		@SerializedName("query") QueryDto query,
		@SerializedName("server_id") String serverId,
		@SerializedName("online") Boolean online,
		@SerializedName("stale") Boolean stale,
		@SerializedName("error") String error,
		@SerializedName("reason_code") String reasonCode,
		@SerializedName("version") VersionDto version,
		@SerializedName("players") PlayersDto players,
		@SerializedName("motd") MotdDto motd,
		@SerializedName("roundTripLatency") Double roundTripLatency,
		@SerializedName("latency_source") String latencySource,
		@SerializedName("checked_at") String checkedAt,
		@SerializedName("observed_at") String observedAt,
		@SerializedName("last_attempt_at") String lastAttemptAt,
		@SerializedName("cache_expires_at") String cacheExpiresAt,
		@SerializedName("favicon") String favicon
) {
}