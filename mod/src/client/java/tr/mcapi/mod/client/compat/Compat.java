package tr.mcapi.mod.client.compat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Minecraft calls whose names or signatures differ between the supported Minecraft versions. Code
 * outside the {@code compat} package calls these instead of the version-specific APIs. Drawing is in {@link Ui}; screen
 * rendering and input events are bridged in {@code BrandedScreen}.
 *
 * <p>The {@code //? if} comments are Stonecutter conditions: each Minecraft version's build uncomments its own branch.
 * The source is kept in the state of the newest Fabric node (see {@code mod/stonecutter.gradle}). Up to 1.21.10
 * {@code Identifier} is called {@code ResourceLocation}; {@code mod/build.gradle} swaps the name for those builds.
 * Loader APIs are not used here; they are only in the loaders' entrypoints in {@code bootstrap}.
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

	/** A key mapping in the mod's own Controls category, not yet registered. Unbound keys use {@link #UNBOUND}. */
	public static KeyMapping newKeyMapping(String name, int defaultKey) {
		//? if >=1.21.9 {
		return new KeyMapping(name, defaultKey, KEY_CATEGORY);
		//?} else
		/*return new KeyMapping(name, defaultKey, "key.category." + MOD_ID + ".main");*/
	}

	// The mod's Controls category (1.21.9 and later). NeoForge registers categories through its key mapping event
	// (NeoForgeClientMod) and deprecates the vanilla method; the other loaders use the vanilla one.
	//? if >=1.21.9 && neoforge {
	/*public static final KeyMapping.Category KEY_CATEGORY = new KeyMapping.Category(id("main"));
	*///?} else if >=1.21.9 {
	public static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(id("main"));
	//?}

	/** Key code for a key mapping that has no default key. */
	public static final int UNBOUND = InputConstants.UNKNOWN.getValue();
}
