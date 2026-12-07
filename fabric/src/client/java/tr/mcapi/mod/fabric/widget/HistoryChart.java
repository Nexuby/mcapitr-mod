package tr.mcapi.mod.fabric.widget;

import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.domain.model.HistorySeries;
import tr.mcapi.mod.fabric.rendering.UiText;
import tr.mcapi.mod.ui.DisplayFormat;

/**
 * Native line chart for a {@link HistorySeries}: average players as a line, the bucket min-max as a band,
 * offline-only buckets as red marks on the axis and buckets without observations left empty (gaps).
 * Time labels use the player's local time zone.
 */
public final class HistoryChart {
	private static final int BAND_COLOR = 0x334FC3F7;
	private static final int GRID_COLOR = 0x22FFFFFF;
	private static final int AXIS_COLOR = 0x66FFFFFF;
	private static final int HOVER_COLOR = 0x22FFFFFF;

	private final ZoneId zone;

	public HistoryChart(ZoneId zone) {
		this.zone = zone;
	}

	public void render(GuiGraphicsExtractor graphics, Font font, Locale locale, HistorySeries series,
			int x, int y, int width, int height, int mouseX, int mouseY) {
		graphics.fill(x, y, x + width, y + height, UiText.PANEL);
		List<HistorySeries.Slot> slots = series.slots();
		if (slots.isEmpty()) {
			return;
		}
		long axisMax = DisplayFormat.niceCeiling(series.maxObservedPlayers());
		String maxLabel = DisplayFormat.integer(axisMax, locale);
		int plotLeft = x + font.width(maxLabel) + 6;
		int plotRight = x + width - 4;
		int plotTop = y + 4;
		int plotBottom = y + height - font.lineHeight - 4;
		if (plotRight - plotLeft < 10 || plotBottom - plotTop < 10) {
			return;
		}
		int plotHeight = plotBottom - plotTop;

		graphics.fill(plotLeft, plotTop, plotRight, plotTop + 1, GRID_COLOR);
		graphics.fill(plotLeft, plotTop + plotHeight / 2, plotRight, plotTop + plotHeight / 2 + 1, GRID_COLOR);
		graphics.fill(plotLeft, plotBottom, plotRight, plotBottom + 1, AXIS_COLOR);
		graphics.text(font, maxLabel, x + 3, plotTop, UiText.GRAY, false);
		graphics.text(font, "0", plotLeft - 3 - font.width("0"), plotBottom - font.lineHeight + 1, UiText.GRAY, false);

		double slotWidth = (plotRight - plotLeft) / (double) slots.size();
		int previousAverageY = Integer.MIN_VALUE;
		for (int i = 0; i < slots.size(); i++) {
			HistorySeries.Slot slot = slots.get(i);
			int left = plotLeft + (int) Math.floor(i * slotWidth);
			int right = Math.max(left + 1, plotLeft + (int) Math.floor((i + 1) * slotWidth));
			switch (slot.state()) {
				case ONLINE -> {
					double average = slot.averagePlayers();
					double low = slot.minPlayers() != null ? slot.minPlayers() : average;
					double high = slot.maxPlayers() != null ? slot.maxPlayers() : average;
					int highY = yFor(high, axisMax, plotTop, plotHeight);
					int lowY = yFor(low, axisMax, plotTop, plotHeight);
					graphics.fill(left, highY, right, lowY + 1, BAND_COLOR);
					int averageY = yFor(average, axisMax, plotTop, plotHeight);
					graphics.fill(left, averageY - 1, right, averageY + 1, UiText.ACCENT);
					if (previousAverageY != Integer.MIN_VALUE) {
						graphics.fill(left, Math.min(previousAverageY, averageY) - 1, left + 1,
								Math.max(previousAverageY, averageY) + 1, UiText.ACCENT);
					}
					previousAverageY = averageY;
				}
				case OFFLINE -> {
					graphics.fill(left, plotBottom - 3, right, plotBottom, UiText.RED);
					previousAverageY = Integer.MIN_VALUE;
				}
				case NO_DATA -> previousAverageY = Integer.MIN_VALUE;
			}
		}

		DateTimeFormatter formatter = labelFormatter(series.bucket(), slots.size());
		int labelY = plotBottom + 3;
		String first = formatter.format(slots.get(0).start());
		String middle = formatter.format(slots.get(slots.size() / 2).start());
		String last = formatter.format(slots.get(slots.size() - 1).start());
		graphics.text(font, first, plotLeft, labelY, UiText.GRAY, false);
		graphics.centeredText(font, middle, (plotLeft + plotRight) / 2, labelY, UiText.GRAY);
		graphics.text(font, last, plotRight - font.width(last), labelY, UiText.GRAY, false);

		if (mouseX >= plotLeft && mouseX < plotRight && mouseY >= plotTop && mouseY <= plotBottom) {
			int index = Math.min(slots.size() - 1, (int) ((mouseX - plotLeft) / slotWidth));
			int left = plotLeft + (int) Math.floor(index * slotWidth);
			int right = Math.max(left + 1, plotLeft + (int) Math.floor((index + 1) * slotWidth));
			graphics.fill(left, plotTop, right, plotBottom, HOVER_COLOR);
			graphics.setTooltipForNextFrame(font, UiText.tooltipLines(font, tooltip(slots.get(index), series.bucket(), locale)), mouseX, mouseY);
		}
	}

	private Component tooltip(HistorySeries.Slot slot, Duration bucket, Locale locale) {
		DateTimeFormatter formatter = DateTimeFormatter.ofPattern(bucket.toHours() >= 24 ? "dd.MM" : "dd.MM HH:mm").withZone(zone);
		String time = formatter.format(slot.start());
		return switch (slot.state()) {
			case ONLINE -> Component.translatable("liveserverbrowser.history.hover.online", time,
					DisplayFormat.rounded(slot.averagePlayers(), locale),
					slot.minPlayers() == null ? "-" : DisplayFormat.rounded(slot.minPlayers(), locale),
					slot.maxPlayers() == null ? "-" : DisplayFormat.rounded(slot.maxPlayers(), locale));
			case OFFLINE -> Component.translatable("liveserverbrowser.history.hover.offline", time);
			case NO_DATA -> Component.translatable("liveserverbrowser.history.hover.no_data", time);
		};
	}

	private DateTimeFormatter labelFormatter(Duration bucket, int slotCount) {
		boolean multiDay = bucket.multipliedBy(slotCount).toHours() > 26;
		return DateTimeFormatter.ofPattern(multiDay ? "dd.MM" : "HH:mm").withZone(zone);
	}

	private static int yFor(double value, long axisMax, int plotTop, int plotHeight) {
		double ratio = Math.max(0, Math.min(1, value / axisMax));
		return plotTop + plotHeight - (int) Math.round(ratio * plotHeight);
	}
}
