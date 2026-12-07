package tr.mcapi.mod.api.dto;

import java.util.List;
import java.util.Map;

import com.google.gson.annotations.SerializedName;

/** Body of {@code GET /diagnostics/{address}}. All fields may be missing. */
public record DiagnosticsResponseDto(Boolean success, Data data) {
	public record Data(
			@SerializedName("address") String address,
			@SerializedName("edition") String edition,
			@SerializedName("state") String state,
			@SerializedName("checked_at") String checkedAt,
			@SerializedName("duration_ms") Double durationMs,
			@SerializedName("target") Target target,
			@SerializedName("steps") List<Step> steps,
			@SerializedName("server") Server server,
			@SerializedName("scope") String scope
	) {
	}

	public record Target(String host, Integer port) {
	}

	public record Step(String id, String state, String code, Map<String, Object> details) {
	}

	public record Server(
			@SerializedName("connected") Boolean connected,
			@SerializedName("valid") Boolean valid,
			@SerializedName("code") String code,
			@SerializedName("latency_ms") Double latencyMs,
			@SerializedName("version") String version,
			@SerializedName("players_online") Integer playersOnline,
			@SerializedName("players_max") Integer playersMax
	) {
	}
}
