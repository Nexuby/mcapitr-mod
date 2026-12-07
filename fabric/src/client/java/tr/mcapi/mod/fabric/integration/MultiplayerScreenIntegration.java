package tr.mcapi.mod.fabric.integration;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.domain.service.ServerDataService;
import tr.mcapi.mod.fabric.screen.DiscoverScreen;

/**
 * Adds one button to the top-right corner of the vanilla multiplayer screen through Fabric's screen API.
 * The vanilla layout is not changed and no mixin is used.
 */
public final class MultiplayerScreenIntegration {
	private static final int BUTTON_WIDTH = 80;
	private static final int BUTTON_HEIGHT = 20;
	private static final int MARGIN = 6;

	private MultiplayerScreenIntegration() {
	}

	public static void addButton(Minecraft client, JoinMultiplayerScreen screen, int scaledWidth, ServerDataService data) {
		Button button = Button.builder(Component.translatable("mcapitr.button.open"),
						pressed -> client.gui.setScreen(new DiscoverScreen(screen, data)))
				.bounds(scaledWidth - BUTTON_WIDTH - MARGIN, MARGIN, BUTTON_WIDTH, BUTTON_HEIGHT)
				.tooltip(Tooltip.create(Component.translatable("mcapitr.button.open.tooltip")))
				.build();
		Screens.getWidgets(screen).add(button);
	}
}
