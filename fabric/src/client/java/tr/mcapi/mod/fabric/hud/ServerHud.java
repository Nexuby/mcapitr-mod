package tr.mcapi.mod.fabric.hud;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.McapiServices;
import tr.mcapi.mod.config.ModSettings;
import tr.mcapi.mod.fabric.integration.PlaySessionTracker;
import tr.mcapi.mod.fabric.rendering.UiText;

/**
 * Optional in-game panel (off by default) with the current server's address, the number of players in the tab list,
 * the player's own ping and the session time. Everything comes from the local client; the HUD never sends a
 * request. Hidden while the debug screen is open, in singleplayer, and the address follows vanilla's "hide server
 * address" option.
 */
public final class ServerHud implements HudElement {
	private static final int PADDING = 3;
	private static final int MARGIN = 4;
	private static final int MAX_TEXT_WIDTH = 180;

	private final McapiServices services;
	private final PlaySessionTracker sessions;

	public ServerHud(McapiServices services, PlaySessionTracker sessions) {
		this.services = services;
		this.sessions = sessions;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		ModSettings settings = services.settings().settings();
		Minecraft minecraft = Minecraft.getInstance();
		if (!settings.hudEnabled() || minecraft.getDebugOverlay().showDebugScreen()) {
			return;
		}
		ClientPacketListener connection = minecraft.getConnection();
		ServerData server = minecraft.getCurrentServer();
		if (connection == null || server == null || minecraft.player == null) {
			return;
		}
		List<String> lines = lines(settings, minecraft, connection, server);
		if (lines.isEmpty()) {
			return;
		}
		var font = minecraft.font;
		int textWidth = 0;
		for (String line : lines) {
			textWidth = Math.max(textWidth, font.width(line));
		}
		int boxWidth = textWidth + PADDING * 2;
		int boxHeight = lines.size() * (font.lineHeight + 1) - 1 + PADDING * 2;
		float scale = settings.hudScale() / 100f;
		int screenWidth = (int) (graphics.guiWidth() / scale);
		int screenHeight = (int) (graphics.guiHeight() / scale);
		boolean right = settings.hudPosition() == ModSettings.HudPosition.TOP_RIGHT || settings.hudPosition() == ModSettings.HudPosition.BOTTOM_RIGHT;
		boolean bottom = settings.hudPosition() == ModSettings.HudPosition.BOTTOM_LEFT || settings.hudPosition() == ModSettings.HudPosition.BOTTOM_RIGHT;
		int x = right ? screenWidth - boxWidth - MARGIN : MARGIN;
		// Bottom positions sit above the hotbar/chat area's usual height.
		int y = bottom ? screenHeight - boxHeight - 60 : MARGIN;

		graphics.pose().pushMatrix();
		graphics.pose().scale(scale, scale);
		if (settings.hudBackground() && settings.hudOpacity() > 0) {
			int alpha = Math.round(settings.hudOpacity() * 2.55f);
			graphics.fill(x, y, x + boxWidth, y + boxHeight, alpha << 24);
		}
		int lineY = y + PADDING;
		for (String line : lines) {
			graphics.text(font, line, x + PADDING, lineY, UiText.WHITE, true);
			lineY += font.lineHeight + 1;
		}
		graphics.pose().popMatrix();
	}

	private List<String> lines(ModSettings settings, Minecraft minecraft, ClientPacketListener connection, ServerData server) {
		List<String> lines = new ArrayList<>(4);
		var font = minecraft.font;
		if (settings.hudShowAddress()) {
			String address = minecraft.options.hideServerAddress ? Component.translatable("liveserverbrowser.hud.address_hidden").getString() : server.ip;
			lines.add(UiText.fit(font, address, MAX_TEXT_WIDTH));
		}
		if (settings.hudShowPlayers()) {
			lines.add(Component.translatable("liveserverbrowser.hud.players", connection.getListedOnlinePlayers().size()).getString());
		}
		if (settings.hudShowPing()) {
			PlayerInfo self = connection.getPlayerInfo(minecraft.player.getUUID());
			lines.add(self == null
					? Component.translatable("liveserverbrowser.hud.ping_unknown").getString()
					: Component.translatable("liveserverbrowser.hud.ping", self.getLatency()).getString());
		}
		if (settings.hudShowSessionTime()) {
			sessions.since().ifPresent(since -> lines.add(Component.translatable("liveserverbrowser.hud.session",
					clock(Duration.between(since, Instant.now()))).getString()));
		}
		return lines;
	}

	static String clock(Duration duration) {
		long seconds = Math.max(0, duration.toSeconds());
		long hours = seconds / 3600;
		long minutes = (seconds % 3600) / 60;
		return hours > 0 ? String.format("%d:%02d:%02d", hours, minutes, seconds % 60) : String.format("%d:%02d", minutes, seconds % 60);
	}
}
