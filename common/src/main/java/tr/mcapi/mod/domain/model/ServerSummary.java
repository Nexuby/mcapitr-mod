package tr.mcapi.mod.domain.model;

import java.time.Instant;
import java.util.Objects;

import tr.mcapi.mod.validation.ServerAddress;

/**
 * A server from the discovery list (latest saved snapshot, no live probe).
 * Nullable numbers mean "not reported", never zero.
 */
public record ServerSummary(
		String serverId,
		ServerAddress address,
		Edition edition,
		Availability availability,
		Integer playersOnline,
		Integer playersMax,
		String version,
		Integer apiPingMs,
		Instant checkedAt,
		Instant observedAt
) {
	public ServerSummary {
		Objects.requireNonNull(address, "address");
		Objects.requireNonNull(edition, "edition");
		Objects.requireNonNull(availability, "availability");
	}
}