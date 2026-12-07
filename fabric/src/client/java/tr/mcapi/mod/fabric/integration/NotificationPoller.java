package tr.mcapi.mod.fabric.integration;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.McapiServices;
import tr.mcapi.mod.config.ModSettings;
import tr.mcapi.mod.domain.model.Favorite;
import tr.mcapi.mod.domain.model.ServerStatus;
import tr.mcapi.mod.domain.service.StatusChangeDetector;
import tr.mcapi.mod.infrastructure.cache.CacheResult;

/**
 * Checks the favorites marked for notifications while the game is running (never in the background after it is
 * closed) and shows a vanilla toast when one comes online or goes offline. Off by default.
 *
 * <p>Budget: at most {@code FavoritesRepository.MAX_WATCHED} (10) status requests per round and at least 120 seconds
 * between rounds, so at most 5 requests per minute out of the mod's 30. The requests go through the shared status
 * cache, so a server the player just looked at is not asked again. A round starts only when the previous one has
 * finished. Called from the client tick.
 */
public final class NotificationPoller {
	private final McapiServices services;
	private final StatusChangeDetector detector = new StatusChangeDetector();
	private Instant nextRound = Instant.EPOCH;
	private int inFlight;
	private boolean wasEnabled;

	public NotificationPoller(McapiServices services) {
		this.services = services;
	}

	public void tick(Minecraft client) {
		ModSettings settings = services.settings().settings();
		if (!settings.notificationsEnabled()) {
			if (wasEnabled) {
				detector.clear();
				wasEnabled = false;
			}
			return;
		}
		wasEnabled = true;
		Instant now = Instant.now();
		if (inFlight > 0 || now.isBefore(nextRound)) {
			return;
		}
		List<Favorite> watched = services.favorites().watched();
		Set<String> keys = watched.stream().map(Favorite::key).collect(Collectors.toSet());
		detector.retain(keys);
		nextRound = now.plusSeconds(settings.notificationIntervalSeconds());
		for (Favorite favorite : watched) {
			inFlight++;
			services.serverData().status(favorite.address(), favorite.edition())
					.whenComplete((result, error) -> client.execute(() -> {
						inFlight--;
						if (error == null && result != null) {
							handle(favorite, result);
						}
					}));
		}
	}

	private void handle(Favorite favorite, CacheResult<ServerStatus> result) {
		ModSettings settings = services.settings().settings();
		if (!settings.notificationsEnabled()) {
			return;
		}
		Optional<StatusChangeDetector.Change> change = detector.observe(favorite.key(), result.value().availability(),
				!result.stale(), Instant.now());
		change.ifPresent(value -> {
			boolean online = value == StatusChangeDetector.Change.CAME_ONLINE;
			if (online ? settings.notifyOnline() : settings.notifyOffline()) {
				ServerActions.toast(Component.translatable("liveserverbrowser.name"), Component.translatable(
						online ? "liveserverbrowser.notify.online" : "liveserverbrowser.notify.offline", favorite.displayName()));
			}
		});
	}
}
