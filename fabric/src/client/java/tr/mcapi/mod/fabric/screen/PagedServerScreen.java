package tr.mcapi.mod.fabric.screen;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import tr.mcapi.mod.domain.model.ServerSummary;
import tr.mcapi.mod.fabric.rendering.UiText;
import tr.mcapi.mod.fabric.widget.ServerRowList;
import tr.mcapi.mod.infrastructure.cache.CacheResult;
import tr.mcapi.mod.ui.LoadState;
import tr.mcapi.mod.ui.RequestTracker;

/**
 * A tab that shows one API page of servers at a time with Previous / Next buttons. Exactly one page is requested
 * when the screen opens or the page changes; nothing is requested while it is closed.
 */
abstract class PagedServerScreen<P> extends TabbedScreen {
	private static final int MAX_LIST_WIDTH = 380;

	private final RequestTracker<P> tracker = new RequestTracker<>(Minecraft.getInstance()::execute);
	private final ServerRowList list = new ServerRowList();
	private int page = 1;
	private LoadState<P> state;
	private Button previousButton;
	private Button nextButton;
	private Button retryButton;

	protected PagedServerScreen(Tab tab, BrowserContext context) {
		super(tab, context);
	}

	protected abstract CompletableFuture<CacheResult<P>> request(int page);

	protected abstract List<ServerSummary> servers(P value);

	protected abstract List<ServerRowList.Row> rows(P value);

	protected abstract boolean hasNext(P value);

	protected abstract Integer nextPage(P value);

	protected abstract int skipped(P value);

	/** Explanation shown above the list (what the order means). */
	protected abstract Component subtitle(int page);

	@Override
	protected void initContent() {
		int centerX = width / 2;
		int y = buttonRowY();
		previousButton = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.button.previous"),
				b -> changePage(page - 1)).bounds(centerX - 154, y, 100, BUTTON_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.button.close"),
				b -> onClose()).bounds(centerX - 50, y, 100, BUTTON_HEIGHT).build());
		nextButton = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.button.next"),
				b -> goToNextPage()).bounds(centerX + 54, y, 100, BUTTON_HEIGHT).build());
		int middle = (listTop() + contentBottom()) / 2;
		retryButton = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.button.retry"),
				b -> load()).bounds(centerX - 50, middle + 24, 100, BUTTON_HEIGHT).build());
		if (state == null) {
			load();
		} else {
			updateButtons();
		}
	}

	private int listTop() {
		return CONTENT_TOP + 12;
	}

	private void load() {
		int requested = page;
		tracker.start(() -> request(requested), newState -> {
			state = newState;
			if (newState instanceof LoadState.Loaded<P> loaded) {
				list.setRows(rows(loaded.value()));
			}
			updateButtons();
		});
	}

	private void changePage(int newPage) {
		if (newPage < 1 || newPage == page && !(state instanceof LoadState.Failed<P>)) {
			return;
		}
		page = newPage;
		load();
	}

	private void goToNextPage() {
		if (state instanceof LoadState.Loaded<P> loaded && hasNext(loaded.value()) && nextPage(loaded.value()) != null) {
			changePage(nextPage(loaded.value()));
		}
	}

	private void updateButtons() {
		if (previousButton == null) {
			return;
		}
		boolean loading = state instanceof LoadState.Loading<P>;
		previousButton.active = page > 1 && !loading;
		nextButton.active = !loading && state instanceof LoadState.Loaded<P> loaded && hasNext(loaded.value());
		boolean failed = state instanceof LoadState.Failed<P>;
		retryButton.visible = failed;
		retryButton.active = failed;
	}

	@Override
	protected void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		int centerX = width / 2;
		graphics.centeredText(font, subtitle(page), centerX, CONTENT_TOP, UiText.GRAY);
		int left = Math.max(8, centerX - MAX_LIST_WIDTH / 2);
		int right = Math.min(width - 8, centerX + MAX_LIST_WIDTH / 2);
		int top = listTop();
		int bottom = contentBottom() - 10;
		int middle = (top + bottom) / 2;
		switch (state) {
			case LoadState.Loading<P> _ -> {
				graphics.fill(left, top, right, bottom, UiText.PANEL);
				graphics.centeredText(font, Component.translatable("liveserverbrowser.state.loading"), centerX, middle - 4, UiText.GRAY);
			}
			case LoadState.Failed<P> failed -> {
				graphics.fill(left, top, right, bottom, UiText.PANEL);
				int y = drawWrapped(graphics, UiText.error(failed.error()), centerX, middle - 24, right - left - 16, UiText.RED);
				if (UiText.isApiSideProblem(failed.error())) {
					drawWrapped(graphics, Component.translatable("liveserverbrowser.error.hint"), centerX, y + 2, right - left - 16, UiText.GRAY);
				}
			}
			case LoadState.Loaded<P> loaded -> {
				list.render(graphics, font, left, top, right, bottom, mouseX, mouseY);
				if (list.rows().isEmpty()) {
					graphics.centeredText(font, Component.translatable("liveserverbrowser.list.empty"), centerX, middle - 4, UiText.GRAY);
				}
				Component note = null;
				int noteColor = UiText.DARK_GRAY;
				if (loaded.stale()) {
					note = Component.translatable("liveserverbrowser.state.stale", UiText.relativeTime(loaded.storedAt(), java.time.Instant.now()));
					noteColor = UiText.YELLOW;
				} else if (skipped(loaded.value()) > 0) {
					note = Component.translatable("liveserverbrowser.discover.skipped", skipped(loaded.value()));
				}
				if (note != null) {
					graphics.centeredText(font, note, centerX, bottom + 2, noteColor);
				}
			}
			case null -> {
			}
		}
	}

	private int drawWrapped(GuiGraphicsExtractor graphics, Component text, int centerX, int y, int maxWidth, int color) {
		int lineY = y;
		for (FormattedCharSequence line : font.split(text, Math.max(40, maxWidth))) {
			graphics.centeredText(font, line, centerX, lineY, color);
			lineY += font.lineHeight + 1;
		}
		return lineY;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && state instanceof LoadState.Loaded<P> loaded) {
			int index = list.rowAt(event.x(), event.y());
			List<ServerSummary> servers = servers(loaded.value());
			if (index >= 0 && index < servers.size()) {
				minecraft.gui.setScreen(new ServerDetailScreen(context, this, servers.get(index)));
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (state instanceof LoadState.Loaded<P> && list.scroll(mouseX, mouseY, scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public void removed() {
		tracker.cancel();
		if (state instanceof LoadState.Loading<P>) {
			state = null;
		}
		super.removed();
	}
}
