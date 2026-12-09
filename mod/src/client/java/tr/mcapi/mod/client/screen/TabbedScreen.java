package tr.mcapi.mod.client.screen;

import java.util.function.Function;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.client.compat.Ui;

/**
 * A top-level browser page with the tab bar (Overview, Discover, Trending, Favorites, Compare) and a Settings
 * button in the top left corner. Switching tabs replaces the screen; closing any tab returns to the screen the browser was opened from.
 */
public abstract class TabbedScreen extends BrandedScreen {
	public enum Tab {
		OVERVIEW("overview", OverviewScreen::new),
		DISCOVER("discover", DiscoverScreen::new),
		TRENDING("trending", TrendingScreen::new),
		FAVORITES("favorites", FavoritesScreen::new),
		COMPARE("compare", CompareScreen::new);

		private final String id;
		private final Function<BrowserContext, TabbedScreen> factory;

		Tab(String id, Function<BrowserContext, TabbedScreen> factory) {
			this.id = id;
			this.factory = factory;
		}

		public Component label() {
			return Component.translatable("liveserverbrowser.tab." + id);
		}

		public Component tooltip() {
			return Component.translatable("liveserverbrowser.tab." + id + ".tooltip");
		}

		public TabbedScreen create(BrowserContext context) {
			return factory.apply(context);
		}
	}

	/** Content starts below the title line and the tab bar. */
	protected static final int CONTENT_TOP = 46;

	private final Tab tab;

	protected TabbedScreen(Tab tab, BrowserContext context) {
		super(tab.label(), context, context.root());
		this.tab = tab;
	}

	@Override
	protected final void init() {
		Tab[] tabs = Tab.values();
		int gap = 4;
		int tabWidth = Math.min(96, (width - 20 - gap * (tabs.length - 1)) / tabs.length);
		int total = tabWidth * tabs.length + gap * (tabs.length - 1);
		int x = width / 2 - total / 2;
		for (Tab other : tabs) {
			Button button = addRenderableWidget(Button.builder(other.label(), pressed -> switchTo(other))
					.bounds(x, 20, tabWidth, BUTTON_HEIGHT)
					.tooltip(Tooltip.create(other.tooltip()))
					.build());
			button.active = other != tab;
			x += tabWidth + gap;
		}
		// Top left: the top right corner is where vanilla toasts appear and where Lunar Client draws its recording
		// bar, both of which covered this button there (a click on it started a Lunar recording).
		Component settings = Component.translatable("liveserverbrowser.settings.button");
		int settingsWidth = font.width(settings) + 12;
		addRenderableWidget(Button.builder(settings, pressed -> show(new SettingsScreen(context, this)))
				.bounds(4, 2, settingsWidth, 16)
				.tooltip(Tooltip.create(Component.translatable("liveserverbrowser.settings.button.tooltip")))
				.build());
		initContent();
	}

	/** Adds the page's own widgets. Called on every (re)initialisation. */
	protected abstract void initContent();

	/** Draws the page content between {@link #CONTENT_TOP} and {@link #contentBottom()}. */
	protected abstract void extractContent(Ui graphics, int mouseX, int mouseY, float partialTick);

	private void switchTo(Tab other) {
		if (other != tab) {
			show(other.create(context));
		}
	}

	@Override
	protected void draw(Ui graphics, int mouseX, int mouseY, float partialTick) {
		extractBrandHeader(graphics);
		extractContent(graphics, mouseX, mouseY, partialTick);
		drawWidgets(graphics, mouseX, mouseY, partialTick);
		extractPromoFooter(graphics, mouseX, mouseY);
	}
}
