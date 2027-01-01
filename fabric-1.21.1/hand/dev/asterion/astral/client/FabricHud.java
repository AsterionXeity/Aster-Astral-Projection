package dev.asterion.astral.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

/** What the mod draws on the screen, called from mixin.client.GuiMixin. */
public final class FabricHud {
    public static void overlay(GuiGraphics g, DeltaTracker pt) {
        AstralHud.render(g, pt);
    }

    public static void tooltip(GuiGraphics g) {
        ClientPocket.renderHud(g);
    }

    private FabricHud() {}
}
