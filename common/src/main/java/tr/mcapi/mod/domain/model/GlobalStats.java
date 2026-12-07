package tr.mcapi.mod.domain.model;

/** Platform totals from {@code GET /stats}. Every value may be missing. */
public record GlobalStats(Integer onlineServers, Integer offlineServers, Long activePlayers, Long serverQueries) {
}
