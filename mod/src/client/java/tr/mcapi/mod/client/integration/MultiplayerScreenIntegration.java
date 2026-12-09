package tr.mcapi.mod.client.integration;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.McapiServices;
import tr.mcapi.mod.client.compat.Compat;
import tr.mcapi.mod.client.screen.BrowserContext;
import tr.mcapi.mod.client.screen.TabbedScreen;

/**
 * The "Server Browser" button for the top-right corner of the vanilla multiplayer screen. The loader's entrypoint adds
 * it through its screen event; the vanilla layout is not changed and no mixin is used.
 */
public final class MultiplayerScreenIntegration {
	private static final int BUTTON_HEIGHT = 20;
	private static final int MARGIN = 6;

	private MultiplayerScreenIntegration() {
	}

	public static Button button(Minecraft client, JoinMultiplayerScreen screen, int scaledWidth, McapiServices services) {
		Component label = Component.translatable("liveserverbrowser.button.open");
		int width = Math.max(90, client.font.width(label) + 16);
		return Button.builder(label,
						pressed -> Compat.setScreen(client, TabbedScreen.Tab.OVERVIEW.create(new BrowserContext(screen, services))))
				.bounds(scaledWidth - width - MARGIN, MARGIN, width, BUTTON_HEIGHT)
				.tooltip(Tooltip.create(Component.translatable("liveserverbrowser.button.open.tooltip")))
				.build();
	}
}
