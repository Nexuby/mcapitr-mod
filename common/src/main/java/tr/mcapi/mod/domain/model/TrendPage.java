package tr.mcapi.mod.domain.model;

import java.util.List;

/** One numbered page of the trend ranking. */
public record TrendPage(List<TrendServer> servers, int page, Integer nextPage, boolean hasNext, int skippedEntries) {
	public TrendPage {
		servers = List.copyOf(servers);
	}
}
