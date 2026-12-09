package tr.mcapi.mod.client.bootstrap;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//?} else
/*import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;*/
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;

import tr.mcapi.mod.client.compat.Compat;
import tr.mcapi.mod.client.compat.Ui;

/**
 * Fabric client entrypoint (built only for the Fabric JARs). Forwards Fabric API events to {@link ClientCore}. The
 * button is added through Fabric's screen API; the only mixin is {@code ConnectScreenMixin}.
 */
public final class FabricClientMod implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientCore core = new ClientCore("Fabric", versionOf(ClientCore.MOD_ID), versionOf("minecraft"),
				FabricLoader.getInstance().getConfigDir());

		//? if >=26.1 {
		KeyMappingHelper.registerKeyMapping(core.openKey());
		//?} else
		/*KeyBindingHelper.registerKeyBinding(core.openKey());*/

		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) ->
				core.afterScreenInit(client, screen, scaledWidth, widget -> {
					// First in the list: Screen#mouseClicked gives the click to the first child that accepts it, and
					// on 26.3 a vanilla element earlier in the list took clicks at the button's position.
					//? if >=26.1 {
					Screens.getWidgets(screen).add(0, widget);
					//?} else
					/*Screens.getButtons(screen).add(0, widget);*/
				}));
		ClientTickEvents.END_CLIENT_TICK.register(core::endClientTick);
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> core.onJoin(client));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> core.onDisconnect());
		HudElementRegistry.addLast(Compat.id("server_info"), (graphics, deltaTracker) -> core.drawHud(new Ui(graphics)));
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> core.stop());
	}

	private static String versionOf(String modId) {
		return FabricLoader.getInstance().getModContainer(modId)
				.map(container -> container.getMetadata().getVersion().getFriendlyString())
				.orElse("unknown");
	}
}
