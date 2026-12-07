package tr.mcapi.mod.config;

import java.io.IOException;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;

import tr.mcapi.mod.infrastructure.storage.JsonFileStore;

/**
 * Loads and saves {@code config.json}. Missing keys fall back to defaults and out-of-range numbers are clamped,
 * so an old or hand-edited file keeps working. A file that is not valid JSON, or was written by a newer schema,
 * is moved aside and the defaults are used. Saving happens on {@code ioExecutor}.
 */
public final class SettingsRepository {
	public static final int SCHEMA_VERSION = 1;

	private record FileDto(@SerializedName("schema_version") Integer schemaVersion, GeneralDto general,
			NotificationsDto notifications, HudDto hud, PrivacyDto privacy) {
	}

	private record GeneralDto(@SerializedName("multiplayer_button") Boolean multiplayerButton,
			@SerializedName("disconnect_button") Boolean disconnectButton) {
	}

	private record NotificationsDto(Boolean enabled, @SerializedName("interval_seconds") Integer intervalSeconds,
			@SerializedName("notify_online") Boolean notifyOnline, @SerializedName("notify_offline") Boolean notifyOffline) {
	}

	private record HudDto(Boolean enabled, String position, Integer scale, Integer opacity, Boolean background,
			@SerializedName("show_address") Boolean showAddress, @SerializedName("show_players") Boolean showPlayers,
			@SerializedName("show_ping") Boolean showPing, @SerializedName("show_session_time") Boolean showSessionTime) {
	}

	private record PrivacyDto(@SerializedName("session_history") Boolean sessionHistory) {
	}

	private final JsonFileStore store;
	private final Executor ioExecutor;
	private final Consumer<String> warn;
	private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private ModSettings settings = ModSettings.defaults();

	public SettingsRepository(JsonFileStore store, Executor ioExecutor, Consumer<String> warn) {
		this.store = Objects.requireNonNull(store, "store");
		this.ioExecutor = Objects.requireNonNull(ioExecutor, "ioExecutor");
		this.warn = Objects.requireNonNull(warn, "warn");
	}

	/** The live settings object; change it on the client thread and call {@link #save()}. */
	public synchronized ModSettings settings() {
		return settings;
	}

	public synchronized void load() {
		settings = ModSettings.defaults();
		Optional<String> text;
		try {
			text = store.read();
		} catch (IOException e) {
			recover("could not read settings: " + e.getMessage());
			return;
		}
		if (text.isEmpty()) {
			return;
		}
		FileDto dto;
		try {
			dto = gson.fromJson(text.get(), FileDto.class);
		} catch (JsonParseException | IllegalStateException e) {
			recover("settings file is not valid JSON");
			return;
		}
		if (dto == null) {
			recover("settings file is empty");
			return;
		}
		if (dto.schemaVersion() != null && dto.schemaVersion() > SCHEMA_VERSION) {
			recover("settings file was written by a newer version");
			return;
		}
		apply(dto, settings);
	}

	/** Restores every setting to its default and saves. */
	public synchronized void reset() {
		settings = ModSettings.defaults();
		save();
	}

	public synchronized void save() {
		String json = gson.toJson(toDto(settings.copy()));
		ioExecutor.execute(() -> {
			try {
				store.write(json);
			} catch (IOException e) {
				warn.accept("could not save settings: " + e.getMessage());
			}
		});
	}

	private void recover(String message) {
		warn.accept(message + "; " + store.quarantine().map(p -> "moved to " + p.getFileName()).orElse("using defaults"));
		settings = ModSettings.defaults();
	}

	private static void apply(FileDto dto, ModSettings target) {
		if (dto.general() != null) {
			GeneralDto general = dto.general();
			if (general.multiplayerButton() != null) target.setMultiplayerButton(general.multiplayerButton());
			if (general.disconnectButton() != null) target.setDisconnectButton(general.disconnectButton());
		}
		if (dto.notifications() != null) {
			NotificationsDto notifications = dto.notifications();
			if (notifications.enabled() != null) target.setNotificationsEnabled(notifications.enabled());
			if (notifications.intervalSeconds() != null) target.setNotificationIntervalSeconds(notifications.intervalSeconds());
			if (notifications.notifyOnline() != null) target.setNotifyOnline(notifications.notifyOnline());
			if (notifications.notifyOffline() != null) target.setNotifyOffline(notifications.notifyOffline());
		}
		if (dto.hud() != null) {
			HudDto hud = dto.hud();
			if (hud.enabled() != null) target.setHudEnabled(hud.enabled());
			if (hud.position() != null) target.setHudPosition(parsePosition(hud.position()));
			if (hud.scale() != null) target.setHudScale(hud.scale());
			if (hud.opacity() != null) target.setHudOpacity(hud.opacity());
			if (hud.background() != null) target.setHudBackground(hud.background());
			if (hud.showAddress() != null) target.setHudShowAddress(hud.showAddress());
			if (hud.showPlayers() != null) target.setHudShowPlayers(hud.showPlayers());
			if (hud.showPing() != null) target.setHudShowPing(hud.showPing());
			if (hud.showSessionTime() != null) target.setHudShowSessionTime(hud.showSessionTime());
		}
		if (dto.privacy() != null && dto.privacy().sessionHistory() != null) {
			target.setSessionHistoryEnabled(dto.privacy().sessionHistory());
		}
	}

	private static ModSettings.HudPosition parsePosition(String value) {
		try {
			return ModSettings.HudPosition.valueOf(value.strip().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return ModSettings.HudPosition.TOP_LEFT;
		}
	}

	private static FileDto toDto(ModSettings s) {
		return new FileDto(SCHEMA_VERSION,
				new GeneralDto(s.multiplayerButton(), s.disconnectButton()),
				new NotificationsDto(s.notificationsEnabled(), s.notificationIntervalSeconds(), s.notifyOnline(), s.notifyOffline()),
				new HudDto(s.hudEnabled(), s.hudPosition().name().toLowerCase(Locale.ROOT), s.hudScale(), s.hudOpacity(),
						s.hudBackground(), s.hudShowAddress(), s.hudShowPlayers(), s.hudShowPing(), s.hudShowSessionTime()),
				new PrivacyDto(s.sessionHistoryEnabled()));
	}
}
