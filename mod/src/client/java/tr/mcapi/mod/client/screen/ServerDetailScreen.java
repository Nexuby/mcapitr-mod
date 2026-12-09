package tr.mcapi.mod.client.screen;

import java.time.Instant;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import tr.mcapi.mod.api.endpoint.ApiEndpoints;
import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.HistoryPeriod;
import tr.mcapi.mod.domain.model.HistorySeries;
import tr.mcapi.mod.domain.model.HistorySummary;
import tr.mcapi.mod.domain.model.ServerHistory;
import tr.mcapi.mod.domain.model.ServerIcon;
import tr.mcapi.mod.domain.model.ServerStatus;
import tr.mcapi.mod.domain.model.ServerSummary;
import tr.mcapi.mod.domain.repository.FavoritesRepository;
import tr.mcapi.mod.domain.service.ServerDataService;
import tr.mcapi.mod.client.compat.Ui;
import tr.mcapi.mod.client.integration.ServerActions;
import tr.mcapi.mod.client.rendering.IconTextures;
import tr.mcapi.mod.client.rendering.UiText;
import tr.mcapi.mod.client.widget.HistoryChart;
import tr.mcapi.mod.ui.DisplayFormat;
import tr.mcapi.mod.ui.LoadState;
import tr.mcapi.mod.ui.RequestTracker;

/**
 * Details for one server: live status from {@code GET /status/{address}} and history from
 * {@code GET /history/{address}} for 24 hours, 7 days or 30 days, plus the player's actions. Requests are made when
 * the screen opens, when the period changes and when the player presses Refresh. The latency shown is measured by
 * MCAPI.TR, not by the player's client.
 */
public final class ServerDetailScreen extends BrandedScreen {
	private static final int LINE = 11;
	private static final int MAX_WIDTH = 440;
	private static final int MAX_MOTD_LINES = 2;
	private static final int ACTION_ROWS_HEIGHT = 24;
	/** From this content width on, server info and history sit side by side so the chart gets real height. */
	private static final int SPLIT_MIN_WIDTH = 460;
	private static final int SPLIT_MAX_WIDTH = 640;
	private static final int INFO_COLUMN_MAX_WIDTH = 220;
	private static final int PERIOD_BUTTON_WIDTH = 34;

	private final ServerSummary server;
	private final ServerDataService data;
	private final RequestTracker<ServerStatus> statusTracker = new RequestTracker<>(Minecraft.getInstance()::execute);
	private final RequestTracker<ServerHistory> historyTracker = new RequestTracker<>(Minecraft.getInstance()::execute);
	private final ZoneId zone = ZoneId.systemDefault();
	private final HistoryChart chart = new HistoryChart(zone);
	private final Map<HistoryPeriod, Button> periodButtons = new EnumMap<>(HistoryPeriod.class);

	private HistoryPeriod period = HistoryPeriod.DAY;
	private LoadState<ServerStatus> status;
	private LoadState<ServerHistory> history;
	private HistorySeries series;
	private static final int ICON_SIZE = 24;
	private Button refreshButton;
	private Button compareButton;
	private Button favoriteButton;
	private int historyTop;

	public ServerDetailScreen(BrowserContext context, Screen parent, ServerSummary server) {
		super(Component.literal(server.address().toDisplayString()), context, parent);
		this.server = server;
		this.data = context.services().serverData();
		context.services().recent().add(server);
	}

	private boolean splitLayout() {
		return width - 20 >= SPLIT_MIN_WIDTH;
	}

	private int contentLeft() {
		int max = splitLayout() ? SPLIT_MAX_WIDTH : MAX_WIDTH;
		return Math.max(10, width / 2 - max / 2);
	}

	private int contentRight() {
		int max = splitLayout() ? SPLIT_MAX_WIDTH : MAX_WIDTH;
		return Math.min(width - 10, width / 2 + max / 2);
	}

	@Override
	protected int contentBottom() {
		return super.contentBottom() - ACTION_ROWS_HEIGHT;
	}

