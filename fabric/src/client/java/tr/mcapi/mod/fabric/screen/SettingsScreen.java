package tr.mcapi.mod.fabric.screen;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import tr.mcapi.mod.config.ModSettings;
import tr.mcapi.mod.domain.repository.FavoritesRepository;
import tr.mcapi.mod.domain.repository.SessionHistoryRepository;
import tr.mcapi.mod.fabric.integration.ServerActions;
import tr.mcapi.mod.fabric.rendering.UiText;

/**
 * Settings, grouped in sections. Every change is saved at once; values are picked from fixed lists, so the player
 * cannot choose anything that would exceed the API budget. Network limits are shown but not editable.
 */
public final class SettingsScreen extends BrandedScreen {
	public static final URI SOURCE_URI = URI.create("https://github.com/Nexuby/mcapitr-mod");
	private static final int[] INTERVALS = {120, 180, 300, 600, 900};
	private static final int[] SCALES = {50, 75, 100, 125, 150};
	private static final int[] OPACITIES = {0, 25, 50, 75, 100};
	private static final int ROW = 24;

	enum Section { GENERAL, NOTIFICATIONS, HUD, HISTORY, ABOUT }

	private Section section = Section.GENERAL;
	private int textTop;

	public SettingsScreen(BrowserContext context, Screen parent) {
		super(Component.translatable("liveserverbrowser.settings.title"), context, parent);
	}

	private ModSettings settings() {
		return context.services().settings().settings();
	}

	private void changed() {
		context.services().settings().save();
		rebuildWidgets();
	}

