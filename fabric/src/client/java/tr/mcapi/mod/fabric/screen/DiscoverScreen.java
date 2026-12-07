package tr.mcapi.mod.fabric.screen;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import tr.mcapi.mod.domain.model.DiscoverPage;
import tr.mcapi.mod.domain.model.ServerSummary;
import tr.mcapi.mod.domain.service.ServerDataService;
import tr.mcapi.mod.fabric.rendering.UiText;
import tr.mcapi.mod.ui.DisplayFormat;
import tr.mcapi.mod.ui.LoadState;
import tr.mcapi.mod.ui.RequestTracker;

/**
 * Paginated list of saved servers from {@code GET /servers}, most players first. One page (25 servers) is
 * requested at a time; nothing is loaded while the screen is closed.
 */
public final class DiscoverScreen extends Screen {
	private static final int ROW_HEIGHT = 24;
	private static final int LIST_TOP = 34;
	private static final int MAX_LIST_WIDTH = 360;
	private static final int BUTTON_ROW_OFFSET = 28;

	private final Screen parent;
	private final ServerDataService data;
	private final RequestTracker<DiscoverPage> tracker;

	private int page = 1;
	private LoadState<DiscoverPage> state;
	private double scroll;
	private Button previousButton;
	private Button nextButton;
	private Button retryButton;

	public DiscoverScreen(Screen parent, ServerDataService data) {
		super(Component.translatable("mcapitr.screen.discover.title"));
		this.parent = parent;
		this.data = data;
		this.tracker = new RequestTracker<>(Minecraft.getInstance()::execute);
	}

	@Override
	protected void init() {
		int centerX = width / 2;
		int buttonY = height - BUTTON_ROW_OFFSET;
		previousButton = addRenderableWidget(Button.builder(Component.translatable("mcapitr.button.previous"),
				button -> changePage(page - 1)).bounds(centerX - 154, buttonY, 100, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("mcapitr.button.back"),
				button -> onClose()).bounds(centerX - 50, buttonY, 100, 20).build());
		nextButton = addRenderableWidget(Button.builder(Component.translatable("mcapitr.button.next"),
				button -> goToNextPage()).bounds(centerX + 54, buttonY, 100, 20).build());
		int middle = (LIST_TOP + listBottom()) / 2;
		retryButton = addRenderableWidget(Button.builder(Component.translatable("mcapitr.button.retry"),
				button -> load()).bounds(centerX - 50, middle + 24, 100, 20).build());
		if (state == null) {
			load();
		} else {
			updateButtons();
		}
	}

	private void load() {
		int requested = page;
		tracker.start(() -> data.discover(requested), this::onState);
	}

	private void onState(LoadState<DiscoverPage> newState) {
		state = newState;
		if (newState instanceof LoadState.Loaded<DiscoverPage>) {
			scroll = 0;
		}
		updateButtons();
	}

	private void changePage(int newPage) {
		if (newPage < 1 || newPage == page && !(state instanceof LoadState.Failed<DiscoverPage>)) {
			return;
		}
		page = newPage;
		load();
	}

	private void goToNextPage() {
		if (state instanceof LoadState.Loaded<DiscoverPage> loaded && loaded.value().hasNext() && loaded.value().nextPage() != null) {
			changePage(loaded.value().nextPage());
		}
	}

	private void updateButtons() {
		if (previousButton == null) {
			return;
		}
		boolean loading = state instanceof LoadState.Loading<DiscoverPage>;
		previousButton.active = page > 1 && !loading;
		nextButton.active = !loading && state instanceof LoadState.Loaded<DiscoverPage> loaded && loaded.value().hasNext();
		boolean failed = state instanceof LoadState.Failed<DiscoverPage>;
		retryButton.visible = failed;
		retryButton.active = failed;
	}

	private int listLeft() {
		return Math.max(8, width / 2 - MAX_LIST_WIDTH / 2);
	}

	private int listRight() {
		return Math.min(width - 8, width / 2 + MAX_LIST_WIDTH / 2);
	}

	private int listBottom() {
		return Math.max(LIST_TOP + ROW_HEIGHT, height - BUTTON_ROW_OFFSET - 16);
	}

