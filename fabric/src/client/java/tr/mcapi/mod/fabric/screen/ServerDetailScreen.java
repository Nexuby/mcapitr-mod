package tr.mcapi.mod.fabric.screen;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.HistoryPeriod;
import tr.mcapi.mod.domain.model.HistorySeries;
import tr.mcapi.mod.domain.model.HistorySummary;
import tr.mcapi.mod.domain.model.ServerHistory;
import tr.mcapi.mod.domain.model.ServerStatus;
import tr.mcapi.mod.domain.model.ServerSummary;
import tr.mcapi.mod.domain.service.ServerDataService;
import tr.mcapi.mod.fabric.rendering.UiText;
import tr.mcapi.mod.fabric.widget.HistoryChart;
import tr.mcapi.mod.ui.DisplayFormat;
import tr.mcapi.mod.ui.LoadState;
import tr.mcapi.mod.ui.RequestTracker;

/**
 * Details for one server: live status from {@code GET /status/{address}} (requested when the player opens the
 * screen or presses Refresh) and the 24-hour history chart from {@code GET /history/{address}?period=24h}.
 * The latency shown is MCAPI.TR's measurement; the player's own ping is not measured in this version.
 */
public final class ServerDetailScreen extends Screen {
	private static final int LINE = 11;
	private static final int MAX_WIDTH = 420;
	private static final int MAX_MOTD_LINES = 2;
	private static final int BUTTON_ROW_OFFSET = 28;

	private final Screen parent;
	private final ServerDataService data;
	private final ServerSummary server;
	private final RequestTracker<ServerStatus> statusTracker;
	private final RequestTracker<ServerHistory> historyTracker;
	private final ZoneId zone = ZoneId.systemDefault();
	private final HistoryChart chart = new HistoryChart(zone);

	private LoadState<ServerStatus> status;
	private LoadState<ServerHistory> history;
	private HistorySeries series;
	private Button refreshButton;

	public ServerDetailScreen(Screen parent, ServerDataService data, ServerSummary server) {
		super(Component.translatable("mcapitr.screen.detail.title"));
		this.parent = parent;
		this.data = data;
		this.server = server;
		this.statusTracker = new RequestTracker<>(Minecraft.getInstance()::execute);
		this.historyTracker = new RequestTracker<>(Minecraft.getInstance()::execute);
	}

	@Override
	protected void init() {
		int centerX = width / 2;
		int buttonY = height - BUTTON_ROW_OFFSET;
		refreshButton = addRenderableWidget(Button.builder(Component.translatable("mcapitr.button.refresh"),
				button -> refresh()).bounds(centerX - 104, buttonY, 100, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("mcapitr.button.back"),
				button -> onClose()).bounds(centerX + 4, buttonY, 100, 20).build());
		if (status == null) {
			loadStatus();
		}
		if (history == null) {
			loadHistory();
		}
		updateButtons();
	}

	private void loadStatus() {
		statusTracker.start(() -> data.status(server.address(), server.edition()), newState -> {
			status = newState;
			updateButtons();
		});
	}

	private void loadHistory() {
		historyTracker.start(() -> data.history(server.address(), server.edition(), HistoryPeriod.DAY), newState -> {
			history = newState;
			series = newState instanceof LoadState.Loaded<ServerHistory> loaded ? HistorySeries.of(loaded.value()) : null;
			updateButtons();
		});
	}

	private void refresh() {
		data.invalidateServer(server.address(), server.edition());
		loadStatus();
		loadHistory();
	}

