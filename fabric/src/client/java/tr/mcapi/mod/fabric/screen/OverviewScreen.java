package tr.mcapi.mod.fabric.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;


import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.Favorite;
import tr.mcapi.mod.domain.model.GlobalStats;
import tr.mcapi.mod.domain.model.ServerSummary;
import tr.mcapi.mod.domain.model.TrendPage;
import tr.mcapi.mod.domain.model.TrendServer;
import tr.mcapi.mod.fabric.rendering.UiText;
import tr.mcapi.mod.ui.DisplayFormat;
import tr.mcapi.mod.ui.LoadState;
import tr.mcapi.mod.ui.RequestTracker;
import tr.mcapi.mod.validation.InvalidServerAddressException;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * Start page: address lookup, platform totals ({@code GET /stats}), the top of the trend ranking
 * ({@code GET /trends}, page 1, shared cache with the Trending tab), favorites, servers opened in this session and
 * a short introduction to MCAPI.TR. Two requests at most when it opens, both cached for several minutes.
 */
public final class OverviewScreen extends TabbedScreen {
	private static final int LINE = 11;
	private static final int MAX_WIDTH = 460;
	private static final int TOP_TRENDS = 5;
	private static final int QUICK_ENTRIES = 4;

	private record Link(int x, int y, int width, ServerSummary server) {
	}

	private final RequestTracker<GlobalStats> statsTracker = new RequestTracker<>(Minecraft.getInstance()::execute);
	private final RequestTracker<TrendPage> trendTracker = new RequestTracker<>(Minecraft.getInstance()::execute);
	private final List<Link> links = new ArrayList<>();
	private LoadState<GlobalStats> stats;
	private LoadState<TrendPage> trends;
	private EditBox addressBox;
	private Button editionButton;
	private Edition lookupEdition = Edition.JAVA;
	private Component lookupError;

	public OverviewScreen(BrowserContext context) {
		super(Tab.OVERVIEW, context);
	}

	private int left() {
		return Math.max(10, width / 2 - MAX_WIDTH / 2);
	}

	private int right() {
		return Math.min(width - 10, width / 2 + MAX_WIDTH / 2);
	}

	@Override
	protected void initContent() {
		int left = left();
		int right = right();
		int y = CONTENT_TOP;
		int buttonsWidth = 70 + 4 + 60;
		String previous = addressBox == null ? "" : addressBox.getValue();
		addressBox = addRenderableWidget(new EditBox(font, left, y, right - left - buttonsWidth - 4, BUTTON_HEIGHT,
				Component.translatable("liveserverbrowser.lookup.label")));
		addressBox.setMaxLength(300);
		addressBox.setHint(Component.translatable("liveserverbrowser.lookup.hint"));
		addressBox.setValue(previous);
		addressBox.setResponder(text -> lookupError = null);
		editionButton = addRenderableWidget(Button.builder(UiText.edition(lookupEdition), b -> toggleEdition())
				.bounds(right - buttonsWidth, y, 60, BUTTON_HEIGHT)
				.tooltip(Tooltip.create(Component.translatable("liveserverbrowser.lookup.edition.tooltip"))).build());
		addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.lookup.go"), b -> lookup())
				.bounds(right - 70, y, 70, BUTTON_HEIGHT).build());

