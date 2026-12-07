package tr.mcapi.mod.fabric.integration;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.McapiServices;
import tr.mcapi.mod.fabric.compat.Compat;
import tr.mcapi.mod.fabric.screen.BrowserContext;
import tr.mcapi.mod.fabric.screen.TabbedScreen;

/**
 * Adds one "Server Browser" button to the top-right corner of the vanilla multiplayer screen through Fabric's
 * screen API. The vanilla layout is not changed and no mixin is used.
 */
public final class MultiplayerScreenIntegration {
	private static final int BUTTON_HEIGHT = 20;
	private static final int MARGIN = 6;

	private MultiplayerScreenIntegration() {
	}

	public static void addButton(Minecraft client, JoinMultiplayerScreen screen, int scaledWidth, McapiServices services) {
		Component label = Component.translatable("liveserverbrowser.button.open");
		int width = Math.max(90, client.font.width(label) + 16);
		Button button = Button.builder(label,
						pressed -> Compat.setScreen(client, TabbedScreen.Tab.OVERVIEW.create(new BrowserContext(screen, services))))
				.bounds(scaledWidth - width - MARGIN, MARGIN, width, BUTTON_HEIGHT)
				.tooltip(Tooltip.create(Component.translatable("liveserverbrowser.button.open.tooltip")))
				.build();
		// Inserted first: Screen#mouseClicked gives the click to the first child that accepts it, and on 26.3 a
		// vanilla element earlier in the list took clicks at this position (found in the dev client on 2026-12-07).
		Screens.getWidgets(screen).add(0, button);
	}
}
