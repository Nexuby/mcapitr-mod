package tr.mcapi.mod.fabric.rendering;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import tr.mcapi.mod.domain.model.ServerIcon;

/**
 * GPU textures for server favicons, keyed by content hash. At most {@link #MAX_TEXTURES} are kept; the least
 * recently used one is released. Must be used on the render thread (screens draw there). An image Minecraft
 * cannot decode is remembered as broken and not retried.
 */
public final class IconTextures {
	public static final int MAX_TEXTURES = 32;
	private static final Identifier BROKEN = Identifier.fromNamespaceAndPath("liveserverbrowser", "broken");

	private static final Map<String, Identifier> TEXTURES = new LinkedHashMap<>(16, 0.75f, true);

	private IconTextures() {
	}

	/** Draws the icon at {@code size}x{@code size}; returns false when there is nothing to draw. */
	public static boolean draw(GuiGraphicsExtractor graphics, ServerIcon icon, int x, int y, int size) {
		Optional<Identifier> texture = texture(icon);
		if (texture.isEmpty()) {
			return false;
		}
		graphics.blit(RenderPipelines.GUI_TEXTURED, texture.get(), x, y, 0f, 0f, size, size, size, size);
		return true;
	}

	private static Optional<Identifier> texture(ServerIcon icon) {
		if (icon == null) {
			return Optional.empty();
		}
		Identifier existing = TEXTURES.get(icon.hash());
		if (existing != null) {
			return existing == BROKEN ? Optional.empty() : Optional.of(existing);
		}
		Identifier id = Identifier.fromNamespaceAndPath("liveserverbrowser", "server_icon/" + icon.hash());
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
