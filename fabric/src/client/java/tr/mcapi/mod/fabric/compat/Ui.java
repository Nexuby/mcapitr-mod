package tr.mcapi.mod.fabric.compat;

import java.util.List;

import net.minecraft.client.gui.Font;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else
/*import net.minecraft.client.gui.GuiGraphics;*/
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fStack;

/**
 * The drawing calls the mod uses, independent of the Minecraft version. Minecraft renamed its GUI drawing class
 * ({@code GuiGraphics} up to 1.21.11, {@code GuiGraphicsExtractor} from 26.1) and several of its methods, so screens,
 * widgets and the HUD draw through this class and only this file follows those changes.
 */
public final class Ui {
	//? if >=26.1 {
	private final GuiGraphicsExtractor graphics;

	public Ui(GuiGraphicsExtractor graphics) {
		this.graphics = graphics;
	}

	/** The underlying Minecraft object, for handing back to vanilla rendering. */
	public GuiGraphicsExtractor raw() {
		return graphics;
	}
	//?} else {
	/*private final GuiGraphics graphics;

	public Ui(GuiGraphics graphics) {
		this.graphics = graphics;
	}

	// The underlying Minecraft object, for handing back to vanilla rendering.
	public GuiGraphics raw() {
		return graphics;
	}
	*///?}

	public void text(Font font, String text, int x, int y, int color) {
		//? if >=26.1 {
		graphics.text(font, text, x, y, color);
		//?} else
		/*graphics.drawString(font, text, x, y, color);*/
	}

	public void text(Font font, String text, int x, int y, int color, boolean shadow) {
		//? if >=26.1 {
		graphics.text(font, text, x, y, color, shadow);
		//?} else
		/*graphics.drawString(font, text, x, y, color, shadow);*/
	}

	public void text(Font font, Component text, int x, int y, int color) {
		//? if >=26.1 {
		graphics.text(font, text, x, y, color);
		//?} else
		/*graphics.drawString(font, text, x, y, color);*/
	}

	public void text(Font font, Component text, int x, int y, int color, boolean shadow) {
		//? if >=26.1 {
		graphics.text(font, text, x, y, color, shadow);
		//?} else
		/*graphics.drawString(font, text, x, y, color, shadow);*/
	}

	public void text(Font font, FormattedCharSequence text, int x, int y, int color) {
		//? if >=26.1 {
		graphics.text(font, text, x, y, color);
		//?} else
		/*graphics.drawString(font, text, x, y, color);*/
	}

	public void text(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
		//? if >=26.1 {
		graphics.text(font, text, x, y, color, shadow);
		//?} else
		/*graphics.drawString(font, text, x, y, color, shadow);*/
	}

	public void centeredText(Font font, String text, int centerX, int y, int color) {
		//? if >=26.1 {
		graphics.centeredText(font, text, centerX, y, color);
		//?} else
		/*graphics.drawCenteredString(font, text, centerX, y, color);*/
	}

	public void centeredText(Font font, Component text, int centerX, int y, int color) {
		//? if >=26.1 {
		graphics.centeredText(font, text, centerX, y, color);
		//?} else
		/*graphics.drawCenteredString(font, text, centerX, y, color);*/
	}

	public void centeredText(Font font, FormattedCharSequence text, int centerX, int y, int color) {
		//? if >=26.1 {
		graphics.centeredText(font, text, centerX, y, color);
		//?} else
		/*graphics.drawCenteredString(font, text, centerX, y, color);*/
	}

	public void fill(int x0, int y0, int x1, int y1, int color) {
		graphics.fill(x0, y0, x1, y1, color);
	}

	public void horizontalLine(int x0, int x1, int y, int color) {
		//? if >=26.1 {
		graphics.horizontalLine(x0, x1, y, color);
		//?} else
		/*graphics.hLine(x0, x1, y, color);*/
	}

	public void outline(int x, int y, int width, int height, int color) {
		//? if >=26.1 {
		graphics.outline(x, y, width, height, color);
		//?} elif >=1.21.11 {
		/*graphics.renderOutline(x, y, width, height, color);
		*///?} elif >=1.21.9 {
		/*graphics.submitOutline(x, y, width, height, color);
		*///?} else
		/*graphics.renderOutline(x, y, width, height, color);*/
	}

	/** Draws a whole square texture (for example a server icon) scaled to {@code size} pixels. */
	public void texture(Identifier texture, int x, int y, int size) {
		graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0f, 0f, size, size, size, size);
	}

	public void tooltip(Font font, List<FormattedCharSequence> lines, int mouseX, int mouseY) {
		graphics.setTooltipForNextFrame(font, lines, mouseX, mouseY);
	}

	public Matrix3x2fStack pose() {
		return graphics.pose();
	}

	public int guiWidth() {
		return graphics.guiWidth();
	}

	public int guiHeight() {
		return graphics.guiHeight();
	}

	public void enableScissor(int x0, int y0, int x1, int y1) {
		graphics.enableScissor(x0, y0, x1, y1);
	}

	public void disableScissor() {
		graphics.disableScissor();
	}
}