		int centerX = width / 2;
		addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.promo.visit"), b -> openMcapi(null))
				.bounds(centerX - 154, buttonRowY(), 150, BUTTON_HEIGHT)
				.tooltip(Tooltip.create(Component.translatable("liveserverbrowser.promo.tooltip"))).build());
		addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.button.close"), b -> onClose())
				.bounds(centerX + 4, buttonRowY(), 150, BUTTON_HEIGHT).build());

		if (stats == null) {
			statsTracker.start(() -> context.services().serverData().stats(), state -> stats = state);
		}
		if (trends == null) {
			trendTracker.start(() -> context.services().serverData().trends(1), state -> trends = state);
		}
		setInitialFocus(addressBox);
	}

	private void toggleEdition() {
		lookupEdition = lookupEdition == Edition.JAVA ? Edition.BEDROCK : Edition.JAVA;
		editionButton.setMessage(UiText.edition(lookupEdition));
	}

	private void lookup() {
		String input = addressBox.getValue().strip();
		try {
			ServerAddress address = ServerAddress.parse(input);
			Edition edition = lookupEdition;
			if (address.port() == ServerAddress.DEFAULT_BEDROCK_PORT) {
				edition = Edition.BEDROCK;
			} else if (edition == Edition.BEDROCK && !input.matches(".*:\\d{1,5}$")) {
				address = ServerAddress.of(address.host(), ServerAddress.DEFAULT_BEDROCK_PORT);
			}
			ServerSummary summary = new ServerSummary(null, address, edition, Availability.UNKNOWN, null, null, null, null, null, null);
			minecraft.gui.setScreen(new ServerDetailScreen(context, this, summary));
		} catch (InvalidServerAddressException e) {
			lookupError = Component.translatable("liveserverbrowser.lookup.invalid." + e.reason().name().toLowerCase(Locale.ROOT));
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (addressBox != null && addressBox.isFocused()
				&& (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
			lookup();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	protected void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		links.clear();
		Locale locale = UiText.locale(minecraft);
		int left = left();
		int right = right();
		int y = CONTENT_TOP + BUTTON_HEIGHT + 3;
		if (lookupError != null) {
			graphics.text(font, UiText.fit(font, lookupError.getString(), right - left), left, y, UiText.RED, false);
		}
		y += LINE + 2;

		int bottom = contentBottom();
		boolean twoColumns = right - left >= 360;
		int columnGap = 12;
		int columnWidth = twoColumns ? (right - left - columnGap) / 2 : right - left;
		int leftColumnX = left;
		int rightColumnX = twoColumns ? left + columnWidth + columnGap : left;

		int leftY = y;
		leftY = drawStats(graphics, locale, leftColumnX, leftY, columnWidth);
		leftY = drawPromoCard(graphics, leftColumnX, leftY + 4, columnWidth, bottom);

		int rightY = twoColumns ? y : leftY + 4;
		rightY = drawTrends(graphics, locale, rightColumnX, rightY, columnWidth, bottom);
		rightY = drawQuickList(graphics, Component.translatable("liveserverbrowser.overview.favorites"), favoriteSummaries(),
				Component.translatable("liveserverbrowser.overview.favorites_empty"), rightColumnX, rightY + 4, columnWidth, bottom);
		drawQuickList(graphics, Component.translatable("liveserverbrowser.overview.recent"), context.services().recent().list(),
				Component.translatable("liveserverbrowser.overview.recent_empty"), rightColumnX, rightY + 4, columnWidth, bottom);

		for (Link link : links) {
			if (mouseX >= link.x() && mouseX < link.x() + link.width() && mouseY >= link.y() - 1 && mouseY < link.y() + LINE - 1) {
				graphics.horizontalLine(link.x(), link.x() + link.width() - 1, link.y() + font.lineHeight, UiText.ACCENT);
				graphics.setTooltipForNextFrame(font, UiText.tooltipLines(font, Component.translatable("liveserverbrowser.discover.row.tooltip",
						link.server().address().toDisplayString())), mouseX, mouseY);
			}
		}
	}

	private int heading(GuiGraphicsExtractor graphics, Component text, int x, int y) {
		graphics.text(font, text, x, y, UiText.ACCENT, false);
		return y + LINE + 1;
	}

	private int drawStats(GuiGraphicsExtractor graphics, Locale locale, int x, int y, int width) {
		y = heading(graphics, Component.translatable("liveserverbrowser.overview.platform"), x, y);
		switch (stats) {
			case LoadState.Loaded<GlobalStats> loaded -> {
				GlobalStats value = loaded.value();
				y = line(graphics, Component.translatable("liveserverbrowser.overview.online_servers", number(value.onlineServers(), locale)), x, y, width, UiText.WHITE);
				y = line(graphics, Component.translatable("liveserverbrowser.overview.players", number(value.activePlayers(), locale)), x, y, width, UiText.WHITE);
				y = line(graphics, Component.translatable("liveserverbrowser.overview.queries", number(value.serverQueries(), locale)), x, y, width, UiText.GRAY);
			}
			case LoadState.Failed<GlobalStats> failed -> y = line(graphics, UiText.error(failed.error()), x, y, width, UiText.RED);
			case LoadState.Loading<GlobalStats> _ -> y = line(graphics, Component.translatable("liveserverbrowser.state.loading"), x, y, width, UiText.GRAY);
			case null -> {
			}
		}
		return y;
	}

	private static String number(Number value, Locale locale) {
		return value == null ? UiText.unknown().getString() : DisplayFormat.integer(value.longValue(), locale);
	}

	private int drawPromoCard(GuiGraphicsExtractor graphics, int x, int y, int width, int bottom) {
		List<FormattedCharSequence> lines = font.split(Component.translatable("liveserverbrowser.promo.card"), width - 12);
		int height = 6 + LINE + lines.size() * (font.lineHeight + 1) + 4;
		if (y + height > bottom) {
			return y;
		}
		graphics.fill(x, y, x + width, y + height, 0x55102030);
		graphics.outline(x, y, width, height, 0x664FC3F7);
		graphics.text(font, Component.translatable("liveserverbrowser.promo.card_title"), x + 6, y + 5, UiText.ACCENT, false);
		int lineY = y + 5 + LINE;
		for (FormattedCharSequence line : lines) {
			graphics.text(font, line, x + 6, lineY, UiText.GRAY, false);
			lineY += font.lineHeight + 1;
		}
		return y + height;
	}

	private int drawTrends(GuiGraphicsExtractor graphics, Locale locale, int x, int y, int width, int bottom) {
		y = heading(graphics, Component.translatable("liveserverbrowser.overview.trending"), x, y);
		switch (trends) {
			case LoadState.Loaded<TrendPage> loaded -> {
				List<TrendServer> top = loaded.value().servers();
				if (top.isEmpty()) {
					y = line(graphics, Component.translatable("liveserverbrowser.list.empty"), x, y, width, UiText.GRAY);
				}
				for (int i = 0; i < Math.min(TOP_TRENDS, top.size()) && y + LINE <= bottom; i++) {
					TrendServer trend = top.get(i);
					String players = trend.server().playersOnline() == null ? ""
							: "  " + Component.translatable("liveserverbrowser.overview.players_short",
									DisplayFormat.integer(trend.server().playersOnline(), locale)).getString();
					y = link(graphics, "#" + trend.rank() + " " + trend.server().address().toDisplayString(), players, trend.server(), x, y, width);
				}
			}
			case LoadState.Failed<TrendPage> failed -> y = line(graphics, UiText.error(failed.error()), x, y, width, UiText.RED);
			case LoadState.Loading<TrendPage> _ -> y = line(graphics, Component.translatable("liveserverbrowser.state.loading"), x, y, width, UiText.GRAY);
			case null -> {
			}
		}
		return y;
	}

	private List<ServerSummary> favoriteSummaries() {
		List<ServerSummary> result = new ArrayList<>();
		for (Favorite favorite : context.services().favorites().list()) {
			result.add(new ServerSummary(null, favorite.address(), favorite.edition(), Availability.UNKNOWN, null, null, null, null, null, null));
		}
		return result;
	}

	private int drawQuickList(GuiGraphicsExtractor graphics, Component title, List<ServerSummary> servers, Component empty,
			int x, int y, int width, int bottom) {
		if (y + LINE * 2 > bottom) {
			return y;
		}
		y = heading(graphics, title, x, y);
		if (servers.isEmpty()) {
			return line(graphics, empty, x, y, width, UiText.DARK_GRAY);
		}
		for (int i = 0; i < Math.min(QUICK_ENTRIES, servers.size()) && y + LINE <= bottom; i++) {
			ServerSummary server = servers.get(i);
			y = link(graphics, server.address().toDisplayString(), "  " + UiText.edition(server.edition()).getString(), server, x, y, width);
		}
		return y;
	}

	private int link(GuiGraphicsExtractor graphics, String text, String suffix, ServerSummary server, int x, int y, int width) {
		String shown = UiText.fit(font, text, Math.max(20, width - font.width(suffix)));
		graphics.text(font, shown, x, y, UiText.WHITE, false);
		graphics.text(font, UiText.fit(font, suffix, width - font.width(shown)), x + font.width(shown), y, UiText.GRAY, false);
		links.add(new Link(x, y, font.width(shown), server));
		return y + LINE;
	}

	private int line(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
		graphics.text(font, UiText.fit(font, text.getString(), width), x, y, color, false);
		return y + LINE;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			for (Link link : links) {
				if (event.x() >= link.x() && event.x() < link.x() + link.width() && event.y() >= link.y() - 1 && event.y() < link.y() + LINE - 1) {
					minecraft.gui.setScreen(new ServerDetailScreen(context, this, link.server()));
					return true;
				}
			}
		}
		return false;
	}

	@Override
	public void removed() {
		statsTracker.cancel();
		trendTracker.cancel();
		if (stats instanceof LoadState.Loading<GlobalStats>) {
			stats = null;
		}
		if (trends instanceof LoadState.Loading<TrendPage>) {
			trends = null;
		}
		super.removed();
	}
}
