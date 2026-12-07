package tr.mcapi.mod.fabric.bootstrap;

import java.time.Clock;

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
 * Client entrypoint. Creates the services (no network traffic until the player opens an MCAPI.TR screen),
 * adds the MCAPI.TR button to the vanilla multiplayer screen and shuts the HTTP client down on exit.
 */
public final class McapiClientMod implements ClientModInitializer {
	public static final String MOD_ID = "mcapitr";

	@Override
	public void onInitializeClient() {
		String userAgent = UserAgent.of(versionOf(MOD_ID), "Fabric", versionOf("minecraft"));
		McapiServices services = new McapiServices(ApiClientSettings.production(), userAgent, Clock.systemUTC());

		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof JoinMultiplayerScreen multiplayerScreen) {
				MultiplayerScreenIntegration.addButton(client, multiplayerScreen, scaledWidth, services.serverData());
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
