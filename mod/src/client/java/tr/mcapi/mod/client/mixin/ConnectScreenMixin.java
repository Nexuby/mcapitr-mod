package tr.mcapi.mod.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

import tr.mcapi.mod.client.integration.LastServer;

/**
 * The only mixin: remembers which server the player tried to join, so the disconnect screen can offer a
 * diagnosis for it. The loaders have no event for a connection attempt that fails before the game starts, and
 * {@code Minecraft#getCurrentServer} is already empty by the time the disconnect screen opens. It only reads the
 * arguments and never changes vanilla behaviour.
 */
@Mixin(ConnectScreen.class)
abstract class ConnectScreenMixin {
	@Inject(method = "startConnecting", at = @At("HEAD"))
	private static void liveserverbrowser$rememberServer(Screen parent, Minecraft minecraft, ServerAddress address,
			ServerData data, boolean quickPlay, TransferState transferState, CallbackInfo ci) {
		LastServer.remember(data);
	}
}
