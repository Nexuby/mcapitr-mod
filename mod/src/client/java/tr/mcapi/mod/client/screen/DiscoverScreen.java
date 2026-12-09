package tr.mcapi.mod.client.screen;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import net.minecraft.network.chat.Component;

import tr.mcapi.mod.domain.model.DiscoverPage;
import tr.mcapi.mod.domain.model.ServerSummary;
import tr.mcapi.mod.client.rendering.UiText;
import tr.mcapi.mod.client.widget.ServerRowList;
import tr.mcapi.mod.infrastructure.cache.CacheResult;

/** Saved servers from {@code GET /servers}, most players first, 25 per page. */
public final class DiscoverScreen extends PagedServerScreen<DiscoverPage> {
	public DiscoverScreen(BrowserContext context) {
		super(Tab.DISCOVER, context);
	}

	@Override
	protected CompletableFuture<CacheResult<DiscoverPage>> request(int page) {
		return context.services().serverData().discover(page);
	}

	@Override
	protected List<ServerSummary> servers(DiscoverPage value) {
		return value.servers();
	}

	@Override
	protected List<ServerRowList.Row> rows(DiscoverPage value) {
		Locale locale = UiText.locale(minecraft);
		Instant now = Instant.now();
		List<ServerRowList.Row> rows = new ArrayList<>();
		for (ServerSummary server : value.servers()) {
			rows.add(new ServerRowList.Row(server.address().toDisplayString(), UiText.availability(server.availability()),
					UiText.availabilityColor(server.availability()), UiText.summaryLine(server, locale, now),
					Component.translatable("liveserverbrowser.discover.row.tooltip", server.address().toDisplayString()),
					iconPainter(server.address(), server.edition())));
		}
		return rows;
	}

	@Override
	protected boolean hasNext(DiscoverPage value) {
		return value.hasNext();
	}

	@Override
	protected Integer nextPage(DiscoverPage value) {
		return value.nextPage();
	}

	@Override
	protected int skipped(DiscoverPage value) {
		return value.skippedEntries();
	}

	@Override
	protected Component subtitle(int page) {
		return Component.translatable("liveserverbrowser.discover.subtitle", page);
	}
}
