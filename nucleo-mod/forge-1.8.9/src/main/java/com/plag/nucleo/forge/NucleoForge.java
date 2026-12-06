// Nucleo - a small mod of the Plag Launcher project (GPL-3.0, see the LICENSE file of the repository).
package com.plag.nucleo.forge;

import com.plag.nucleo.NucleoPainter;
import com.plag.nucleo.NucleoPanel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Draws the Nucleo panel on the title screen (Minecraft 1.8.9, Forge). */
@Mod(modid = "plagnucleo", name = "Nucleo (Plag Launcher)", version = "0.1.0", clientSideOnly = true,
        acceptedMinecraftVersions = "[1.8.9]")
public class NucleoForge {
    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onDrawScreen(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (event.gui instanceof GuiMainMenu) {
            NucleoPanel.safeDraw(new Painter(event.gui.width, event.gui.height));
        }
    }

    /** The five small things the panel needs from the game. */
    private static final class Painter implements NucleoPainter {
        private final int width;
        private final int height;
        private final FontRenderer font = Minecraft.getMinecraft().fontRendererObj;

        Painter(int width, int height) {
            this.width = width;
            this.height = height;
        }

        @Override
        public void rect(int x1, int y1, int x2, int y2, int argb) {
            Gui.drawRect(x1, y1, x2, y2, argb);
        }

        @Override
        public void text(String text, int x, int y, int argb) {
            font.drawStringWithShadow(text, x, y, argb);
        }

        @Override
        public int textWidth(String text) {
            return font.getStringWidth(text);
        }

        @Override
        public int width() {
            return width;
        }

        @Override
        public int height() {
            return height;
        }
    }
}
