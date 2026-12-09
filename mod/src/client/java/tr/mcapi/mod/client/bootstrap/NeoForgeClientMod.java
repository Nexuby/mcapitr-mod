package tr.mcapi.mod.client.bootstrap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

import tr.mcapi.mod.client.compat.Compat;
import tr.mcapi.mod.client.compat.Ui;

/**
 * NeoForge client entrypoint (built only for the NeoForge JARs). Forwards NeoForge events to {@link ClientCore}. The
 * only mixin is {@code ConnectScreenMixin}, listed in {@code neoforge.mods.toml}.
 */
@Mod(value = ClientCore.MOD_ID, dist = Dist.CLIENT)
public final class NeoForgeClientMod {
	public NeoForgeClientMod(IEventBus modBus, ModContainer container) {
		ClientCore core = new ClientCore("NeoForge", container.getModInfo().getVersion().toString(), versionOf("minecraft"),
				FMLPaths.CONFIGDIR.get());

		modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
			//? if >=1.21.9
			event.registerCategory(Compat.KEY_CATEGORY);
			event.register(core.openKey());
		});
		modBus.addListener(RegisterGuiLayersEvent.class, event ->
				event.registerAboveAll(Compat.id("server_info"), (graphics, deltaTracker) -> core.drawHud(new Ui(graphics))));

		IEventBus bus = NeoForge.EVENT_BUS;
		bus.addListener(ScreenEvent.Init.Post.class, event -> {
			Screen screen = event.getScreen();
			core.afterScreenInit(Minecraft.getInstance(), screen, screen.width, widget -> {
				event.addListener(widget);
				ClientCore.moveFirst(screen, widget);
			});
		});
		bus.addListener(ClientTickEvent.Post.class, event -> core.endClientTick(Minecraft.getInstance()));
		bus.addListener(ClientPlayerNetworkEvent.LoggingIn.class, event -> core.onJoin(Minecraft.getInstance()));
		bus.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> core.onDisconnect());
		bus.addListener(GameShuttingDownEvent.class, event -> core.stop());
	}

	private static String versionOf(String modId) {
		return ModList.get().getModContainerById(modId)
				.map(container -> container.getModInfo().getVersion().toString())
				.orElse("unknown");
	}
}
