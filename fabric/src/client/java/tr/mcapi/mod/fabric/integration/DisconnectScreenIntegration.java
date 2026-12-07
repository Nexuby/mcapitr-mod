package tr.mcapi.mod.fabric.integration;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.McapiServices;
import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.ServerSummary;
import tr.mcapi.mod.fabric.compat.Compat;
import tr.mcapi.mod.fabric.screen.BrowserContext;
import tr.mcapi.mod.fabric.screen.DiagnosticsScreen;
import tr.mcapi.mod.validation.InvalidServerAddressException;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * Adds "Diagnose with MCAPI.TR" to vanilla's disconnect screen for the server the player tried to join. Nothing is
 * sent until the player presses the button and then Run on the diagnostics screen. Addresses that are private or
 * otherwise not allowed by {@link ServerAddress} get no button.
 */
public final class DisconnectScreenIntegration {
	private static final int MARGIN = 6;

	private DisconnectScreenIntegration() {
	}

	public static void addButton(Minecraft client, DisconnectedScreen screen, int scaledWidth, McapiServices services) {
		String raw = LastServer.address().orElse(null);
		if (raw == null) {
			return;
		}
		ServerAddress address;
		try {
			address = ServerAddress.parse(raw);
		} catch (InvalidServerAddressException e) {
			return;
		}
		ServerSummary server = new ServerSummary(null, address, Edition.JAVA, Availability.UNKNOWN,
				null, null, null, null, null, null);
		Component label = Component.translatable("liveserverbrowser.disconnect.diagnose");
		int width = Math.max(110, client.font.width(label) + 16);
		Button button = Button.builder(label,
						pressed -> Compat.setScreen(client, new DiagnosticsScreen(new BrowserContext(screen, services), screen, server)))
				.bounds(scaledWidth - width - MARGIN, MARGIN, width, 20)
				.tooltip(Tooltip.create(Component.translatable("liveserverbrowser.disconnect.diagnose.tooltip", address.toDisplayString())))
				.build();
		Screens.getWidgets(screen).add(0, button);
	}
}