	@Override
	protected void init() {
		int gap = 4;
		int buttonWidth = Math.min(100, (width - 20 - gap * 4) / 5);
		int total = buttonWidth * 5 + gap * 4;
		int x0 = width / 2 - total / 2;
		int row2 = buttonRowY();
		int row1 = row2 - ACTION_ROWS_HEIGHT;
		boolean joinable = ServerActions.canJoin(server.edition());

		Button join = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.action.join"),
				b -> ServerActions.join(this, server.address())).bounds(x0, row1, buttonWidth, BUTTON_HEIGHT).build());
		Button addToList = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.action.add_to_list"),
				b -> addToServerList()).bounds(x0 + (buttonWidth + gap), row1, buttonWidth, BUTTON_HEIGHT).build());
		if (!joinable) {
			join.active = false;
			addToList.active = false;
			join.setTooltip(Tooltip.create(Component.translatable("liveserverbrowser.action.bedrock_unsupported")));
			addToList.setTooltip(Tooltip.create(Component.translatable("liveserverbrowser.action.bedrock_unsupported")));
		} else if (minecraft.level != null) {
			// Opened with the key while playing: vanilla's connect flow expects the player to leave the world first.
			join.active = false;
			join.setTooltip(Tooltip.create(Component.translatable("liveserverbrowser.action.join_in_world")));
		}
		favoriteButton = addRenderableWidget(Button.builder(favoriteLabel(), b -> toggleFavorite())
				.bounds(x0 + 2 * (buttonWidth + gap), row1, buttonWidth, BUTTON_HEIGHT).build());
		compareButton = addRenderableWidget(Button.builder(compareLabel(), b -> toggleCompare())
				.bounds(x0 + 3 * (buttonWidth + gap), row1, buttonWidth, BUTTON_HEIGHT)
				.tooltip(Tooltip.create(Component.translatable("liveserverbrowser.action.compare.tooltip",
						tr.mcapi.mod.domain.service.CompareSet.MAX_SERVERS))).build());
		addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.action.copy"), b -> {
			ServerActions.copy(server.address());
			ServerActions.toast(Component.translatable("liveserverbrowser.name"),
					Component.translatable("liveserverbrowser.toast.copied", server.address().toDisplayString()));
		}).bounds(x0 + 4 * (buttonWidth + gap), row1, buttonWidth, BUTTON_HEIGHT).build());

		x0 = width / 2 - (buttonWidth * 4 + gap * 3) / 2;
		addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.action.diagnose"),
						b -> show(new DiagnosticsScreen(context, this, server)))
				.bounds(x0, row2, buttonWidth, BUTTON_HEIGHT)
				.tooltip(Tooltip.create(Component.translatable("liveserverbrowser.action.diagnose.tooltip"))).build());
		addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.action.web"), b -> openProfile())
				.bounds(x0 + (buttonWidth + gap), row2, buttonWidth, BUTTON_HEIGHT)
				.tooltip(Tooltip.create(Component.translatable("liveserverbrowser.action.web.tooltip"))).build());
		refreshButton = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.button.refresh"),
				b -> refresh()).bounds(x0 + 2 * (buttonWidth + gap), row2, buttonWidth, BUTTON_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.button.back"),
				b -> onClose()).bounds(x0 + 3 * (buttonWidth + gap), row2, buttonWidth, BUTTON_HEIGHT).build());

		periodButtons.clear();
		int periodWidth = PERIOD_BUTTON_WIDTH;
		int px = contentRight() - (periodWidth + 2) * HistoryPeriod.values().length + 2;
		for (HistoryPeriod value : HistoryPeriod.values()) {
			Button button = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.period." + value.apiValue()),
					b -> changePeriod(value)).bounds(px, 0, periodWidth, 14).build());
			button.visible = false; // positioned in extractRenderState once the status block height is known
			periodButtons.put(value, button);
			px += periodWidth + 2;
		}

		if (status == null) {
			loadStatus();
		}
		if (history == null) {
			loadHistory();
		}
		updateButtons();
	}

	private Component compareLabel() {
		boolean added = context.services().compare().contains(server.address(), server.edition());
		return Component.translatable(added ? "liveserverbrowser.action.uncompare" : "liveserverbrowser.action.compare");
	}

	private void toggleCompare() {
		var compare = context.services().compare();
		if (compare.contains(server.address(), server.edition())) {
			compare.remove(server.address(), server.edition());
		} else if (compare.add(server.address(), server.edition(), null) == tr.mcapi.mod.domain.service.CompareSet.AddResult.FULL) {
			ServerActions.toast(Component.translatable("liveserverbrowser.name"),
					Component.translatable("liveserverbrowser.compare.full", tr.mcapi.mod.domain.service.CompareSet.MAX_SERVERS));
		}
		compareButton.setMessage(compareLabel());
	}

	private Component favoriteLabel() {
		boolean saved = context.services().favorites().contains(server.address(), server.edition());
		return Component.translatable(saved ? "liveserverbrowser.action.unfavorite" : "liveserverbrowser.action.favorite");
	}

	private void toggleFavorite() {
		FavoritesRepository favorites = context.services().favorites();
		Component message;
		if (favorites.contains(server.address(), server.edition())) {
			favorites.remove(server.address(), server.edition());
			message = Component.translatable("liveserverbrowser.toast.favorite_removed", server.address().toDisplayString());
		} else {
			message = switch (favorites.add(server.address(), server.edition(), null)) {
				case ADDED -> Component.translatable("liveserverbrowser.toast.favorite_added", server.address().toDisplayString());
				case DUPLICATE -> Component.translatable("liveserverbrowser.toast.favorite_exists");
				case FULL -> Component.translatable("liveserverbrowser.toast.favorite_full", FavoritesRepository.MAX_FAVORITES);
			};
		}
		favoriteButton.setMessage(favoriteLabel());
		ServerActions.toast(Component.translatable("liveserverbrowser.name"), message);
	}

	private void addToServerList() {
		Component message = switch (ServerActions.addToServerList(server.address())) {
			case ADDED -> Component.translatable("liveserverbrowser.toast.list_added", server.address().toDisplayString());
			case ALREADY_PRESENT -> Component.translatable("liveserverbrowser.toast.list_exists");
		};
		ServerActions.toast(Component.translatable("liveserverbrowser.name"), message);
	}

	private void openProfile() {
		String path = "/" + ApiEndpoints.encodePathSegment(server.address().toApiAddress(server.edition().defaultPort()))
				+ (server.edition() == Edition.BEDROCK ? "?bedrock=true" : "");
		openMcapi(path);
	}

	private void loadStatus() {
		statusTracker.start(() -> data.status(server.address(), server.edition()), newState -> {
			status = newState;
			if (newState instanceof LoadState.Loaded<ServerStatus> loaded && loaded.value().icon() != null) {
				context.services().icons().remember(server.address(), server.edition(), loaded.value().icon());
			}
			updateButtons();
		});
	}

	private void loadHistory() {
		HistoryPeriod requested = period;
		historyTracker.start(() -> data.history(server.address(), server.edition(), requested), newState -> {
			history = newState;
			series = newState instanceof LoadState.Loaded<ServerHistory> loaded ? HistorySeries.of(loaded.value()) : null;
			updateButtons();
		});
	}

	private void changePeriod(HistoryPeriod value) {
		if (value != period) {
			period = value;
			loadHistory();
		}
	}

	private void refresh() {
		data.invalidateServer(server.address(), server.edition());
		loadStatus();
		loadHistory();
	}

	private void updateButtons() {
		boolean loading = status instanceof LoadState.Loading<ServerStatus> || history instanceof LoadState.Loading<ServerHistory>;
		if (refreshButton != null) {
			refreshButton.active = !loading;
		}
		for (Map.Entry<HistoryPeriod, Button> entry : periodButtons.entrySet()) {
			entry.getValue().active = entry.getKey() != period && !(history instanceof LoadState.Loading<ServerHistory>);
		}
	}

	@Override
	protected void draw(Ui graphics, int mouseX, int mouseY, float partialTick) {
		Locale locale = UiText.locale(minecraft);
		Instant now = Instant.now();
		int left = contentLeft();
		int right = contentRight();
		boolean split = splitLayout();
		int infoWidth = split ? Math.min(INFO_COLUMN_MAX_WIDTH, (right - left) * 2 / 5) : right - left;

		extractBrandHeader(graphics);
		int y = 22;
		int textLeft = left;
		int textWidth = infoWidth;
		ServerIcon icon = status instanceof LoadState.Loaded<ServerStatus> loaded && loaded.value().icon() != null
				? loaded.value().icon() : context.services().icons().icon(server.address(), server.edition()).orElse(null);
		IconTextures.drawOrPlaceholder(graphics, icon, left, y, ICON_SIZE);
		textLeft = left + ICON_SIZE + 5;
		textWidth = infoWidth - ICON_SIZE - 5;
		y = drawLine(graphics, Component.translatable("liveserverbrowser.detail.edition", UiText.edition(server.edition())),
				textLeft, y, textWidth, UiText.GRAY);
		y = drawStatus(graphics, locale, now, textLeft, textWidth, y);
		y = Math.max(y, textLeft == left ? y : 22 + ICON_SIZE + 2);
		int historyLeft = split ? left + infoWidth + 12 : left;
		historyTop = split ? 25 : y + 4;
		for (Button button : periodButtons.values()) {
			button.setY(historyTop - 3);
			button.visible = true;
		}
		drawHistory(graphics, locale, historyLeft, right - historyLeft, historyTop, mouseX, mouseY);

		drawWidgets(graphics, mouseX, mouseY, partialTick);
		extractPromoFooter(graphics, mouseX, mouseY);
	}

	private int drawStatus(Ui graphics, Locale locale, Instant now, int left, int textWidth, int startY) {
		int y = startY;
		switch (status) {
			case LoadState.Loading<ServerStatus> loading -> {
				graphics.text(font, Component.translatable("liveserverbrowser.detail.loading_status"), left, y, UiText.GRAY, false);
				y += LINE;
				y = drawSnapshot(graphics, locale, now, left, textWidth, y);
			}
			case LoadState.Failed<ServerStatus> failed -> {
				y = drawLine(graphics, UiText.error(failed.error()), left, y, textWidth, UiText.RED);
				if (UiText.isApiSideProblem(failed.error())) {
					y = drawLine(graphics, Component.translatable("liveserverbrowser.error.hint"), left, y, textWidth, UiText.GRAY);
				}
				y = drawSnapshot(graphics, locale, now, left, textWidth, y);
			}
			case LoadState.Loaded<ServerStatus> loaded -> y = drawLiveStatus(graphics, loaded, locale, now, left, textWidth, y);
			case null -> {
			}
		}
		return y;
	}

	private int drawLiveStatus(Ui graphics, LoadState.Loaded<ServerStatus> loaded, Locale locale, Instant now,
			int left, int textWidth, int startY) {
		ServerStatus live = loaded.value();
		int y = startY;
		Component statusLine = Component.translatable("liveserverbrowser.detail.status", UiText.availability(live.availability()));
		graphics.text(font, statusLine, left, y, UiText.availabilityColor(live.availability()), false);
		y += LINE;
		if (live.availability() == Availability.ONLINE || live.availability() == Availability.STALE) {
			Component players = live.playersOnline() == null
					? Component.translatable("liveserverbrowser.detail.players_unknown")
					: Component.translatable("liveserverbrowser.detail.players", DisplayFormat.integer(live.playersOnline(), locale),
							live.playersMax() == null ? UiText.unknown().getString() : DisplayFormat.integer(live.playersMax(), locale));
			y = drawLine(graphics, players, left, y, textWidth, UiText.WHITE);
			if (live.versionName() != null) {
				y = drawLine(graphics, Component.translatable("liveserverbrowser.detail.version", live.versionName()), left, y, textWidth, UiText.WHITE);
			}
			if (live.apiLatencyMs() != null) {
				y = drawLine(graphics, Component.translatable("liveserverbrowser.detail.api_latency",
						DisplayFormat.rounded(live.apiLatencyMs(), locale)), left, y, textWidth, UiText.GRAY);
			}
		}
		if (live.availability() != Availability.ONLINE && live.reasonCode() != null) {
			y = drawLine(graphics, Component.translatable("liveserverbrowser.detail.reason", UiText.reason(live.reasonCode())),
					left, y, textWidth, UiText.GRAY);
		}
		Component observed = live.observedAt() == null
				? Component.translatable("liveserverbrowser.detail.never_observed")
				: Component.translatable("liveserverbrowser.detail.last_observed", UiText.relativeTime(live.observedAt(), now));
		y = drawLine(graphics, observed, left, y, textWidth, UiText.GRAY);
		if (!live.motdLines().isEmpty()) {
			int shown = Math.min(MAX_MOTD_LINES, live.motdLines().size());
			for (int i = 0; i < shown; i++) {
				// Plain text only: formatting codes were stripped and no click or hover events exist.
				y = drawLine(graphics, Component.literal(live.motdLines().get(i)), left + 6, y, textWidth - 6, UiText.WHITE);
			}
		}
		if (loaded.stale()) {
			y = drawLine(graphics, Component.translatable("liveserverbrowser.state.stale", UiText.relativeTime(loaded.storedAt(), now)),
					left, y, textWidth, UiText.YELLOW);
		}
		return y;
	}

	private int drawSnapshot(Ui graphics, Locale locale, Instant now, int left, int textWidth, int y) {
		Component players = server.playersOnline() == null
				? Component.translatable("liveserverbrowser.discover.row.players_unknown")
				: Component.translatable("liveserverbrowser.discover.row.players", DisplayFormat.integer(server.playersOnline(), locale),
						server.playersMax() == null ? UiText.unknown().getString() : DisplayFormat.integer(server.playersMax(), locale));
		Component checked = server.checkedAt() == null ? UiText.unknown() : UiText.relativeTime(server.checkedAt(), now);
		return drawLine(graphics, Component.translatable("liveserverbrowser.detail.snapshot", players, checked), left, y, textWidth, UiText.DARK_GRAY);
	}

	private void drawHistory(Ui graphics, Locale locale, int left, int textWidth, int top, int mouseX, int mouseY) {
		int bottomLimit = contentBottom();
		int titleWidth = textWidth - (PERIOD_BUTTON_WIDTH + 2) * HistoryPeriod.values().length - 4;
		graphics.text(font, UiText.fit(font, Component.translatable("liveserverbrowser.history.title", zone.getId()).getString(), titleWidth),
				left, top, UiText.WHITE, false);
		int y = top + LINE + 2;
		switch (history) {
			case LoadState.Loading<ServerHistory> loading ->
					graphics.text(font, Component.translatable("liveserverbrowser.state.loading"), left, y, UiText.GRAY, false);
			case LoadState.Failed<ServerHistory> failed -> {
				McapiApiException error = failed.error();
				if (error.kind() == McapiApiException.Kind.NOT_FOUND) {
					drawLine(graphics, Component.translatable("liveserverbrowser.history.no_history"), left, y, textWidth, UiText.GRAY);
				} else {
					int next = drawLine(graphics, UiText.error(error), left, y, textWidth, UiText.RED);
					if (UiText.isApiSideProblem(error)) {
						drawLine(graphics, Component.translatable("liveserverbrowser.error.hint"), left, next, textWidth, UiText.GRAY);
					}
				}
			}
			case LoadState.Loaded<ServerHistory> loaded -> {
				if (series == null || loaded.value().points().isEmpty()) {
					drawLine(graphics, Component.translatable("liveserverbrowser.history.no_points"), left, y, textWidth, UiText.GRAY);
					return;
				}
				HistorySummary summary = loaded.value().summary();
				Component peak = summary.peakPlayers() == null ? UiText.unknown() : Component.literal(DisplayFormat.rounded(summary.peakPlayers(), locale));
				Component online = summary.observedOnlinePercentage() == null ? UiText.unknown() : UiText.percent(summary.observedOnlinePercentage(), locale);
				Component coverage = summary.coveragePercentage() == null ? UiText.unknown() : UiText.percent(summary.coveragePercentage(), locale);
				Component summaryText = Component.translatable("liveserverbrowser.history.summary", peak, online, coverage);
				int noteColor = loaded.stale() ? UiText.YELLOW : UiText.DARK_GRAY;
				Component note = loaded.stale()
						? Component.translatable("liveserverbrowser.state.stale", UiText.relativeTime(loaded.storedAt(), Instant.now()))
						: Component.translatable("liveserverbrowser.history.note");
				// The text under the chart is wrapped, so the chart takes whatever height is left above it.
				int footerLines = font.split(summaryText, textWidth).size() + font.split(note, textWidth).size();
				int chartBottom = bottomLimit - footerLines * LINE;
				if (chartBottom - y >= 36) {
					chart.render(graphics, font, locale, series, left, y, textWidth, chartBottom - y, mouseX, mouseY);
					y = chartBottom + 2;
				}
				y = drawLine(graphics, summaryText, left, y, textWidth, UiText.WHITE);
				drawLine(graphics, note, left, y, textWidth, noteColor);
			}
			case null -> {
			}
		}
	}

	/** Draws text wrapped to the available width and returns the y below it. */
	private int drawLine(Ui graphics, Component text, int x, int y, int maxWidth, int color) {
		for (FormattedCharSequence line : font.split(text, Math.max(20, maxWidth))) {
			graphics.text(font, line, x, y, color, false);
			y += LINE;
		}
		return y;
	}

	@Override
	public void removed() {
		statusTracker.cancel();
		historyTracker.cancel();
		if (status instanceof LoadState.Loading<ServerStatus>) {
			status = null;
		}
		if (history instanceof LoadState.Loading<ServerHistory>) {
			history = null;
			series = null;
		}
		super.removed();
	}
}