	@Override
	protected void init() {
		Section[] sections = Section.values();
		int gap = 4;
		int tabWidth = Math.min(96, (width - 20 - gap * (sections.length - 1)) / sections.length);
		int x = width / 2 - (tabWidth * sections.length + gap * (sections.length - 1)) / 2;
		for (Section other : sections) {
			Button button = addRenderableWidget(Button.builder(sectionLabel(other), b -> {
				section = other;
				rebuildWidgets();
			}).bounds(x, 20, tabWidth, BUTTON_HEIGHT).build());
			button.active = other != section;
			x += tabWidth + gap;
		}

		List<Button> buttons = new ArrayList<>();
		ModSettings s = settings();
		switch (section) {
			case GENERAL -> {
				buttons.add(toggle("liveserverbrowser.settings.multiplayer_button", s.multiplayerButton(), s::setMultiplayerButton));
				buttons.add(toggle("liveserverbrowser.settings.disconnect_button", s.disconnectButton(), s::setDisconnectButton));
				buttons.add(action("liveserverbrowser.settings.clear_cache", () -> {
					context.services().serverData().clearCaches();
					ServerActions.toast(Component.translatable("liveserverbrowser.name"), Component.translatable("liveserverbrowser.settings.cache_cleared"));
				}));
				buttons.add(action("liveserverbrowser.settings.reset", this::confirmReset));
			}
			case NOTIFICATIONS -> {
				buttons.add(toggle("liveserverbrowser.settings.notifications", s.notificationsEnabled(), s::setNotificationsEnabled));
				buttons.add(cycle(Component.translatable("liveserverbrowser.settings.interval", interval(s.notificationIntervalSeconds())),
						() -> s.setNotificationIntervalSeconds(next(INTERVALS, s.notificationIntervalSeconds()))));
				buttons.add(toggle("liveserverbrowser.settings.notify_online", s.notifyOnline(), s::setNotifyOnline));
				buttons.add(toggle("liveserverbrowser.settings.notify_offline", s.notifyOffline(), s::setNotifyOffline));
			}
			case HUD -> {
				buttons.add(toggle("liveserverbrowser.settings.hud", s.hudEnabled(), s::setHudEnabled));
				buttons.add(cycle(Component.translatable("liveserverbrowser.settings.hud_position",
								Component.translatable("liveserverbrowser.settings.hud_position." + s.hudPosition().name().toLowerCase(java.util.Locale.ROOT))),
						() -> s.setHudPosition(ModSettings.HudPosition.values()[(s.hudPosition().ordinal() + 1) % ModSettings.HudPosition.values().length])));
				buttons.add(cycle(Component.translatable("liveserverbrowser.settings.hud_scale", s.hudScale()),
						() -> s.setHudScale(next(SCALES, s.hudScale()))));
				buttons.add(cycle(Component.translatable("liveserverbrowser.settings.hud_opacity", s.hudOpacity()),
						() -> s.setHudOpacity(next(OPACITIES, s.hudOpacity()))));
				buttons.add(toggle("liveserverbrowser.settings.hud_background", s.hudBackground(), s::setHudBackground));
				buttons.add(toggle("liveserverbrowser.settings.hud_address", s.hudShowAddress(), s::setHudShowAddress));
				buttons.add(toggle("liveserverbrowser.settings.hud_players", s.hudShowPlayers(), s::setHudShowPlayers));
				buttons.add(toggle("liveserverbrowser.settings.hud_ping", s.hudShowPing(), s::setHudShowPing));
				buttons.add(toggle("liveserverbrowser.settings.hud_session", s.hudShowSessionTime(), s::setHudShowSessionTime));
			}
			case HISTORY -> {
				buttons.add(toggle("liveserverbrowser.settings.session_history", s.sessionHistoryEnabled(), s::setSessionHistoryEnabled));
				Button clear = action("liveserverbrowser.settings.clear_history", this::confirmClearHistory);
				clear.active = !context.services().sessions().recent().isEmpty();
				buttons.add(clear);
			}
			case ABOUT -> {
				buttons.add(action("liveserverbrowser.settings.source", () -> ConfirmLinkScreen.confirmLinkNow(this, SOURCE_URI)));
				buttons.add(action("liveserverbrowser.settings.website", () -> openMcapi(null)));
			}
		}

		int columnWidth = Math.min(160, (width - 30) / 2);
		int left = width / 2 - columnWidth - 3;
		int y = 46;
		for (int i = 0; i < buttons.size(); i++) {
			Button button = buttons.get(i);
			button.setRectangle(columnWidth, BUTTON_HEIGHT, i % 2 == 0 ? left : left + columnWidth + 6, y + (i / 2) * ROW);
			addRenderableWidget(button);
		}
		textTop = y + ((buttons.size() + 1) / 2) * ROW + 2;

		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(width / 2 - 75, buttonRowY(), 150, BUTTON_HEIGHT).build());
	}

	private static Component sectionLabel(Section section) {
		return Component.translatable("liveserverbrowser.settings.section." + section.name().toLowerCase(java.util.Locale.ROOT));
	}

	private Button toggle(String key, boolean value, Consumer<Boolean> setter) {
		Button button = Button.builder(CommonComponents.optionStatus(Component.translatable(key), value), b -> {
			setter.accept(!value);
			changed();
		}).build();
		button.setTooltip(Tooltip.create(Component.translatable(key + ".tooltip")));
		return button;
	}

	private Button cycle(Component label, Runnable next) {
		return Button.builder(label, b -> {
			next.run();
			changed();
		}).build();
	}

	private Button action(String key, Runnable action) {
		return Button.builder(Component.translatable(key), b -> action.run()).build();
	}

	private static Component interval(int seconds) {
		return seconds % 60 == 0
				? Component.translatable("liveserverbrowser.settings.minutes", seconds / 60)
				: Component.translatable("liveserverbrowser.settings.seconds", seconds);
	}

	private static int next(int[] values, int current) {
		for (int value : values) {
			if (value > current) {
				return value;
			}
		}
		return values[0];
	}

	private void confirmReset() {
		minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
			if (confirmed) {
				context.services().settings().reset();
			}
			minecraft.gui.setScreen(this);
		}, Component.translatable("liveserverbrowser.settings.reset"), Component.translatable("liveserverbrowser.settings.reset.confirm")));
	}

	private void confirmClearHistory() {
		minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
			if (confirmed) {
				context.services().sessions().clear();
			}
			minecraft.gui.setScreen(this);
		}, Component.translatable("liveserverbrowser.settings.clear_history"), Component.translatable("liveserverbrowser.settings.clear_history.confirm")));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		extractBrandHeader(graphics);
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		int maxWidth = Math.min(340, width - 20);
		int left = width / 2 - maxWidth / 2;
		List<Component> lines = new ArrayList<>();
		switch (section) {
			case GENERAL -> {
				lines.add(Component.translatable("liveserverbrowser.settings.key_hint", keyName()));
				lines.add(Component.translatable("liveserverbrowser.settings.network_info"));
			}
			case NOTIFICATIONS -> lines.add(Component.translatable("liveserverbrowser.settings.notifications_info",
					context.services().favorites().watched().size(), FavoritesRepository.MAX_WATCHED));
			case HUD -> lines.add(Component.translatable("liveserverbrowser.settings.hud_info"));
			case HISTORY -> historyLines(lines);
			case ABOUT -> {
				lines.add(Component.translatable("liveserverbrowser.settings.about_version", modVersion()));
				lines.add(Component.translatable("liveserverbrowser.settings.about_data"));
				lines.add(Component.translatable("liveserverbrowser.settings.about_license"));
				lines.add(Component.translatable("liveserverbrowser.settings.about_files"));
			}
		}
		int y = textTop;
		int bottom = contentBottom();
		for (Component line : lines) {
			for (FormattedCharSequence part : font.split(line, maxWidth)) {
				if (y + font.lineHeight > bottom) {
					break;
				}
				graphics.text(font, part, left, y, UiText.GRAY, false);
				y += font.lineHeight + 2;
			}
			y += 3;
		}
		extractPromoFooter(graphics, mouseX, mouseY);
	}

	private void historyLines(List<Component> lines) {
		lines.add(Component.translatable("liveserverbrowser.settings.history_info"));
		SessionHistoryRepository history = context.services().sessions();
		List<SessionHistoryRepository.ServerTotal> totals = history.totals();
		if (totals.isEmpty()) {
			lines.add(Component.translatable("liveserverbrowser.settings.history_empty"));
			return;
		}
		lines.add(Component.translatable("liveserverbrowser.settings.history_top"));
		Instant now = Instant.now();
		for (SessionHistoryRepository.ServerTotal total : totals.subList(0, Math.min(4, totals.size()))) {
			lines.add(Component.translatable("liveserverbrowser.settings.history_row", total.address(),
					UiText.duration(total.total()), UiText.relativeTime(total.lastPlayed(), now)));
		}
	}

	private Component keyName() {
		KeyMapping key = KeyMapping.get("key.liveserverbrowser.open");
		return key == null || key.isUnbound() ? Component.translatable("liveserverbrowser.settings.key_unbound") : key.getTranslatedKeyMessage();
	}

	private static String modVersion() {
		return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("liveserverbrowser")
				.map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("?");
	}
}
