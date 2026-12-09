package tr.mcapi.mod.client.bootstrap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.9
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

import tr.mcapi.mod.client.compat.Compat;
import tr.mcapi.mod.client.compat.Ui;

/**
 * Forge client entrypoint (built only for the Forge JARs). Forwards Forge events to {@link ClientCore}. The mixins are
 * listed in the JAR manifest: {@code ConnectScreenMixin}, and on 1.21.6–1.21.8, where Forge has no HUD event,
 * {@code ForgeGuiMixin}. {@code mods.toml} marks the mod client-only.
 */
@Mod(ClientCore.MOD_ID)
public final class ForgeClientMod {
	private static volatile ClientCore core;

	public ForgeClientMod(FMLJavaModLoadingContext context) {
		String version = context.getContainer().getModInfo().getVersion().toString();
		ClientCore core = new ClientCore("Forge", version, versionOf("minecraft"), FMLPaths.CONFIGDIR.get());
		ForgeClientMod.core = core;

		//? if >=1.21.9 {
		RegisterKeyMappingsEvent.BUS.addListener(event -> event.register(core.openKey()));
		AddGuiOverlayLayersEvent.BUS.addListener(event -> event.getLayeredDraw()
				.add(Compat.id("server_info"), (graphics, deltaTracker) -> core.drawHud(new Ui(graphics))));
		//?} else
		/*RegisterKeyMappingsEvent.getBus(context.getModBusGroup()).addListener(event -> event.register(core.openKey()));*/

		ScreenEvent.Init.Post.BUS.addListener(event -> {
			Screen screen = event.getScreen();
			core.afterScreenInit(Minecraft.getInstance(), screen, screen.width, widget -> {
				event.addListener(widget);
				ClientCore.moveFirst(screen, widget);
			});
		});
		TickEvent.ClientTickEvent.Post.BUS.addListener(event -> core.endClientTick(Minecraft.getInstance()));
		ClientPlayerNetworkEvent.LoggingIn.BUS.addListener(event -> core.onJoin(Minecraft.getInstance()));
		ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(event -> core.onDisconnect());
		GameShuttingDownEvent.BUS.addListener(event -> core.stop());
	}

	// 1.21.6-1.21.8: called by ForgeGuiMixin after vanilla drew its HUD.
	//? if <1.21.9 {
	/*public static void drawHud(net.minecraft.client.gui.GuiGraphics graphics) {
		ClientCore current = core;
		if (current != null) {
			current.drawHud(new Ui(graphics));
		}
	}
	*///?}

	private static String versionOf(String modId) {
		//? if >=26.1 {
		return ModList.getModContainerById(modId)
		//?} else
		/*return ModList.get().getModContainerById(modId)*/
				.map(container -> container.getModInfo().getVersion().toString())
				.orElse("unknown");
	}
}
