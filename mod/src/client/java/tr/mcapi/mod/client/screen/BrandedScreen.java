package tr.mcapi.mod.client.screen;

import java.net.URI;

//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else
/*import net.minecraft.client.gui.GuiGraphics;*/
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.9 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?} else
/*import net.minecraft.Util;*/
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.client.compat.Compat;
import tr.mcapi.mod.client.compat.Ui;
import tr.mcapi.mod.client.rendering.IconTextures;
import tr.mcapi.mod.client.rendering.UiText;
import tr.mcapi.mod.client.widget.ServerRowList;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * Base for all Live Server Browser screens: the mod name in the header and a "Live data by MCAPI.TR" line in the
 * footer. The footer line opens https://mcapi.tr only after the player confirms vanilla's link dialog.
 *
 * <p>This class is also the bridge to the version-specific screen API: Minecraft's render method and its mouse and key
 * events are overridden here (final) and forwarded to {@link #draw}, {@link #onClick} and {@link #onKey}, which the
 * mod's screens override instead.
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

	protected void extractBrandHeader(Ui graphics) {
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

	protected void extractPromoFooter(Ui graphics, int mouseX, int mouseY) {
		Component line = promoLine();
		boolean hovered = isOverPromo(mouseX, mouseY);
		int lineWidth = font.width(line);
		int left = width / 2 - lineWidth / 2;
		graphics.text(font, line, left, promoY(), hovered ? UiText.ACCENT : UiText.GRAY, false);
		if (hovered) {
			graphics.horizontalLine(left, left + lineWidth - 1, promoY() + font.lineHeight, UiText.ACCENT);
			graphics.tooltip(font, UiText.tooltipLines(font, Component.translatable("liveserverbrowser.promo.tooltip")), mouseX, mouseY);
		}
	}

	protected void openMcapi(String path) {
		ConfirmLinkScreen.confirmLinkNow(this, path == null ? MCAPI_URI : MCAPI_URI.resolve(path));
	}

	/** Shows another screen. */
	protected void show(Screen screen) {
		Compat.setScreen(minecraft, screen);
	}

	//? if >=26.1 {
	@Override
	public final void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		draw(new Ui(graphics), mouseX, mouseY, partialTick);
	}
	//?} else {
	/*@Override
	public final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		draw(new Ui(graphics), mouseX, mouseY, partialTick);
	}
	*///?}

	/** Draws the screen. The default draws only the widgets; overrides call {@link #drawWidgets} where they belong. */
	protected void draw(Ui graphics, int mouseX, int mouseY, float partialTick) {
		drawWidgets(graphics, mouseX, mouseY, partialTick);
	}

	/** Draws the background and the screen's widgets (vanilla rendering). */
	protected final void drawWidgets(Ui graphics, int mouseX, int mouseY, float partialTick) {
		//? if >=26.1 {
		super.extractRenderState(graphics.raw(), mouseX, mouseY, partialTick);
		//?} else
		/*super.render(graphics.raw(), mouseX, mouseY, partialTick);*/
	}

	//? if >=1.21.9 {
	@Override
	public final boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return super.mouseClicked(event, doubleClick) || onClick(event.x(), event.y(), event.button(), doubleClick);
	}
	//?} else {
	/*// Minecraft 1.21.8 and earlier do not report double clicks. Detected the way 1.21.9's MouseHandler does it:
	// the same button again within 250 ms.
	private long lastClickTime;
	private int lastClickButton = -1;

	@Override
	public final boolean mouseClicked(double mouseX, double mouseY, int button) {
		long now = Util.getMillis();
		boolean doubleClick = button == lastClickButton && now - lastClickTime < 250;
		lastClickTime = now;
		lastClickButton = button;
		return super.mouseClicked(mouseX, mouseY, button) || onClick(mouseX, mouseY, button, doubleClick);
	}
	*///?}

	/**
	 * Handles a click that no widget took. Overrides call {@code super.onClick} first.
	 *
	 * @param button mouse button number; test it with {@link Compat#isLeftButton}
	 * @param doubleClick whether this is the second click of a double click
	 */
	protected boolean onClick(double mouseX, double mouseY, int button, boolean doubleClick) {
		if (Compat.isLeftButton(button) && isOverPromo(mouseX, mouseY)) {
			openMcapi(null);
			return true;
		}
		return false;
	}

	//? if >=1.21.9 {
	@Override
	public final boolean keyPressed(KeyEvent event) {
		return onKey(event.key()) || super.keyPressed(event);
	}
	//?} else {
	/*@Override
	public final boolean keyPressed(int key, int scanCode, int modifiers) {
		return onKey(key) || super.keyPressed(key, scanCode, modifiers);
	}
	*///?}

	/** Handles a key press before the widgets and vanilla do. Returns whether it was handled. */
	protected boolean onKey(int key) {
		return false;
	}

	@Override
	public void onClose() {
		show(parent);
	}

	/** Draws a server's icon (or the vanilla placeholder) for a list row; the icon is asked for only when drawn. */
	protected ServerRowList.IconPainter iconPainter(ServerAddress address, Edition edition) {
		return (graphics, x, y, size) -> IconTextures.drawServer(graphics, context.services().icons(), address, edition, x, y, size);
	}
}