	private double maxScroll(DiscoverPage discoverPage) {
		int content = discoverPage.servers().size() * ROW_HEIGHT + 4;
		return Math.max(0, content - (listBottom() - LIST_TOP));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		int centerX = width / 2;
		graphics.centeredText(font, title, centerX, 8, UiText.WHITE);
		graphics.centeredText(font, Component.translatable("mcapitr.discover.subtitle", page), centerX, 20, UiText.GRAY);

		int left = listLeft();
		int right = listRight();
		int bottom = listBottom();
		graphics.fill(left, LIST_TOP, right, bottom, UiText.PANEL);
		int middle = (LIST_TOP + bottom) / 2;

		switch (state) {
			case LoadState.Loading<DiscoverPage> _ ->
					graphics.centeredText(font, Component.translatable("mcapitr.state.loading"), centerX, middle - 4, UiText.GRAY);
			case LoadState.Failed<DiscoverPage> failed -> {
				int y = drawWrapped(graphics, UiText.error(failed.error()), centerX, middle - 24, right - left - 16, UiText.RED);
				if (UiText.isApiSideProblem(failed.error())) {
					drawWrapped(graphics, Component.translatable("mcapitr.error.hint"), centerX, y + 2, right - left - 16, UiText.GRAY);
				}
			}
			case LoadState.Loaded<DiscoverPage> loaded -> drawPage(graphics, loaded, left, right, bottom, mouseX, mouseY);
			case null -> {
			}
		}
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	private void drawPage(GuiGraphicsExtractor graphics, LoadState.Loaded<DiscoverPage> loaded, int left, int right, int bottom,
			int mouseX, int mouseY) {
		DiscoverPage discoverPage = loaded.value();
		List<ServerSummary> servers = discoverPage.servers();
		Locale locale = UiText.locale(minecraft);
		Instant now = Instant.now();
		scroll = Math.min(scroll, maxScroll(discoverPage));

		if (servers.isEmpty()) {
			graphics.centeredText(font, Component.translatable("mcapitr.discover.empty"), width / 2, (LIST_TOP + bottom) / 2 - 4, UiText.GRAY);
		}
		graphics.enableScissor(left, LIST_TOP, right, bottom);
		int firstY = LIST_TOP + 2 - (int) scroll;
		ServerSummary hovered = null;
		for (int i = 0; i < servers.size(); i++) {
			int y = firstY + i * ROW_HEIGHT;
			if (y + ROW_HEIGHT < LIST_TOP || y > bottom) {
				continue;
			}
			ServerSummary server = servers.get(i);
			boolean isHovered = mouseX >= left && mouseX < right && mouseY >= Math.max(LIST_TOP, y)
					&& mouseY < Math.min(bottom, y + ROW_HEIGHT);
			if (isHovered) {
				graphics.fill(left + 1, y, right - 1, y + ROW_HEIGHT - 1, 0x33FFFFFF);
				hovered = server;
			}
			Component availability = UiText.availability(server.availability());
			int availabilityWidth = font.width(availability);
			int textWidth = right - left - 12;
			String address = font.plainSubstrByWidth(server.address().toDisplayString(), textWidth - availabilityWidth - 8);
			graphics.text(font, address, left + 6, y + 3, UiText.WHITE, false);
			graphics.text(font, availability, right - 6 - availabilityWidth, y + 3, UiText.availabilityColor(server.availability()), false);
			graphics.text(font, font.plainSubstrByWidth(secondLine(server, locale, now), textWidth), left + 6, y + 13, UiText.GRAY, false);
		}
		graphics.disableScissor();

		double maxScroll = maxScroll(discoverPage);
		if (maxScroll > 0) {
			int trackHeight = bottom - LIST_TOP;
			int thumbHeight = Math.max(12, (int) (trackHeight * (trackHeight / (trackHeight + maxScroll))));
			int thumbY = LIST_TOP + (int) ((trackHeight - thumbHeight) * (scroll / maxScroll));
			graphics.fill(right - 3, thumbY, right - 1, thumbY + thumbHeight, 0x88FFFFFF);
		}

		int noteY = bottom + 3;
		if (loaded.stale()) {
			graphics.centeredText(font, Component.translatable("mcapitr.state.stale", UiText.relativeTime(loaded.storedAt(), now)),
					width / 2, noteY, UiText.YELLOW);
		} else if (discoverPage.skippedEntries() > 0) {
			graphics.centeredText(font, Component.translatable("mcapitr.discover.skipped", discoverPage.skippedEntries()),
					width / 2, noteY, UiText.DARK_GRAY);
		}
		if (hovered != null) {
			graphics.setTooltipForNextFrame(font,
					Component.translatable("mcapitr.discover.row.tooltip", hovered.address().toDisplayString()), mouseX, mouseY);
		}
	}

	private String secondLine(ServerSummary server, Locale locale, Instant now) {
		StringBuilder line = new StringBuilder();
		if (server.playersOnline() != null) {
			String max = server.playersMax() == null ? UiText.unknown().getString() : DisplayFormat.integer(server.playersMax(), locale);
			line.append(Component.translatable("mcapitr.discover.row.players",
					DisplayFormat.integer(server.playersOnline(), locale), max).getString());
		} else {
			line.append(Component.translatable("mcapitr.discover.row.players_unknown").getString());
		}
		if (server.version() != null) {
			line.append("  |  ").append(server.version());
		}
		line.append("  |  ").append(UiText.edition(server.edition()).getString());
		if (server.checkedAt() != null) {
			line.append("  |  ").append(Component.translatable("mcapitr.discover.row.checked",
					UiText.relativeTime(server.checkedAt(), now)).getString());
		}
		return line.toString();
	}

	private int drawWrapped(GuiGraphicsExtractor graphics, Component text, int centerX, int y, int maxWidth, int color) {
		int lineY = y;
		for (FormattedCharSequence line : font.split(text, Math.max(40, maxWidth))) {
			graphics.centeredText(font, line, centerX, lineY, color);
			lineY += font.lineHeight + 1;
		}
		return lineY;
	}

	private int rowAt(double mouseX, double mouseY, int rowCount) {
		if (mouseX < listLeft() || mouseX >= listRight() || mouseY < LIST_TOP || mouseY >= listBottom()) {
			return -1;
		}
		int index = (int) Math.floor((mouseY - (LIST_TOP + 2) + scroll) / ROW_HEIGHT);
		return index >= 0 && index < rowCount ? index : -1;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		if (event.button() == 0 && state instanceof LoadState.Loaded<DiscoverPage> loaded) {
			int index = rowAt(event.x(), event.y(), loaded.value().servers().size());
			if (index >= 0) {
				minecraft.gui.setScreen(new ServerDetailScreen(this, data, loaded.value().servers().get(index)));
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (state instanceof LoadState.Loaded<DiscoverPage> loaded
				&& mouseX >= listLeft() && mouseX < listRight() && mouseY >= LIST_TOP && mouseY < listBottom()) {
			scroll = Math.max(0, Math.min(maxScroll(loaded.value()), scroll - scrollY * ROW_HEIGHT));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public void removed() {
		tracker.cancel();
		if (state instanceof LoadState.Loading<DiscoverPage>) {
			state = null; // reload when the screen is shown again
		}
		super.removed();
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
