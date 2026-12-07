package tr.mcapi.mod.domain.model;

import java.util.Objects;

/**
 * A server from {@code GET /trends}, in the API's own order (the score is never recomputed here).
 *
 * @param dailyGrowth change in user queries between two 24-hour windows, in percent; not a player-count change
 * @param recordPlayers highest player count within MCAPI.TR's recorded observations
 * @param observedOnlinePercentage share of recent observations in which the server answered; not time-based uptime
 */
public record TrendServer(
		int rank,
		ServerSummary server,
		Double trendScore,
		Double dailyGrowth,
		Integer recordPlayers,
		Double observedOnlinePercentage
) {
	public TrendServer {
		Objects.requireNonNull(server, "server");
	}
}
