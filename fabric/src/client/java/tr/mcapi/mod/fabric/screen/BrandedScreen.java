package tr.mcapi.mod.fabric.screen;

import java.net.URI;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.fabric.rendering.UiText;

/**
 * Base for all Live Server Browser screens: the mod name in the header and a "Live data by MCAPI.TR" line in the
 * footer. The footer line opens https://mcapi.tr only after the player confirms vanilla's link dialog.
 */
public abstract class BrandedScreen extends Screen {
	public static final URI MCAPI_URI = URI.create("https://mcapi.tr");
	/** Height reserved at the bottom for one row of buttons plus the MCAPI.TR line. */
	protected static final int FOOTER_HEIGHT = 40;
	protected static final int BUTTON_HEIGHT = 20;

	protected final BrowserContext context;
	protected final Screen parent;

	protected BrandedScreen(Component title, BrowserContext context, Screen parent) {
		super(title);
		this.context = context;
		this.parent = parent;
	}

	/** Y of the footer button row. */
	protected int buttonRowY() {
		return height - FOOTER_HEIGHT + 4;
	}

	/** Bottom of the content area. */
	protected int contentBottom() {
		return height - FOOTER_HEIGHT - 2;
	}

	protected void extractBrandHeader(GuiGraphicsExtractor graphics) {
		Component name = Component.translatable("liveserverbrowser.name");
		Component separator = Component.literal("  ·  ");
		int nameWidth = font.width(name);
		int total = nameWidth + font.width(separator) + font.width(title);
		int x = width / 2 - total / 2;
		graphics.text(font, name, x, 7, UiText.ACCENT, true);
		x += nameWidth;
		graphics.text(font, separator, x, 7, UiText.DARK_GRAY, false);
		x += font.width(separator);
		graphics.text(font, title, x, 7, UiText.WHITE, true);
	}

	private Component promoLine() {
		return Component.translatable("liveserverbrowser.promo.footer");
	}

	private int promoY() {
		return height - 12;
	}

	private boolean isOverPromo(double mouseX, double mouseY) {
		int lineWidth = font.width(promoLine());
		int left = width / 2 - lineWidth / 2;
		return mouseX >= left && mouseX < left + lineWidth && mouseY >= promoY() - 1 && mouseY < promoY() + font.lineHeight + 1;
	}

	protected void extractPromoFooter(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		Component line = promoLine();
		boolean hovered = isOverPromo(mouseX, mouseY);
		int lineWidth = font.width(line);
		int left = width / 2 - lineWidth / 2;
		graphics.text(font, line, left, promoY(), hovered ? UiText.ACCENT : UiText.GRAY, false);
		if (hovered) {
			graphics.horizontalLine(left, left + lineWidth - 1, promoY() + font.lineHeight, UiText.ACCENT);
			graphics.setTooltipForNextFrame(font, UiText.tooltipLines(font, Component.translatable("liveserverbrowser.promo.tooltip")), mouseX, mouseY);
		}
	}

	protected void openMcapi(String path) {
		ConfirmLinkScreen.confirmLinkNow(this, path == null ? MCAPI_URI : MCAPI_URI.resolve(path));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && isOverPromo(event.x(), event.y())) {
			openMcapi(null);
			return true;
		}
		return false;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
