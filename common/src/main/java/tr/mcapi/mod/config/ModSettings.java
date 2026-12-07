package tr.mcapi.mod.config;

/**
 * Player settings stored in {@code config.json}. Every setter clamps its value, so a hand-edited file or a UI bug
 * can never produce a value that exceeds the API budget or destabilises the client. Optional features
 * (notifications, HUD, session history) are off by default.
 *
 * <p>Not thread-safe; it is read and changed on the client thread. The repository saves a snapshot.
 */
public final class ModSettings {
	public enum HudPosition { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

	/** Minimum time between two automatic status rounds for notifications (spec: at least 120 seconds). */
	public static final int MIN_NOTIFICATION_INTERVAL_SECONDS = 120;
	public static final int MAX_NOTIFICATION_INTERVAL_SECONDS = 900;
	public static final int DEFAULT_NOTIFICATION_INTERVAL_SECONDS = 180;
	public static final int MIN_HUD_SCALE = 50;
	public static final int MAX_HUD_SCALE = 150;
	public static final int MIN_HUD_OPACITY = 0;
	public static final int MAX_HUD_OPACITY = 100;

	private boolean multiplayerButton = true;
	private boolean disconnectButton = true;

	private boolean notificationsEnabled;
	private int notificationIntervalSeconds = DEFAULT_NOTIFICATION_INTERVAL_SECONDS;
	private boolean notifyOnline = true;
	private boolean notifyOffline = true;

	private boolean hudEnabled;
	private HudPosition hudPosition = HudPosition.TOP_LEFT;
	private int hudScale = 100;
	private int hudOpacity = 50;
	private boolean hudBackground = true;
	private boolean hudShowAddress = true;
	private boolean hudShowPlayers = true;
	private boolean hudShowPing = true;
	private boolean hudShowSessionTime = true;

	private boolean sessionHistoryEnabled;

	public static ModSettings defaults() {
		return new ModSettings();
	}

	public ModSettings copy() {
		ModSettings copy = new ModSettings();
		copy.multiplayerButton = multiplayerButton;
		copy.disconnectButton = disconnectButton;
		copy.notificationsEnabled = notificationsEnabled;
		copy.notificationIntervalSeconds = notificationIntervalSeconds;
		copy.notifyOnline = notifyOnline;
		copy.notifyOffline = notifyOffline;
		copy.hudEnabled = hudEnabled;
		copy.hudPosition = hudPosition;
		copy.hudScale = hudScale;
		copy.hudOpacity = hudOpacity;
		copy.hudBackground = hudBackground;
		copy.hudShowAddress = hudShowAddress;
		copy.hudShowPlayers = hudShowPlayers;
		copy.hudShowPing = hudShowPing;
		copy.hudShowSessionTime = hudShowSessionTime;
		copy.sessionHistoryEnabled = sessionHistoryEnabled;
		return copy;
	}

	public boolean multiplayerButton() {
		return multiplayerButton;
	}

	public void setMultiplayerButton(boolean value) {
		multiplayerButton = value;
	}

	public boolean disconnectButton() {
		return disconnectButton;
	}

	public void setDisconnectButton(boolean value) {
		disconnectButton = value;
	}

	public boolean notificationsEnabled() {
		return notificationsEnabled;
	}

	public void setNotificationsEnabled(boolean value) {
		notificationsEnabled = value;
	}

	public int notificationIntervalSeconds() {
		return notificationIntervalSeconds;
	}

	public void setNotificationIntervalSeconds(int value) {
		notificationIntervalSeconds = clamp(value, MIN_NOTIFICATION_INTERVAL_SECONDS, MAX_NOTIFICATION_INTERVAL_SECONDS);
	}

	public boolean notifyOnline() {
		return notifyOnline;
	}

	public void setNotifyOnline(boolean value) {
		notifyOnline = value;
	}

	public boolean notifyOffline() {
		return notifyOffline;
	}

	public void setNotifyOffline(boolean value) {
		notifyOffline = value;
	}

	public boolean hudEnabled() {
		return hudEnabled;
	}

	public void setHudEnabled(boolean value) {
		hudEnabled = value;
	}

	public HudPosition hudPosition() {
		return hudPosition;
	}

	public void setHudPosition(HudPosition value) {
		hudPosition = value == null ? HudPosition.TOP_LEFT : value;
	}

	public int hudScale() {
		return hudScale;
	}

	public void setHudScale(int value) {
		hudScale = clamp(value, MIN_HUD_SCALE, MAX_HUD_SCALE);
	}

	public int hudOpacity() {
		return hudOpacity;
	}

	public void setHudOpacity(int value) {
		hudOpacity = clamp(value, MIN_HUD_OPACITY, MAX_HUD_OPACITY);
	}

	public boolean hudBackground() {
		return hudBackground;
	}

	public void setHudBackground(boolean value) {
		hudBackground = value;
	}

	public boolean hudShowAddress() {
		return hudShowAddress;
	}

	public void setHudShowAddress(boolean value) {
		hudShowAddress = value;
	}

	public boolean hudShowPlayers() {
		return hudShowPlayers;
	}

	public void setHudShowPlayers(boolean value) {
		hudShowPlayers = value;
	}

	public boolean hudShowPing() {
		return hudShowPing;
	}

	public void setHudShowPing(boolean value) {
		hudShowPing = value;
	}

	public boolean hudShowSessionTime() {
		return hudShowSessionTime;
	}

	public void setHudShowSessionTime(boolean value) {
		hudShowSessionTime = value;
	}

	public boolean sessionHistoryEnabled() {
		return sessionHistoryEnabled;
	}

	public void setSessionHistoryEnabled(boolean value) {
		sessionHistoryEnabled = value;
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}
}
