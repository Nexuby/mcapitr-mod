package tr.mcapi.mod.fabric.widget;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.fabric.rendering.UiText;

/**
 * Scrollable two-line rows drawn with native GUI calls. The owning screen forwards clicks and scrolling; the list
 * remembers the bounds of its last frame so hit testing matches what the player sees.
 */
public final class ServerRowList {
	public static final int ROW_HEIGHT = 24;

	/** One row. {@code badge} is drawn right-aligned on the first line, always as text (not colour alone). */
	public record Row(String primary, Component badge, int badgeColor, String secondary, Component tooltip) {
	}

	private List<Row> rows = List.of();
	private double scroll;
	private int selected = -1;
	private int left;
	private int top;
	private int right;
	private int bottom;

	public void setRows(List<Row> newRows) {
		rows = List.copyOf(newRows);
		scroll = 0;
		if (selected >= rows.size()) {
			selected = -1;
		}
	}

	public List<Row> rows() {
		return rows;
	}

	public int selected() {
		return selected;
	}

	public void select(int index) {
		selected = index >= 0 && index < rows.size() ? index : -1;
	}

	private double maxScroll() {
		return Math.max(0, rows.size() * ROW_HEIGHT + 4 - (bottom - top));
	}

	/** Draws the rows and returns the index under the mouse, or -1. */
	public int render(GuiGraphicsExtractor graphics, Font font, int x0, int y0, int x1, int y1, int mouseX, int mouseY) {
		left = x0;
		top = y0;
		right = x1;
		bottom = y1;
		graphics.fill(left, top, right, bottom, UiText.PANEL);
		scroll = Math.min(scroll, maxScroll());
		int hoveredIndex = -1;
		graphics.enableScissor(left, top, right, bottom);
		int firstY = top + 2 - (int) scroll;
		for (int i = 0; i < rows.size(); i++) {
			int y = firstY + i * ROW_HEIGHT;
			if (y + ROW_HEIGHT < top || y > bottom) {
				continue;
			}
			Row row = rows.get(i);
			boolean hovered = mouseX >= left && mouseX < right && mouseY >= Math.max(top, y) && mouseY < Math.min(bottom, y + ROW_HEIGHT);
			if (i == selected) {
				graphics.fill(left + 1, y, right - 1, y + ROW_HEIGHT - 1, 0x444FC3F7);
				graphics.outline(left + 1, y, right - left - 2, ROW_HEIGHT - 1, UiText.ACCENT);
			} else if (hovered) {
				graphics.fill(left + 1, y, right - 1, y + ROW_HEIGHT - 1, 0x33FFFFFF);
			}
			if (hovered) {
				hoveredIndex = i;
			}
			int textWidth = right - left - 12;
			int badgeWidth = row.badge() == null ? 0 : font.width(row.badge());
			graphics.text(font, UiText.fit(font, row.primary(), Math.max(10, textWidth - badgeWidth - 8)), left + 6, y + 3, UiText.WHITE, false);
			if (row.badge() != null) {
				graphics.text(font, row.badge(), right - 6 - badgeWidth, y + 3, row.badgeColor(), false);
			}
			if (row.secondary() != null) {
				graphics.text(font, UiText.fit(font, row.secondary(), textWidth), left + 6, y + 13, UiText.GRAY, false);
			}
		}
		graphics.disableScissor();
		double max = maxScroll();
		if (max > 0) {
			int track = bottom - top;
			int thumb = Math.max(12, (int) (track * (track / (track + max))));
			int thumbY = top + (int) ((track - thumb) * (scroll / max));
			graphics.fill(right - 3, thumbY, right - 1, thumbY + thumb, 0x88FFFFFF);
		}
		if (hoveredIndex >= 0 && rows.get(hoveredIndex).tooltip() != null) {
			graphics.setTooltipForNextFrame(font, UiText.tooltipLines(font, rows.get(hoveredIndex).tooltip()), mouseX, mouseY);
		}
		return hoveredIndex;
	}

	public int rowAt(double mouseX, double mouseY) {
		if (mouseX < left || mouseX >= right || mouseY < top || mouseY >= bottom) {
			return -1;
		}
		int index = (int) Math.floor((mouseY - (top + 2) + scroll) / ROW_HEIGHT);
		return index >= 0 && index < rows.size() ? index : -1;
	}

	public boolean scroll(double mouseX, double mouseY, double amount) {
		if (mouseX < left || mouseX >= right || mouseY < top || mouseY >= bottom) {
			return false;
		}
		scroll = Math.max(0, Math.min(maxScroll(), scroll - amount * ROW_HEIGHT));
		return true;
	}
}