	private void updateButtons() {
		if (refreshButton != null) {
			refreshButton.active = !(status instanceof LoadState.Loading<ServerStatus>)
					&& !(history instanceof LoadState.Loading<ServerHistory>);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		Locale locale = UiText.locale(minecraft);
		Instant now = Instant.now();
		int left = Math.max(10, width / 2 - MAX_WIDTH / 2);
		int right = Math.min(width - 10, width / 2 + MAX_WIDTH / 2);
		int textWidth = right - left;

		graphics.centeredText(font, title, width / 2, 6, UiText.GRAY);
		graphics.centeredText(font, Component.literal(font.plainSubstrByWidth(server.address().toDisplayString(), textWidth)),
				width / 2, 17, UiText.WHITE);

		int y = 32;
		Component edition = Component.translatable("mcapitr.detail.edition", UiText.edition(server.edition()));
		graphics.text(font, edition, left, y, UiText.GRAY, false);
		y += LINE;
		y = drawStatus(graphics, locale, now, left, textWidth, y);
		drawHistory(graphics, locale, left, textWidth, y + 4, mouseX, mouseY);

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	private int drawStatus(GuiGraphicsExtractor graphics, Locale locale, Instant now, int left, int textWidth, int startY) {
		int y = startY;
		switch (status) {
			case LoadState.Loading<ServerStatus> _ -> {
				graphics.text(font, Component.translatable("mcapitr.detail.loading_status"), left, y, UiText.GRAY, false);
				y += LINE;
				y = drawSnapshot(graphics, locale, now, left, textWidth, y);
			}
			case LoadState.Failed<ServerStatus> failed -> {
				y = drawLine(graphics, UiText.error(failed.error()), left, y, textWidth, UiText.RED);
				if (UiText.isApiSideProblem(failed.error())) {
					y = drawLine(graphics, Component.translatable("mcapitr.error.hint"), left, y, textWidth, UiText.GRAY);
				}
				y = drawSnapshot(graphics, locale, now, left, textWidth, y);
			}
			case LoadState.Loaded<ServerStatus> loaded -> y = drawLiveStatus(graphics, loaded, locale, now, left, textWidth, y);
			case null -> {
			}
		}
		return y;
	}

	private int drawLiveStatus(GuiGraphicsExtractor graphics, LoadState.Loaded<ServerStatus> loaded, Locale locale, Instant now,
			int left, int textWidth, int startY) {
		ServerStatus live = loaded.value();
		int y = startY;
		Component statusLabel = UiText.availability(live.availability());
		Component statusLine = Component.translatable("mcapitr.detail.status", statusLabel);
		graphics.text(font, statusLine, left, y, UiText.availabilityColor(live.availability()), false);
		y += LINE;
		if (live.availability() == Availability.ONLINE || live.availability() == Availability.STALE) {
			Component players = live.playersOnline() == null
					? Component.translatable("mcapitr.detail.players_unknown")
					: Component.translatable("mcapitr.detail.players", DisplayFormat.integer(live.playersOnline(), locale),
							live.playersMax() == null ? UiText.unknown().getString() : DisplayFormat.integer(live.playersMax(), locale));
			y = drawLine(graphics, players, left, y, textWidth, UiText.WHITE);
			if (live.versionName() != null) {
				y = drawLine(graphics, Component.translatable("mcapitr.detail.version", live.versionName()), left, y, textWidth, UiText.WHITE);
			}
			if (live.apiLatencyMs() != null) {
				y = drawLine(graphics, Component.translatable("mcapitr.detail.api_latency",
						DisplayFormat.rounded(live.apiLatencyMs(), locale)), left, y, textWidth, UiText.GRAY);
			}
		}
		if (live.availability() != Availability.ONLINE && live.reasonCode() != null) {
			y = drawLine(graphics, Component.translatable("mcapitr.detail.reason", UiText.reason(live.reasonCode())),
					left, y, textWidth, UiText.GRAY);
		}
		Component observed = live.observedAt() == null
				? Component.translatable("mcapitr.detail.never_observed")
				: Component.translatable("mcapitr.detail.last_observed", UiText.relativeTime(live.observedAt(), now));
		y = drawLine(graphics, observed, left, y, textWidth, UiText.GRAY);
		if (!live.motdLines().isEmpty()) {
			y = drawLine(graphics, Component.translatable("mcapitr.detail.motd"), left, y, textWidth, UiText.GRAY);
			int shown = Math.min(MAX_MOTD_LINES, live.motdLines().size());
			for (int i = 0; i < shown; i++) {
				// Plain text only: formatting codes were stripped and no click or hover events exist.
				y = drawLine(graphics, Component.literal(live.motdLines().get(i)), left + 6, y, textWidth - 6, UiText.WHITE);
			}
		}
		if (loaded.stale()) {
			y = drawLine(graphics, Component.translatable("mcapitr.state.stale", UiText.relativeTime(loaded.storedAt(), now)),
					left, y, textWidth, UiText.YELLOW);
		}
		return y;
	}

	private int drawSnapshot(GuiGraphicsExtractor graphics, Locale locale, Instant now, int left, int textWidth, int y) {
		Component players = server.playersOnline() == null
				? Component.translatable("mcapitr.discover.row.players_unknown")
				: Component.translatable("mcapitr.discover.row.players", DisplayFormat.integer(server.playersOnline(), locale),
						server.playersMax() == null ? UiText.unknown().getString() : DisplayFormat.integer(server.playersMax(), locale));
		Component checked = server.checkedAt() == null ? UiText.unknown() : UiText.relativeTime(server.checkedAt(), now);
		return drawLine(graphics, Component.translatable("mcapitr.detail.snapshot", players, checked), left, y, textWidth, UiText.DARK_GRAY);
	}

	private void drawHistory(GuiGraphicsExtractor graphics, Locale locale, int left, int textWidth, int top, int mouseX, int mouseY) {
		int bottomLimit = height - BUTTON_ROW_OFFSET - 4;
		graphics.text(font, Component.translatable("mcapitr.history.title", zone.getId()), left, top, UiText.WHITE, false);
		int y = top + LINE;
		switch (history) {
			case LoadState.Loading<ServerHistory> _ ->
					graphics.text(font, Component.translatable("mcapitr.state.loading"), left, y, UiText.GRAY, false);
			case LoadState.Failed<ServerHistory> failed -> {
				McapiApiException error = failed.error();
				if (error.kind() == McapiApiException.Kind.NOT_FOUND) {
					drawLine(graphics, Component.translatable("mcapitr.history.no_history"), left, y, textWidth, UiText.GRAY);
				} else {
					int next = drawLine(graphics, UiText.error(error), left, y, textWidth, UiText.RED);
					if (UiText.isApiSideProblem(error)) {
						drawLine(graphics, Component.translatable("mcapitr.error.hint"), left, next, textWidth, UiText.GRAY);
					}
				}
			}
			case LoadState.Loaded<ServerHistory> loaded -> {
				if (series == null || loaded.value().points().isEmpty()) {
					drawLine(graphics, Component.translatable("mcapitr.history.no_points"), left, y, textWidth, UiText.GRAY);
					return;
				}
				int footerLines = 3;
				int chartBottom = bottomLimit - footerLines * LINE;
				if (chartBottom - y >= 40) {
					chart.render(graphics, font, locale, series, left, y, textWidth, chartBottom - y, mouseX, mouseY);
					y = chartBottom + 2;
				}
				HistorySummary summary = loaded.value().summary();
				Component peak = summary.peakPlayers() == null ? UiText.unknown() : Component.literal(DisplayFormat.rounded(summary.peakPlayers(), locale));
				Component online = summary.observedOnlinePercentage() == null ? UiText.unknown() : UiText.percent(summary.observedOnlinePercentage(), locale);
				Component coverage = summary.coveragePercentage() == null ? UiText.unknown() : UiText.percent(summary.coveragePercentage(), locale);
				y = drawLine(graphics, Component.translatable("mcapitr.history.summary", peak, online, coverage), left, y, textWidth, UiText.WHITE);
				y = drawLine(graphics, Component.translatable("mcapitr.history.legend"), left, y, textWidth, UiText.GRAY);
				int noteColor = loaded.stale() ? UiText.YELLOW : UiText.DARK_GRAY;
				Component note = loaded.stale()
						? Component.translatable("mcapitr.state.stale", UiText.relativeTime(loaded.storedAt(), Instant.now()))
						: Component.translatable("mcapitr.history.note");
				drawLine(graphics, note, left, y, textWidth, noteColor);
			}
			case null -> {
			}
		}
	}

	/** Draws one line, cut to the available width, and returns the next line's y. */
	private int drawLine(GuiGraphicsExtractor graphics, Component text, int x, int y, int maxWidth, int color) {
		String resolved = text.getString();
		String cut = font.plainSubstrByWidth(resolved, maxWidth);
		graphics.text(font, cut, x, y, color, false);
		return y + LINE;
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

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
