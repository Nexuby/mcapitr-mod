package tr.mcapi.mod.client.screen;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.HistoryPeriod;
import tr.mcapi.mod.domain.model.HistoryPoint;
import tr.mcapi.mod.domain.model.ServerHistory;
import tr.mcapi.mod.domain.model.ServerIcon;
import tr.mcapi.mod.domain.model.ServerStatus;
import tr.mcapi.mod.domain.model.ServerSummary;
import tr.mcapi.mod.domain.service.CompareSet;
import tr.mcapi.mod.client.compat.Compat;
import tr.mcapi.mod.client.compat.Ui;
import tr.mcapi.mod.client.rendering.IconTextures;
import tr.mcapi.mod.client.rendering.UiText;
import tr.mcapi.mod.ui.DisplayFormat;
import tr.mcapi.mod.ui.LoadState;
import tr.mcapi.mod.ui.RequestTracker;

/**
 * Side-by-side view of 2 to 5 servers picked with "Compare" on the server page: live status from {@code /status}
 * and the last 24 hours from {@code /history}. Values that MCAPI.TR did not return are shown as "-", never guessed.
 * Each server has its own colour in the table header and in the chart. Requests go through the shared cache, so
 * reopening the tab within a minute sends nothing.
 */
public final class CompareScreen extends TabbedScreen {
	static final int[] COLORS = {0xFF4FC3F7, 0xFFFFB74D, 0xFF81C784, 0xFFE57373, 0xFFBA68C8};
	/** Server icon in a column header, as tall as a line of text. */
	private static final int HEADER_ICON = 9;
	private static final int MAX_WIDTH = 520;
	private static final int LABEL_WIDTH = 124;
	private static final int LINE = 11;
	private static final int ROWS = 7;

	private final Map<String, LoadState<ServerStatus>> statuses = new HashMap<>();
	private final Map<String, LoadState<ServerHistory>> histories = new HashMap<>();
	private final List<RequestTracker<?>> trackers = new ArrayList<>();
	private List<CompareSet.Entry> entries = List.of();

	public CompareScreen(BrowserContext context) {
		super(Tab.COMPARE, context);
	}

