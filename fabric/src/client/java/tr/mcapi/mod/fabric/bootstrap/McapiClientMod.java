package tr.mcapi.mod.fabric.bootstrap;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.resources.Identifier;

import tr.mcapi.mod.McapiServices;
import tr.mcapi.mod.config.ApiClientSettings;
import tr.mcapi.mod.fabric.hud.ServerHud;
import tr.mcapi.mod.fabric.integration.DisconnectScreenIntegration;
import tr.mcapi.mod.fabric.integration.MultiplayerScreenIntegration;
import tr.mcapi.mod.fabric.integration.NotificationPoller;
import tr.mcapi.mod.fabric.integration.PlaySessionTracker;
import tr.mcapi.mod.fabric.screen.BrowserContext;
import tr.mcapi.mod.fabric.screen.TabbedScreen;
import tr.mcapi.mod.util.UserAgent;

/**
 * Client entrypoint. Creates the services (no network traffic until the player opens a browser screen or turns
 * notifications on), adds the Server Browser button to the multiplayer screen and the diagnose button to the
 * disconnect screen, registers the (unbound by default) key mapping, the optional HUD and the session tracker, and
 * shuts the HTTP client down on exit.
 */
public final class McapiClientMod implements ClientModInitializer {
	public static final String MOD_ID = "liveserverbrowser";
	private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitializeClient() {
		String userAgent = UserAgent.of(versionOf(MOD_ID), "Fabric", versionOf("minecraft"));
		McapiServices services = new McapiServices(ApiClientSettings.production(), userAgent, Clock.systemUTC(),
				FabricLoader.getInstance().getConfigDir().resolve(MOD_ID), LOGGER::warn);

		// Unbound by default so it cannot clash with vanilla or other mods; the player picks a key in Controls.
		KeyMapping openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.liveserverbrowser.open",
				InputConstants.UNKNOWN.getValue(),
				KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"))));
		NotificationPoller notifications = new NotificationPoller(services);
		PlaySessionTracker sessions = new PlaySessionTracker(services);

		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof JoinMultiplayerScreen multiplayerScreen && services.settings().settings().multiplayerButton()) {
				MultiplayerScreenIntegration.addButton(client, multiplayerScreen, scaledWidth, services);
			} else if (screen instanceof DisconnectedScreen disconnectedScreen && services.settings().settings().disconnectButton()) {
				DisconnectScreenIntegration.addButton(client, disconnectedScreen, scaledWidth, services);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (openKey.consumeClick()) {
				if (client.gui.screen() == null) {
					client.gui.setScreen(TabbedScreen.Tab.OVERVIEW.create(new BrowserContext(null, services)));
				}
			}
			notifications.tick(client);
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> sessions.onJoin(client));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> sessions.onDisconnect());
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "server_info"), new ServerHud(services, sessions));
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			sessions.onDisconnect();
			services.close();
		});
	}

	private static String versionOf(String modId) {
		return FabricLoader.getInstance().getModContainer(modId)
				.map(container -> container.getMetadata().getVersion().getFriendlyString())
				.orElse("unknown");
	}
}
