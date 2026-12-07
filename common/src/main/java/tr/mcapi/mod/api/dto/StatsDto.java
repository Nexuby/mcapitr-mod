package tr.mcapi.mod.api.dto;

/** Body of {@code GET /stats} (only the platform totals the mod shows; other fields are ignored). */
public record StatsDto(
		Long totalRequests,
		Long serverQueries,
		Integer onlineServers,
		Integer offlineServers,
		Long activePlayers
) {
}
