package tr.mcapi.mod.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;

import tr.mcapi.mod.client.bootstrap.ForgeClientMod;

/**
 * Forge for Minecraft 1.21.6–1.21.8 only (mod/build.gradle leaves it out of every other build): Forge removed its HUD
 * events there and added {@code AddGuiOverlayLayersEvent} in 1.21.9. Draws the optional HUD after vanilla's, the same
 * place the other loaders put it. It only draws and never changes vanilla behaviour.
 */
@Mixin(Gui.class)
abstract class ForgeGuiMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void liveserverbrowser$drawHud(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
		if (!Minecraft.getInstance().options.hideGui) {
			ForgeClientMod.drawHud(graphics);
		}
	}
}
