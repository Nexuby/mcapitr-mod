package tr.mcapi.mod.fabric.screen;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import net.minecraft.network.chat.Component;

import tr.mcapi.mod.domain.model.ServerSummary;
import tr.mcapi.mod.domain.model.TrendPage;
import tr.mcapi.mod.domain.model.TrendServer;
import tr.mcapi.mod.fabric.rendering.UiText;
import tr.mcapi.mod.fabric.widget.ServerRowList;
import tr.mcapi.mod.infrastructure.cache.CacheResult;
import tr.mcapi.mod.ui.DisplayFormat;

/**
 * The API's trend ranking ({@code GET /trends}) in its own order. Daily change is the change in MCAPI.TR user
 * queries, not in players, and is labelled that way.
 */
public final class TrendingScreen extends PagedServerScreen<TrendPage> {
	public TrendingScreen(BrowserContext context) {
		super(Tab.TRENDING, context);
	}

	@Override
	protected CompletableFuture<CacheResult<TrendPage>> request(int page) {
		return context.services().serverData().trends(page);
	}

	@Override
	protected List<ServerSummary> servers(TrendPage value) {
		return value.servers().stream().map(TrendServer::server).toList();
	}

	@Override
	protected List<ServerRowList.Row> rows(TrendPage value) {
		Locale locale = UiText.locale(minecraft);
		Instant now = Instant.now();
		List<ServerRowList.Row> rows = new ArrayList<>();
		for (TrendServer trend : value.servers()) {
			ServerSummary server = trend.server();
			Component badge = trend.trendScore() == null ? UiText.availability(server.availability())
					: Component.translatable("liveserverbrowser.trending.score", DisplayFormat.rounded(trend.trendScore(), locale));
			String interest = trend.dailyGrowth() == null ? null
					: Component.translatable("liveserverbrowser.trending.interest", signedPercent(trend.dailyGrowth(), locale)).getString();
			String second = UiText.summaryLine(server, locale, now, interest);
			Component tooltip = Component.translatable("liveserverbrowser.trending.tooltip",
					trend.recordPlayers() == null ? UiText.unknown() : Component.literal(DisplayFormat.integer(trend.recordPlayers(), locale)),
					trend.observedOnlinePercentage() == null ? UiText.unknown() : UiText.percent(trend.observedOnlinePercentage(), locale));
			rows.add(new ServerRowList.Row("#" + trend.rank() + "  " + server.address().toDisplayString(), badge, UiText.ACCENT,
					second, tooltip, iconPainter(server.address(), server.edition())));
		}
		return rows;
	}

	private static String signedPercent(double value, Locale locale) {
		// The percent sign follows the language file (Turkish writes it first: +%50).
		return (value > 0 ? "+" : value < 0 ? "-" : "") + UiText.percent(Math.abs(value), locale).getString();
	}

	@Override
	protected boolean hasNext(TrendPage value) {
		return value.hasNext();
	}

	@Override
	protected Integer nextPage(TrendPage value) {
		return value.nextPage();
	}

	@Override
	protected int skipped(TrendPage value) {
		return value.skippedEntries();
	}

	@Override
	protected Component subtitle(int page) {
		return Component.translatable("liveserverbrowser.trending.subtitle", page);
	}
}
