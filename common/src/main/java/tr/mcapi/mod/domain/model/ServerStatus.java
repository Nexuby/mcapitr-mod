package tr.mcapi.mod.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Live status from {@code GET /status/{address}}. An OFFLINE result is a successful API answer (HTTP 404 with a
 * reason code), not an API failure.
 *
 * @param apiLatencyMs round trip measured by MCAPI.TR's probe, not by the player's client
 * @param icon         the advertised favicon, or null when absent or rejected by {@link ServerIcon}
 */
public record ServerStatus(
		Availability availability,
		Integer playersOnline,
		Integer playersMax,
		String versionName,
		Integer protocol,
		List<String> motdLines,
		Double apiLatencyMs,
		String latencySource,
		String reasonCode,
		Instant observedAt,
		Instant lastAttemptAt,
		ServerIcon icon
) {
	public ServerStatus {
		Objects.requireNonNull(availability, "availability");
		motdLines = motdLines == null ? List.of() : List.copyOf(motdLines);
	}
}