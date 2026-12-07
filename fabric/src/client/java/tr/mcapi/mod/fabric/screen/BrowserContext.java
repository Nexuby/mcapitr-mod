package tr.mcapi.mod.fabric.screen;

import java.util.Objects;

import net.minecraft.client.gui.screens.Screen;

import tr.mcapi.mod.McapiServices;

/**
 * What every Live Server Browser screen needs: the screen to return to when the browser is closed (normally the
 * vanilla multiplayer screen) and the shared services.
 */
public record BrowserContext(Screen root, McapiServices services) {
	public BrowserContext {
		Objects.requireNonNull(services, "services");
	}
}
