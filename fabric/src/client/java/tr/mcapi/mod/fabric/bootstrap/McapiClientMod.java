package tr.mcapi.mod.fabric.bootstrap;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;

import tr.mcapi.mod.McapiServices;
import tr.mcapi.mod.config.ApiClientSettings;
import tr.mcapi.mod.fabric.integration.MultiplayerScreenIntegration;
import tr.mcapi.mod.util.UserAgent;

/**
 * Client entrypoint. Creates the services (no network traffic until the player opens a browser screen), adds the
 * Server Browser button to the vanilla multiplayer screen and shuts the HTTP client down on exit.
 */
public final class McapiClientMod implements ClientModInitializer {
	public static final String MOD_ID = "liveserverbrowser";
	private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitializeClient() {
		String userAgent = UserAgent.of(versionOf(MOD_ID), "Fabric", versionOf("minecraft"));
		McapiServices services = new McapiServices(ApiClientSettings.production(), userAgent, Clock.systemUTC(),
				FabricLoader.getInstance().getConfigDir().resolve(MOD_ID), LOGGER::warn);

		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof JoinMultiplayerScreen multiplayerScreen) {
				MultiplayerScreenIntegration.addButton(client, multiplayerScreen, scaledWidth, services);
			}
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> services.close());
	}

	private static String versionOf(String modId) {
		return FabricLoader.getInstance().getModContainer(modId)
				.map(container -> container.getMetadata().getVersion().getFriendlyString())
				.orElse("unknown");
	}
}
