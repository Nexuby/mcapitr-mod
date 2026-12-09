package tr.mcapi.mod.client.bootstrap;

import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;

import tr.mcapi.mod.McapiServices;
import tr.mcapi.mod.client.compat.Compat;
import tr.mcapi.mod.client.compat.Ui;
import tr.mcapi.mod.client.hud.ServerHud;
import tr.mcapi.mod.client.integration.DisconnectScreenIntegration;
import tr.mcapi.mod.client.integration.MultiplayerScreenIntegration;
import tr.mcapi.mod.client.integration.NotificationPoller;
import tr.mcapi.mod.client.integration.PlaySessionTracker;
import tr.mcapi.mod.client.screen.BrowserContext;
import tr.mcapi.mod.client.screen.TabbedScreen;
import tr.mcapi.mod.config.ApiClientSettings;
import tr.mcapi.mod.util.UserAgent;

/**
 * The part of the client setup that does not depend on the mod loader. Each loader's entrypoint ({@code FabricClientMod},
 * {@code NeoForgeClientMod}, {@code ForgeClientMod}) creates one instance and forwards its own events to it: screen
 * init, end of client tick, joining and leaving a server, drawing the HUD and shutting down. It also registers the key
 * mapping this class creates.
 *
 * <p>Creating it starts no network traffic; requests begin when the player opens a browser screen or turns
 * notifications on.
 */
public final class ClientCore {
	public static final String MOD_ID = "liveserverbrowser";
	private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static volatile String modVersion = "?";

	private final McapiServices services;
	private final KeyMapping openKey;
	private final NotificationPoller notifications;
	private final PlaySessionTracker sessions;
	private final ServerHud hud;

	/**
	 * @param loader           loader name for the User-Agent: {@code Fabric}, {@code NeoForge} or {@code Forge}
	 * @param version          this mod's version
	 * @param minecraftVersion the running Minecraft version
	 * @param configDir        the game's config folder; settings go to {@code <configDir>/liveserverbrowser}
	 */
	public ClientCore(String loader, String version, String minecraftVersion, Path configDir) {
		modVersion = version;
		String userAgent = UserAgent.of(version, loader, minecraftVersion);
		this.services = new McapiServices(ApiClientSettings.production(), userAgent, Clock.systemUTC(),
				configDir.resolve(MOD_ID), LOGGER::warn);
		// Unbound by default so it cannot clash with vanilla or other mods; the player picks a key in Controls.
		this.openKey = Compat.newKeyMapping("key.liveserverbrowser.open", Compat.UNBOUND);
		this.notifications = new NotificationPoller(services);
		this.sessions = new PlaySessionTracker(services);
		this.hud = new ServerHud(services, sessions);
	}

	/** This mod's version as the loader reported it, for the About section of the settings screen. */
	public static String modVersion() {
		return modVersion;
	}

	/** The key mapping that opens the browser. The entrypoint registers it with its loader. */
	public KeyMapping openKey() {
		return openKey;
	}

	/**
	 * After a screen was initialised: adds the Server Browser button to the multiplayer screen and the diagnose
	 * button to the disconnect screen, if those are turned on in the settings.
	 *
	 * @param addFirst adds a widget to {@code screen} in front of its other widgets (first in the click order)
	 */
	public void afterScreenInit(Minecraft client, Screen screen, int scaledWidth, Consumer<AbstractWidget> addFirst) {
		if (screen instanceof JoinMultiplayerScreen multiplayerScreen && services.settings().settings().multiplayerButton()) {
			addFirst.accept(MultiplayerScreenIntegration.button(client, multiplayerScreen, scaledWidth, services));
		} else if (screen instanceof DisconnectedScreen disconnectedScreen && services.settings().settings().disconnectButton()) {
			DisconnectScreenIntegration.button(client, disconnectedScreen, scaledWidth, services).ifPresent(addFirst);
		}
	}

	/**
	 * Puts a widget that was just added to the screen first among its children. For loaders whose screen event only
	 * appends: Screen#mouseClicked gives the click to the first child that accepts it, and on 26.3 a vanilla element
	 * earlier in the list took clicks at the button's position.
	 */
	@SuppressWarnings("unchecked")
	public static void moveFirst(Screen screen, AbstractWidget widget) {
		List<GuiEventListener> children = (List<GuiEventListener>) screen.children();
		if (children.remove(widget)) {
			children.add(0, widget);
		}
	}

	/** At the end of every client tick: the open key and the favorite notifications. */
	public void endClientTick(Minecraft client) {
		while (openKey.consumeClick()) {
			if (Compat.currentScreen(client) == null) {
				Compat.setScreen(client, TabbedScreen.Tab.OVERVIEW.create(new BrowserContext(null, services)));
			}
		}
		notifications.tick(client);
	}

	public void onJoin(Minecraft client) {
		sessions.onJoin(client);
	}

	public void onDisconnect() {
		sessions.onDisconnect();
	}

	/** Draws the optional HUD (it draws nothing while turned off). */
	public void drawHud(Ui ui) {
		hud.draw(ui);
	}

	/** When the game shuts down: ends the play session and stops the HTTP client. */
	public void stop() {
		sessions.onDisconnect();
		services.close();
	}
}
