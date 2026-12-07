package tr.mcapi.mod.fabric.screen;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.Favorite;
import tr.mcapi.mod.domain.model.ServerSummary;
import tr.mcapi.mod.domain.repository.FavoritesRepository;
import tr.mcapi.mod.fabric.integration.ServerActions;
import tr.mcapi.mod.fabric.rendering.UiText;
import tr.mcapi.mod.fabric.widget.ServerRowList;

/**
 * Favorites stored locally in {@code config/liveserverbrowser/favorites.json}. Opening this tab sends no request;
 * status is loaded only when the player opens a server.
 */
public final class FavoritesScreen extends TabbedScreen {
	private static final int MAX_LIST_WIDTH = 380;

	private final ServerRowList list = new ServerRowList();
	private List<Favorite> favorites = List.of();
	private Button openButton;
	private Button notifyButton;
	private Button upButton;
	private Button downButton;
	private Button removeButton;

	public FavoritesScreen(BrowserContext context) {
		super(Tab.FAVORITES, context);
	}

	@Override
	protected void initContent() {
		int gap = 4;
		int buttonWidth = Math.min(76, (width - 20 - gap * 5) / 6);
		int total = buttonWidth * 6 + gap * 5;
		int x = width / 2 - total / 2;
		int y = buttonRowY();
		openButton = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.favorites.open"),
				b -> openSelected()).bounds(x, y, buttonWidth, BUTTON_HEIGHT).build());
		notifyButton = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.favorites.notify"),
				b -> toggleNotify()).bounds(x + (buttonWidth + gap), y, buttonWidth, BUTTON_HEIGHT)
				.tooltip(Tooltip.create(Component.translatable("liveserverbrowser.favorites.notify.tooltip", FavoritesRepository.MAX_WATCHED)))
				.build());
		upButton = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.favorites.up"),
				b -> moveSelected(-1)).bounds(x + 2 * (buttonWidth + gap), y, buttonWidth, BUTTON_HEIGHT).build());
		downButton = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.favorites.down"),
				b -> moveSelected(1)).bounds(x + 3 * (buttonWidth + gap), y, buttonWidth, BUTTON_HEIGHT).build());
		removeButton = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.favorites.remove"),
				b -> removeSelected()).bounds(x + 4 * (buttonWidth + gap), y, buttonWidth, BUTTON_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.button.close"),
				b -> onClose()).bounds(x + 5 * (buttonWidth + gap), y, buttonWidth, BUTTON_HEIGHT).build());
		reload(list.selected());
	}

	private void reload(int keepSelection) {
		favorites = context.services().favorites().list();
		Locale locale = UiText.locale(minecraft);
		List<ServerRowList.Row> rows = new ArrayList<>();
		for (Favorite favorite : favorites) {
			String second = favorite.address().toDisplayString() + "  |  "
					+ Component.translatable("liveserverbrowser.favorites.added", UiText.relativeTime(favorite.addedAt(), Instant.now())).getString()
					+ (favorite.notifications() ? "  |  " + Component.translatable("liveserverbrowser.favorites.notify_on").getString() : "");
			rows.add(new ServerRowList.Row(favorite.displayName(), UiText.edition(favorite.edition()), UiText.GRAY, second,
					Component.translatable("liveserverbrowser.discover.row.tooltip", favorite.address().toDisplayString())));
		}
		list.setRows(rows);
		list.select(keepSelection);
		updateButtons();
	}

	private void updateButtons() {
		int selected = list.selected();
		boolean has = selected >= 0;
		openButton.active = has;
		notifyButton.active = has;
		Favorite selectedFavorite = selectedFavorite();
		notifyButton.setMessage(Component.translatable(selectedFavorite != null && selectedFavorite.notifications()
				? "liveserverbrowser.favorites.notify_stop" : "liveserverbrowser.favorites.notify"));
		removeButton.active = has;
		upButton.active = has && selected > 0;
		downButton.active = has && selected < favorites.size() - 1;
	}

	private Favorite selectedFavorite() {
		int index = list.selected();
		return index >= 0 && index < favorites.size() ? favorites.get(index) : null;
	}

	private void openSelected() {
		Favorite favorite = selectedFavorite();
		if (favorite != null) {
			ServerSummary summary = new ServerSummary(null, favorite.address(), favorite.edition(), Availability.UNKNOWN,
					null, null, null, null, null, null);
			minecraft.gui.setScreen(new ServerDetailScreen(context, this, summary));
		}
	}

	private void toggleNotify() {
		Favorite favorite = selectedFavorite();
		if (favorite == null) {
			return;
		}
		FavoritesRepository.NotifyResult result = context.services().favorites()
				.setNotify(favorite.address(), favorite.edition(), !favorite.notifications());
		Component title = Component.translatable("liveserverbrowser.name");
		if (result == FavoritesRepository.NotifyResult.LIMIT) {
			ServerActions.toast(title, Component.translatable("liveserverbrowser.favorites.notify_limit", FavoritesRepository.MAX_WATCHED));
		} else if (result == FavoritesRepository.NotifyResult.ON && !context.services().settings().settings().notificationsEnabled()) {
			ServerActions.toast(title, Component.translatable("liveserverbrowser.favorites.notify_disabled"));
		}
		reload(list.selected());
	}

	private void moveSelected(int delta) {
		Favorite favorite = selectedFavorite();
		if (favorite != null && context.services().favorites().move(favorite.address(), favorite.edition(), delta)) {
			reload(list.selected() + delta);
		}
	}

	private void removeSelected() {
		Favorite favorite = selectedFavorite();
		if (favorite != null) {
			context.services().favorites().remove(favorite.address(), favorite.edition());
			reload(Math.min(list.selected(), favorites.size() - 2));
		}
	}

	@Override
	protected void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		int centerX = width / 2;
		graphics.centeredText(font, Component.translatable("liveserverbrowser.favorites.subtitle", favorites.size(),
				FavoritesRepository.MAX_FAVORITES), centerX, CONTENT_TOP, UiText.GRAY);
		int left = Math.max(8, centerX - MAX_LIST_WIDTH / 2);
		int right = Math.min(width - 8, centerX + MAX_LIST_WIDTH / 2);
		int top = CONTENT_TOP + 12;
		int bottom = contentBottom();
		list.render(graphics, font, left, top, right, bottom, mouseX, mouseY);
		if (favorites.isEmpty()) {
			int middle = (top + bottom) / 2;
			graphics.centeredText(font, Component.translatable("liveserverbrowser.favorites.empty"), centerX, middle - 10, UiText.GRAY);
			graphics.centeredText(font, Component.translatable("liveserverbrowser.favorites.empty_hint"), centerX, middle + 2, UiText.DARK_GRAY);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		int index = list.rowAt(event.x(), event.y());
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && index >= 0) {
			list.select(index);
			updateButtons();
			if (doubleClick) {
				openSelected();
			}
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		return list.scroll(mouseX, mouseY, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}
}
