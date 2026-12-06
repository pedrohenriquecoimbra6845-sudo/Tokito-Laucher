// Nucleo - a small mod of the Plag Launcher project (GPL-3.0, see the LICENSE file of the repository).
package com.plag.nucleo.fabric;

import com.plag.nucleo.NucleoPainter;
import com.plag.nucleo.NucleoPanel;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.TitleScreen;

/** Draws the Nucleo panel on the title screen (Minecraft 26.2, Fabric). */
public final class NucleoClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof TitleScreen) {
				ScreenEvents.afterExtract(screen).register((current, graphics, mouseX, mouseY, tickProgress) ->
						NucleoPanel.safeDraw(new Painter(graphics, Minecraft.getInstance().font)));
			}
		});
	}

	/** The five small things the panel needs from the game. */
	private static final class Painter implements NucleoPainter {
		private final GuiGraphicsExtractor graphics;
		private final Font font;

		Painter(GuiGraphicsExtractor graphics, Font font) {
			this.graphics = graphics;
			this.font = font;
		}

		@Override
		public void rect(int x1, int y1, int x2, int y2, int argb) {
			graphics.fill(x1, y1, x2, y2, argb);
		}

		@Override
		public void text(String text, int x, int y, int argb) {
			graphics.text(font, text, x, y, argb);
		}

		@Override
		public int textWidth(String text) {
			return font.width(text);
		}

		@Override
		public int width() {
			return graphics.guiWidth();
		}

		@Override
		public int height() {
			return graphics.guiHeight();
		}
	}
}