	@Override
	protected void initContent() {
		int y = buttonRowY();
		int centerX = width / 2;
		Button refresh = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.button.refresh"), b -> load(true))
				.bounds(centerX - 154, y, 100, BUTTON_HEIGHT).build());
		Button clear = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.compare.clear"), b -> {
			context.services().compare().clear();
			rebuildWidgets();
		}).bounds(centerX - 50, y, 100, BUTTON_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.button.close"), b -> onClose())
				.bounds(centerX + 54, y, 100, BUTTON_HEIGHT).build());
		entries = context.services().compare().list();
		refresh.active = entries.size() >= CompareSet.MIN_SERVERS;
		clear.active = !entries.isEmpty();
		boolean missing = entries.stream().anyMatch(entry -> !statuses.containsKey(entry.key()) || !histories.containsKey(entry.key()));
		if (entries.size() >= CompareSet.MIN_SERVERS && missing) {
			load(false);
		}
	}

	private void load(boolean force) {
		cancelAll();
		for (CompareSet.Entry entry : entries) {
			if (force) {
				context.services().serverData().invalidateServer(entry.address(), entry.edition());
			}
			RequestTracker<ServerStatus> status = new RequestTracker<>(Minecraft.getInstance()::execute);
			status.start(() -> context.services().serverData().status(entry.address(), entry.edition()),
					state -> statuses.put(entry.key(), state));
			RequestTracker<ServerHistory> history = new RequestTracker<>(Minecraft.getInstance()::execute);
			history.start(() -> context.services().serverData().history(entry.address(), entry.edition(), HistoryPeriod.DAY),
					state -> histories.put(entry.key(), state));
			trackers.add(status);
			trackers.add(history);
		}
	}

	private void cancelAll() {
		trackers.forEach(RequestTracker::cancel);
		trackers.clear();
	}

	@Override
	public void removed() {
		cancelAll();
		// Cancelled requests never report back; drop their "loading" state so returning to this screen reloads.
		statuses.values().removeIf(state -> state instanceof LoadState.Loading<ServerStatus>);
		histories.values().removeIf(state -> state instanceof LoadState.Loading<ServerHistory>);
		super.removed();
	}

	private int tableLeft() {
		return Math.max(8, width / 2 - MAX_WIDTH / 2);
	}

	private int tableRight() {
		return Math.min(width - 8, width / 2 + MAX_WIDTH / 2);
	}

	private int columnWidth() {
		return (tableRight() - tableLeft() - LABEL_WIDTH) / Math.max(1, entries.size());
	}

	@Override
	protected void extractContent(Ui graphics, int mouseX, int mouseY, float partialTick) {
		int centerX = width / 2;
		if (entries.size() < CompareSet.MIN_SERVERS) {
			int middle = (CONTENT_TOP + contentBottom()) / 2;
			graphics.centeredText(font, Component.translatable("liveserverbrowser.compare.empty", entries.size(), CompareSet.MAX_SERVERS),
					centerX, middle - 16, UiText.GRAY);
			int y = middle - 2;
			for (var part : font.split(Component.translatable("liveserverbrowser.compare.empty_hint"), Math.min(360, width - 20))) {
				graphics.centeredText(font, part, centerX, y, UiText.DARK_GRAY);
				y += font.lineHeight + 2;
			}
			for (CompareSet.Entry entry : entries) {
				y += 4;
				graphics.centeredText(font, name(entry), centerX, y, COLORS[0]);
				y += font.lineHeight;
			}
			return;
		}
		Locale locale = UiText.locale(minecraft);
		int left = tableLeft();
		int top = CONTENT_TOP;
		int columnWidth = columnWidth();
		graphics.fill(left - 2, top - 2, tableRight() + 2, top + ROWS * LINE + LINE, UiText.PANEL);
		String[] labels = {"name", "status", "players", "version", "latency", "peak", "observed"};
		for (int row = 1; row < labels.length; row++) {
			graphics.text(font, UiText.fit(font, Component.translatable("liveserverbrowser.compare.row." + labels[row]).getString(), LABEL_WIDTH - 4),
					left, top + row * LINE + 2, UiText.GRAY, false);
		}
		for (int i = 0; i < entries.size(); i++) {
			CompareSet.Entry entry = entries.get(i);
			int x = left + LABEL_WIDTH + i * columnWidth;
			int color = COLORS[i % COLORS.length];
			graphics.fill(x, top + 2, x + 6, top + 8, color);
			IconTextures.drawOrPlaceholder(graphics, icon(entry), x + 9, top, HEADER_ICON);
			boolean overRemove = isOverRemove(i, mouseX, mouseY);
			graphics.text(font, UiText.fit(font, name(entry), columnWidth - 34), x + 9 + HEADER_ICON + 3, top + 1, UiText.WHITE, true);
			graphics.text(font, "x", x + columnWidth - 10, top + 1, overRemove ? UiText.RED : UiText.DARK_GRAY, false);
			List<String> values = values(entry, locale);
			for (int row = 0; row < values.size(); row++) {
				int valueColor = row == 0 ? statusColor(entry) : UiText.WHITE;
				graphics.text(font, UiText.fit(font, values.get(row), columnWidth - 6), x, top + (row + 1) * LINE + 2, valueColor, false);
			}
		}
		if (mouseY >= top && mouseY < top + LINE && mouseX >= left + LABEL_WIDTH) {
			int index = (mouseX - left - LABEL_WIDTH) / Math.max(1, columnWidth);
			if (index >= 0 && index < entries.size()) {
				graphics.tooltip(font, UiText.tooltipLines(font, isOverRemove(index, mouseX, mouseY)
						? Component.translatable("liveserverbrowser.compare.remove")
						: Component.translatable("liveserverbrowser.compare.open", entries.get(index).address().toDisplayString())), mouseX, mouseY);
			}
		}
		int chartTop = top + ROWS * LINE + LINE + 6;
		if (contentBottom() - chartTop >= 40) {
			extractChart(graphics, left, chartTop, tableRight(), contentBottom(), locale);
		}
	}

	/** The icon from the loaded status, else from the icon service (which asks for it once). */
	private ServerIcon icon(CompareSet.Entry entry) {
		if (statuses.get(entry.key()) instanceof LoadState.Loaded<ServerStatus> loaded && loaded.value().icon() != null) {
			return loaded.value().icon();
		}
		return context.services().icons().icon(entry.address(), entry.edition()).orElse(null);
	}

	private String name(CompareSet.Entry entry) {
		return entry.name() != null ? entry.name() : entry.address().toDisplayString();
	}

	private int statusColor(CompareSet.Entry entry) {
		return statuses.get(entry.key()) instanceof LoadState.Loaded<ServerStatus> loaded
				? UiText.availabilityColor(loaded.value().availability()) : UiText.GRAY;
	}

	private List<String> values(CompareSet.Entry entry, Locale locale) {
		String dash = "-";
		String loading = Component.translatable("liveserverbrowser.compare.loading").getString();
		List<String> values = new ArrayList<>(ROWS - 1);
		LoadState<ServerStatus> statusState = statuses.get(entry.key());
		if (statusState instanceof LoadState.Loaded<ServerStatus> loaded) {
			ServerStatus status = loaded.value();
			values.add(UiText.availability(status.availability()).getString());
			values.add(status.playersOnline() == null ? dash : DisplayFormat.integer(status.playersOnline(), locale)
					+ (status.playersMax() == null ? "" : " / " + DisplayFormat.integer(status.playersMax(), locale)));
			values.add(status.versionName() == null || status.versionName().isBlank() ? dash : status.versionName());
			values.add(status.apiLatencyMs() == null ? dash
					: Component.translatable("liveserverbrowser.compare.ms", DisplayFormat.rounded(status.apiLatencyMs(), locale)).getString());
		} else {
			String value = statusState instanceof LoadState.Failed<ServerStatus> ? dash : loading;
			for (int i = 0; i < 4; i++) {
				values.add(value);
			}
		}
		LoadState<ServerHistory> historyState = histories.get(entry.key());
		if (historyState instanceof LoadState.Loaded<ServerHistory> loaded) {
			var summary = loaded.value().summary();
			values.add(summary.peakPlayers() == null ? dash : DisplayFormat.integer(Math.round(summary.peakPlayers()), locale));
			values.add(summary.observedOnlinePercentage() == null ? dash : UiText.percent(summary.observedOnlinePercentage(), locale).getString());
		} else {
			String value = historyState instanceof LoadState.Failed<ServerHistory> ? dash : loading;
			values.add(value);
			values.add(value);
		}
		return values;
	}

	private void extractChart(Ui graphics, int left, int top, int right, int bottom, Locale locale) {
		graphics.fill(left - 2, top, right + 2, bottom, UiText.PANEL);
		graphics.text(font, Component.translatable("liveserverbrowser.compare.chart"), left, top + 3, UiText.GRAY, false);
		Instant from = null;
		Instant to = null;
		double max = 0;
		for (CompareSet.Entry entry : entries) {
			if (histories.get(entry.key()) instanceof LoadState.Loaded<ServerHistory> loaded) {
				ServerHistory history = loaded.value();
				from = from == null || history.from().isBefore(from) ? history.from() : from;
				to = to == null || history.to().isAfter(to) ? history.to() : to;
				for (HistoryPoint point : history.points()) {
					if (point.averagePlayers() != null) {
						max = Math.max(max, point.averagePlayers());
					}
				}
			}
		}
		int plotLeft = left + 30;
		int plotRight = right - 4;
		int plotTop = top + 16;
		int plotBottom = bottom - 4;
		if (from == null || to == null || !to.isAfter(from) || plotRight - plotLeft < 20) {
			graphics.centeredText(font, Component.translatable("liveserverbrowser.compare.chart_empty"), (left + right) / 2,
					(plotTop + plotBottom) / 2 - 4, UiText.DARK_GRAY);
			return;
		}
		long ceiling = DisplayFormat.niceCeiling(max);
		graphics.text(font, DisplayFormat.integer(ceiling, locale), left, plotTop - 4, UiText.DARK_GRAY, false);
		graphics.text(font, "0", left, plotBottom - 8, UiText.DARK_GRAY, false);
		graphics.fill(plotLeft, plotBottom, plotRight, plotBottom + 1, 0x66FFFFFF);
		graphics.fill(plotLeft, plotTop, plotRight, plotTop + 1, 0x22FFFFFF);
		double span = to.toEpochMilli() - from.toEpochMilli();
		int plotHeight = plotBottom - plotTop;
		for (int i = 0; i < entries.size(); i++) {
			if (!(histories.get(entries.get(i).key()) instanceof LoadState.Loaded<ServerHistory> loaded)) {
				continue;
			}
			int color = COLORS[i % COLORS.length];
			long bucketMillis = loaded.value().bucketSeconds() * 1000L;
			Integer previousX = null;
			Integer previousY = null;
			Instant previousTime = null;
			for (HistoryPoint point : loaded.value().points()) {
				if (point.averagePlayers() == null) {
					previousX = null;
					continue;
				}
				int x = plotLeft + (int) Math.round((point.timestamp().toEpochMilli() - from.toEpochMilli()) / span * (plotRight - plotLeft - 1));
				int y = plotBottom - 1 - (int) Math.round(point.averagePlayers() / ceiling * (plotHeight - 2));
				graphics.fill(x, y - 1, x + 1, y + 1, color);
				// Connect only neighbouring buckets; a missing observation stays a visible gap.
				if (previousX != null && point.timestamp().toEpochMilli() - previousTime.toEpochMilli() <= bucketMillis * 3 / 2) {
					graphics.fill(previousX, y - 1, x + 1, y, color);
					graphics.fill(previousX, Math.min(previousY, y) - 1, previousX + 1, Math.max(previousY, y), color);
				}
				previousX = x;
				previousY = y;
				previousTime = point.timestamp();
			}
		}
	}

	private boolean isOverRemove(int index, double mouseX, double mouseY) {
		int x = tableLeft() + LABEL_WIDTH + index * columnWidth() + columnWidth() - 12;
		return mouseY >= CONTENT_TOP && mouseY < CONTENT_TOP + LINE && mouseX >= x && mouseX < x + 10;
	}

	@Override
	protected boolean onClick(double mouseX, double mouseY, int button, boolean doubleClick) {
		if (super.onClick(mouseX, mouseY, button, doubleClick)) {
			return true;
		}
		if (!Compat.isLeftButton(button) || entries.size() < CompareSet.MIN_SERVERS
				|| mouseY < CONTENT_TOP || mouseY >= CONTENT_TOP + LINE) {
			return false;
		}
		int index = (int) (mouseX - tableLeft() - LABEL_WIDTH) / Math.max(1, columnWidth());
		if (mouseX < tableLeft() + LABEL_WIDTH || index < 0 || index >= entries.size()) {
			return false;
		}
		CompareSet.Entry entry = entries.get(index);
		if (isOverRemove(index, mouseX, mouseY)) {
			context.services().compare().remove(entry.address(), entry.edition());
			statuses.remove(entry.key());
			histories.remove(entry.key());
			rebuildWidgets();
		} else {
			show(new ServerDetailScreen(context, this, new ServerSummary(null, entry.address(), entry.edition(),
					Availability.UNKNOWN, null, null, null, null, null, null)));
		}
		return true;
	}
}
