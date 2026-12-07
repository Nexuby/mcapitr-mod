package tr.mcapi.mod.api.dto;

import com.google.gson.annotations.SerializedName;

/** One item of {@code GET /servers} ({@code SavedServersResponse.data[]}). All fields may be missing. */
public record SavedServerDto(
		@SerializedName("server_id") String serverId,
		@SerializedName("hostname") String hostname,
		@SerializedName("address") String address,
		@SerializedName("port") Integer port,
		@SerializedName("status") String status,
		@SerializedName("online") Boolean online,
		@SerializedName("stale") Boolean stale,
		@SerializedName("last_snapshot_online") Boolean lastSnapshotOnline,
		@SerializedName("checked_at") String checkedAt,
		@SerializedName("players_online") Integer playersOnline,
		@SerializedName("players_max") Integer playersMax,
		@SerializedName("version") String version,
		@SerializedName("protocol") Integer protocol,
		@SerializedName("ping") Integer ping,
		@SerializedName("edition") String edition,
		@SerializedName("observed_at") String observedAt
) {
}