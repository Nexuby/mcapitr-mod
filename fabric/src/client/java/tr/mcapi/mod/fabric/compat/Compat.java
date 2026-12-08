package tr.mcapi.mod.fabric.compat;

import com.mojang.blaze3d.platform.InputConstants;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//?} else
/*import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;*/
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Minecraft and Fabric API calls whose names or signatures differ between the supported Minecraft versions. Code
 * outside the {@code compat} package calls these instead of the version-specific APIs. Drawing is in {@link Ui}; screen
 * rendering and input events are bridged in {@code BrandedScreen}.
 *
 * <p>The {@code //? if} comments are Stonecutter conditions: each Minecraft version's build uncomments its own branch.
 * The source is kept in the state of the newest version (see {@code fabric/stonecutter.gradle}). Up to 1.21.10
 * {@code Identifier} is called {@code ResourceLocation}; {@code fabric/build.gradle} swaps the name for those builds.
 */
public final class Compat {
	public static final String MOD_ID = "liveserverbrowser";

	private Compat() {
	}

	/** An identifier in the mod's namespace. */
	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	/** The open screen, or {@code null} while playing. */
	public static Screen currentScreen(Minecraft minecraft) {
		//? if >=26.2 {
		return minecraft.gui.screen();
		//?} else
		/*return minecraft.screen;*/
	}

	public static void setScreen(Minecraft minecraft, Screen screen) {
		//? if >=26.2 {
		minecraft.gui.setScreen(screen);
		//?} else
		/*minecraft.setScreen(screen);*/
	}

	/** Adds a widget to another mod's or vanilla's screen, in front of its other widgets (first in the click order). */
	public static void addWidgetFirst(Screen screen, AbstractWidget widget) {
		//? if >=26.1 {
		Screens.getWidgets(screen).add(0, widget);
		//?} else
		/*Screens.getButtons(screen).add(0, widget);*/
	}

	/** Shows a vanilla system toast, replacing one of the same kind that is still visible. */
	public static void toast(Minecraft minecraft, Component title, Component message) {
		//? if >=26.2 {
		var toasts = minecraft.gui.toastManager();
		//?} else
		/*var toasts = minecraft.getToastManager();*/
		SystemToast.addOrUpdate(toasts, SystemToast.SystemToastId.PERIODIC_NOTIFICATION, title, message);
	}

	/** Whether a mouse button number from an input event is the left button (the numbering differs per version). */
	public static boolean isLeftButton(int button) {
		return button == InputConstants.MOUSE_BUTTON_LEFT;
	}

	/** Whether a key code from an input event is Enter or keypad Enter. */
	public static boolean isEnter(int key) {
		return key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER;
	}

	/** Registers a key mapping in the mod's own Controls category. Unbound keys use {@link #UNBOUND}. */
	public static KeyMapping registerKey(String name, int defaultKey) {
		//? if >=1.21.9 {
		KeyMapping key = new KeyMapping(name, defaultKey, KeyMapping.Category.register(id("main")));
		//?} else
		/*KeyMapping key = new KeyMapping(name, defaultKey, "key.category." + MOD_ID + ".main");*/
		//? if >=26.1 {
		return KeyMappingHelper.registerKeyMapping(key);
		//?} else
		/*return KeyBindingHelper.registerKeyBinding(key);*/
	}

	/** Key code for a key mapping that has no default key. */
	public static final int UNBOUND = InputConstants.UNKNOWN.getValue();

	/** Something drawn on the in-game HUD. */
	@FunctionalInterface
	public interface HudDrawer {
		void draw(Ui ui);
	}

	/** Adds a HUD element drawn after (above) the vanilla HUD. */
	public static void registerHud(String path, HudDrawer drawer) {
		HudElementRegistry.addLast(id(path), (graphics, deltaTracker) -> drawer.draw(new Ui(graphics)));
	}
}
