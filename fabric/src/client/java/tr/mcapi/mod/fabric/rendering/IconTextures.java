package tr.mcapi.mod.fabric.rendering;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.ServerIcon;
import tr.mcapi.mod.domain.service.ServerIconService;
import tr.mcapi.mod.fabric.compat.Compat;
import tr.mcapi.mod.fabric.compat.Ui;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * GPU textures for server favicons, keyed by content hash. At most {@link #MAX_TEXTURES} are kept; the least
 * recently used one is released. Must be used on the render thread (screens draw there). An image Minecraft
 * cannot decode is remembered as broken and not retried.
 */
public final class IconTextures {
	/** Enough for every row a list can show at once at GUI scale 1, so drawing never re-uploads textures. */
	public static final int MAX_TEXTURES = 128;
	/** Vanilla's picture for a server without an icon (the multiplayer list uses it too). */
	public static final Identifier PLACEHOLDER = Identifier.withDefaultNamespace("textures/misc/unknown_server.png");
	private static final Identifier BROKEN = Compat.id("broken");

	private static final Map<String, Identifier> TEXTURES = new LinkedHashMap<>(16, 0.75f, true);

	private IconTextures() {
	}

	/** Draws the icon at {@code size}x{@code size}; returns false when there is nothing to draw. */
	public static boolean draw(Ui graphics, ServerIcon icon, int x, int y, int size) {
		Optional<Identifier> texture = texture(icon);
		if (texture.isEmpty()) {
			return false;
		}
		graphics.texture(texture.get(), x, y, size);
		return true;
	}

	/** Draws the icon, or {@link #PLACEHOLDER} when there is none (yet). */
	public static void drawOrPlaceholder(Ui graphics, ServerIcon icon, int x, int y, int size) {
		if (!draw(graphics, icon, x, y, size)) {
			graphics.texture(PLACEHOLDER, x, y, size);
		}
	}

	/**
	 * Draws the server's icon from {@code icons}, or {@link #PLACEHOLDER} while it is loading, missing or the server
	 * is Bedrock. Asking starts the icon request the first time, so call it only for servers that are on screen.
	 */
	public static void drawServer(Ui graphics, ServerIconService icons, ServerAddress address, Edition edition, int x, int y, int size) {
		drawOrPlaceholder(graphics, icons.icon(address, edition).orElse(null), x, y, size);
	}

	private static Optional<Identifier> texture(ServerIcon icon) {
		if (icon == null) {
			return Optional.empty();
		}
		Identifier existing = TEXTURES.get(icon.hash());
		if (existing != null) {
			return existing == BROKEN ? Optional.empty() : Optional.of(existing);
		}
		Identifier id = Compat.id("server_icon/" + icon.hash());
		try {
			NativeImage image = NativeImage.read(icon.png());
			Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, image));
		} catch (IOException | RuntimeException e) {
			remember(icon.hash(), BROKEN);
			return Optional.empty();
		}
		remember(icon.hash(), id);
		return Optional.of(id);
	}

	private static void remember(String hash, Identifier id) {
		TEXTURES.put(hash, id);
		while (TEXTURES.size() > MAX_TEXTURES) {
			var eldest = TEXTURES.entrySet().iterator().next();
			TEXTURES.remove(eldest.getKey());
			if (eldest.getValue() != BROKEN) {
				Minecraft.getInstance().getTextureManager().release(eldest.getValue());
			}
		}
	}
}
