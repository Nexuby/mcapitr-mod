package tr.mcapi.mod.domain.model;

import java.time.Instant;
import java.util.List;

/**
 * One numbered page of the discovery list.
 *
 * @param skippedEntries entries the API returned that were dropped because their address failed validation
 */
public record DiscoverPage(
		List<ServerSummary> servers,
		int page,
		Integer nextPage,
		boolean hasNext,
		Instant asOf,
		int skippedEntries
) {
	public DiscoverPage {
		servers = List.copyOf(servers);
	}
}