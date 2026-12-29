package dev.asterion.astral.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralProjection;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import dev.asterion.astral.Telekinesis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Tether bar, plane indicator, meditation ring, and a plain vignette when the screen effect is off. */
public final class AstralHud {
    private static final ResourceLocation VIGNETTE = AstralProjection.id("textures/gui/astral_vignette.png");

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer pl = mc.player;
        if (pl == null || mc.options.hideGui) return;
        float pt = delta.getGameTimeDeltaPartialTick(false);
        int w = g.guiWidth(), h = g.guiHeight();
        float time = pl.tickCount + pt;
        ClientAstral.Info me = ClientAstral.localInfo();
        float strain = ClientAstral.strain(pl, me, pt);
        boolean shader = AstralFx.shaderRunning();

        float solid = SolidView.amount(pt);
        if (solid > 0.01F) {
            // inside rock: the stone itself, dim, across the view
            TextureAtlasSprite sprite = mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(SolidView.inside());
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            g.blit(0, 0, 0, w, h, sprite, 0.16F, 0.13F, 0.22F, 0.55F * solid);
            RenderSystem.disableBlend();
        }

        if (!shader) {
            float vig = me != null ? 0.55F + 0.08F * Mth.sin(time * 0.08F) + 0.35F * strain : ClientAstral.chargeProgress(pt) * 0.5F;
            if (vig > 0.01F) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                g.setColor(0.10F * (1.0F - strain), 0.05F * (1.0F - strain), 0.22F * (1.0F - strain), Math.min(1.0F, vig));
                g.blit(VIGNETTE, 0, 0, 0, 0, w, h, w, h);
                g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
                RenderSystem.disableBlend();
            }
            // the cord giving out: the whole view fades to black
            if (me != null && strain > 0.01F) g.fill(0, 0, w, h, (int) (strain * strain * 235) << 24);
            float danger = me != null ? AstralFx.danger(pt) : 0.0F;
            float bodyDanger = me != null ? AstralFx.bodyDanger(pt) : 0.0F;
            float beat = (float) Math.pow(Math.max(0.0F, Mth.sin(time * 0.26F)), 16.0);
            float red = danger * (0.45F + 0.15F * Mth.sin(time * 0.4F)) + bodyDanger * beat * 0.6F;
            if (red > 0.01F) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                g.setColor(0.85F, 0.08F, 0.18F, Math.min(1.0F, red));
                g.blit(VIGNETTE, 0, 0, 0, 0, w, h, w, h);
                g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
                RenderSystem.disableBlend();
            }
            float flash = AstralFx.flash();
            if (flash > 0.01F) g.fill(0, 0, w, h, ((int) (flash * flash * 140) << 24) | 0xD8CCFF);
        }

        ClientTeleport.renderHud(g, pt);
        ClientAstral.Info guest = ClientAstral.localGuest();
        if (me != null) drawTether(g, mc, pl, me, w, h, strain, time, pt);
        else if (guest != null) drawTether(g, mc, pl, guest, w, h, ClientAstral.strain(pl, guest, pt), time, pt);
        else {
            float charge = ClientAstral.chargeProgress(pt);
            if (charge > 0) drawCharge(g, mc.font, w, h, charge, time);
            else {
                float quick = ClientAstral.reentryLeft(pt);
                if (quick > 0) drawRing(g, w / 2, h / 2, 12, quick, 0xFFB9A6FF, (int) (quick * 160) << 24 | 0xFFFFFF, time);
            }
        }
        drawFocus(g, mc, w, h, time, pt);
    }

    /** Focus: a slim bar beside the crosshair while it is spent or a power is up, with the orbit count and the charge ring. */
    private static void drawFocus(GuiGraphics g, Minecraft mc, int w, int h, float time, float pt) {
        float charge = ClientTelekinesis.chargeProgress(pt);
        if (charge > 0) drawRing(g, w / 2, h / 2, 16, charge, 0xFF8EE7FF, 0x40FFFFFF, time);
        if (!ClientTelekinesis.showFocus()) return;
        float f = Mth.clamp(ClientTelekinesis.focus() / ClientTelekinesis.cap(), 0.0F, 1.0F);
        int x = w / 2 + 11, len = 20, top = h / 2 - len / 2;
        g.fill(x - 1, top - 1, x + 2, top + len + 1, 0x80120A26);
        int fill = Math.round(len * f);
        int col = f < 0.2F ? lerpColor(0xFFFF8FAF, 0xFFFFD0DA, 0.5F + 0.5F * Mth.sin(time * 0.6F)) : lerpColor(0xFF8EE7FF, 0xFFB9A6FF, 1.0F - f);
        g.fill(x, top + len - fill, x + 1, top + len, col);
        if (ClientTelekinesis.active()) {
            // the power's name, small, under the bar: Astrakinesis while projecting, Telekinesis in the body
            g.pose().pushPose();
            g.pose().translate(x - 3, top + len + 4, 0);
            g.pose().scale(0.5F, 0.5F, 1.0F);
            g.drawString(mc.font, Telekinesis.powerName(ClientAstral.isLocalIntangible()), 0, 0, 0xC0D9CCFF, true);
            g.pose().popPose();
        }
        // the skill level, tiny, over the bar
        g.pose().pushPose();
        g.pose().translate(x - 3, top - 7, 0);
        g.pose().scale(0.5F, 0.5F, 1.0F);
        g.drawString(mc.font, Component.translatable("hud.asterian_astral.level_short", ClientTelekinesis.level()), 0, 0, 0xB0D9CCFF, true);
        g.pose().popPose();
        if (ClientTelekinesis.meditating()) drawMeditation(g, mc.font, w, h, time);
        int n = ClientTelekinesis.blocks();
        if (n > 0) {
            g.pose().pushPose();
            g.pose().translate(x + 4, top + len - 6, 0);
            g.pose().scale(0.75F, 0.75F, 1.0F);
            g.drawString(mc.font, String.valueOf(n), 0, 0, 0xFFD9CCFF, true);
            g.pose().popPose();
        }
    }

    /** Under the crosshair while meditating: the focus gathering in, and the skill level with how far into it you are. */
    private static void drawMeditation(GuiGraphics g, Font font, int w, int h, float time) {
        int cx = w / 2, y = h / 2 + 22;
        float breath = 0.5F + 0.5F * Mth.sin(time * 0.08F);
        Component line = Component.translatable("hud.asterian_astral.meditation", Math.round(ClientTelekinesis.focus()), Math.round(ClientTelekinesis.cap()));
        g.drawString(font, line, cx - font.width(line) / 2, y, lerpColor(0xFFB9A6FF, 0xFFEDE6FF, breath), true);
        int bw = 80, bx = cx - bw / 2, by = y + 13;
        g.fill(bx - 1, by - 1, bx + bw + 1, by + 2, 0x90120A26);
        int fill = Math.round(bw * ClientTelekinesis.progress());
        for (int x = 0; x < fill; x += 2) {
            int c = lerpColor(0xFF9D8CFF, 0xFF8EE7FF, x / (float) bw);
            g.fill(bx + x, by, bx + Math.min(x + 2, fill), by + 1, lerpColor(c, 0xFFFFFFFF, breath * 0.2F));
        }
        Component lvl = Component.translatable("hud.asterian_astral.skill", ClientTelekinesis.level());
        g.pose().pushPose();
        g.pose().translate(cx - font.width(lvl) * 0.375F, by + 4, 0);
        g.pose().scale(0.75F, 0.75F, 1.0F);
        g.drawString(font, lvl, 0, 0, 0xC0D9CCFF, true);
        g.pose().popPose();
    }

    private static void drawRing(GuiGraphics g, int cx, int cy, int radius, float frac, int lit, int dim, float time) {
        int dots = 24, on = (int) (frac * dots);
        for (int k = 0; k < dots; k++) {
            double ang = -Math.PI / 2 + k * (Math.PI * 2 / dots);
            int x = cx + (int) Math.round(Math.cos(ang) * radius), y = cy + (int) Math.round(Math.sin(ang) * radius);
            int c = k < on ? lerpColor(lit, 0xFFFFFFFF, 0.25F + 0.25F * Mth.sin(time * 0.3F + k)) : dim;
            g.fill(x - 1, y - 1, x + 1, y + 1, c);
        }
    }

    private static void drawTether(GuiGraphics g, Minecraft mc, LocalPlayer pl, ClientAstral.Info me, int w, int h, float strain, float time, float pt) {
        Font font = mc.font;
        boolean low = me.physical || !AstralConfig.HIDE_HOTBAR.get();
        int bw = 120, bx = (w - bw) / 2, by = low ? h - 58 : h - 12;
        double dist = pl.getPosition(pt).distanceTo(me.body);
        float frac = 1.0F;
        long remaining = -1;
        if (me.duration > 0) {
            remaining = Math.max(0, me.start + me.duration - pl.level().getGameTime());
            frac = remaining / (float) me.duration;
        }

        g.fill(bx - 1, by - 1, bx + bw + 1, by + 3, 0x90120A26);
        int fill = Math.round(bw * frac);
        for (int x = 0; x < fill; x += 2) {
            float t = x / (float) bw;
            float shimmer = 0.5F + 0.5F * Mth.sin(time * 0.15F - t * 9.0F);
            int c = lerpColor(0xFF9D8CFF, 0xFF8EE7FF, t);
            c = lerpColor(c, 0xFFFFFFFF, shimmer * 0.25F);
            if (strain > 0) c = lerpColor(c, 0xFFFF8FAF, strain * (0.6F + 0.4F * Mth.sin(time * 0.5F)));
            g.fill(bx + x, by, bx + Math.min(x + 2, fill), by + 2, c);
        }
        // tick marking how far the cord reaches
        if (me.range > 0) {
            int reach = Math.round(bw * (float) Mth.clamp(dist / me.range, 0.0, 1.0));
            g.fill(bx + reach - 1, by - 2, bx + reach + 1, by + 4, strain > 0 ? 0xFFFFB3C8 : 0xFFEDE6FF);
        }

        String timeText = remaining < 0 ? "\u221e" : formatTime(remaining);
        Component line = Component.translatable("hud.asterian_astral.tether", Math.round(dist), me.range > 0 ? (Object) Math.round(me.range) : "\u221e", timeText);
        int color = strain > 0.01F ? lerpColor(0xFFD9CCFF, 0xFFFFA3BD, strain) : 0xFFD9CCFF;
        g.drawString(font, line, (w - font.width(line)) / 2, by - 11, color, true);

        if (me.host != null) {
            var host = ClientAstral.hostOf(pl);
            Component in = Component.translatable("hud.asterian_astral.possessing", host == null ? "?" : host.getProfile().getName());
            g.drawString(font, in, (w - font.width(in)) / 2, by - 21, 0xFFFFB8E0, true);
            return;
        }
        Component plane = Component.translatable(me.physical ? "hud.asterian_astral.plane.physical" : me.etheric ? "hud.asterian_astral.plane.etheric" : "hud.asterian_astral.plane.astral");
        g.drawString(font, plane, (w - font.width(plane)) / 2, by - 21, me.physical ? 0xFFFFD39A : me.etheric ? 0xFFE0B8FF : 0xFFB8C8FF, true);
    }

    private static void drawCharge(GuiGraphics g, Font font, int w, int h, float charge, float time) {
        int cx = w / 2, cy = h / 2;
        int dots = 24, lit = (int) (charge * dots);
        for (int k = 0; k < dots; k++) {
            double ang = -Math.PI / 2 + k * (Math.PI * 2 / dots);
            int x = cx + (int) Math.round(Math.cos(ang) * 12), y = cy + (int) Math.round(Math.sin(ang) * 12);
            int c = k < lit ? lerpColor(0xFFB9A6FF, 0xFFFFFFFF, 0.5F + 0.5F * Mth.sin(time * 0.3F + k)) : 0x40FFFFFF;
            g.fill(x - 1, y - 1, x + 1, y + 1, c);
        }
        Component text = Component.translatable("hud.asterian_astral.meditating");
        int alpha = (int) (Mth.clamp(charge * 2.0F, 0.0F, 1.0F) * 255) << 24;
        if ((alpha >>> 24) > 8) g.drawString(font, text, cx - font.width(text) / 2, cy + 20, alpha | 0xD9CCFF, true);
    }

    private static String formatTime(long ticks) {
        long s = (ticks + 19) / 20;
        return String.format("%d:%02d", s / 60, s % 60);
    }

    static int lerpColor(int a, int b, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int aa = a >>> 24, ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int ba = b >>> 24, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16 | (int) (ag + (bg - ag) * t) << 8 | (int) (ab + (bb - ab) * t);
    }

    private AstralHud() {}
}
