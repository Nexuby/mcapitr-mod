package tr.mcapi.mod.client.integration;

import java.time.Instant;
import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

import tr.mcapi.mod.McapiServices;

/**
 * Follows joining and leaving multiplayer servers. The start time is always kept in memory for the HUD's session
 * timer; the session is written to {@code sessions.json} only when the player turned session history on.
 * Singleplayer worlds have no server data and are ignored. Runs on the client thread.
 */
public final class PlaySessionTracker {
	private final McapiServices services;
	private Instant since;

	public PlaySessionTracker(McapiServices services) {
		this.services = services;
	}

	public void onJoin(Minecraft client) {
		ServerData data = client.getCurrentServer();
		if (data == null || data.ip == null) {
			since = null;
			return;
		}
		since = Instant.now();
		if (services.settings().settings().sessionHistoryEnabled() && !data.isRealm()) {
			services.sessions().start(data.ip);
		}
	}

	public void onDisconnect() {
		since = null;
		services.sessions().end();
	}

	public Optional<Instant> since() {
		return Optional.ofNullable(since);
	}
}
