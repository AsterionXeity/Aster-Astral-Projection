package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Your own arm, in first person, while you wield a power: the astral look and the light that others see on your body.
 * While the hand is drawn its shape is marked in a layer of its own; then the arm is recoloured and the light grown
 * around it. A shader pack draws the hand early, in the middle of its world, so there the light waits until the pack
 * has finished the picture. Not while projecting, where the whole view is already astral.
 */
public final class HandAura {
    private static final AuraLayer LAYER = new AuraLayer("first-person hand");
    /** What you hold wears only a thin edge of the light: a layer of its own, whose light does not reach far. */
    private static final AuraLayer ITEM = new AuraLayer("first-person item", 10.0F);
    private static boolean active, itemActive;
    private static float strength, strengthO;
    /** How deep inside a held item's render we are: it is never recoloured, there is only light around it. */
    private static int heldItem;

    // ------------------------------------------------------------------ ticking

    static void tick(Minecraft mc) {
        strengthO = strength;
        strength = wanted(mc) ? Math.min(1.0F, strength + 0.2F) : Math.max(0.0F, strength - 0.15F);
    }

    private static boolean wanted(Minecraft mc) {
        if (mc.player == null || !AstralConfig.SCREEN_EFFECTS.get()) return false;
        if (ClientAstral.localInfo() != null || ClientPocket.inside()) return false;
        return EyeGlow.wields(mc.player);
    }

    static void reset() {
        strength = strengthO = 0.0F;
    }

    // ------------------------------------------------------------------ the hand render

    /** Before the hands are drawn (a shader pack does so twice: solid things, then see-through ones). */
    public static void begin(float pt) {
        active = Mth.lerp(pt, strengthO, strength) > 0.003F && LAYER.begin();
        itemActive = active && ITEM.begin();
    }

    /** Around every held item's render, first person and third (ItemInHandRenderer.renderItem). */
    public static void heldItemBegin() {
        heldItem++;
    }

    public static void heldItemEnd() {
        if (heldItem > 0) heldItem--;
    }

    /** True while a held item is being drawn. */
    static boolean drawingHeldItem() {
        return heldItem > 0;
    }

    /** Each arm draws through this: everything solid and textured of it is marked too. */
    public static MultiBufferSource wrap(MultiBufferSource src) {
        if (!active) return src;
        return type -> {
            VertexConsumer main = src.getBuffer(type);
            ResourceLocation tex = textureOf(type);
            if (heldItem > 0) { // the item in your hand keeps its own look, inside the light's edge
                return tex == null || !itemActive ? main : VertexMultiConsumer.create(ITEM.mark(tex, AstralRegistry.POWER_COLOR, 1.0F, 0.0F), main);
            }
            return tex == null ? main : VertexMultiConsumer.create(LAYER.mark(tex, AstralRegistry.POWER_COLOR, 1.0F, 1.0F), main);
        };
    }

    /** After the hands are drawn. */
    public static void end(MultiBufferSource.BufferSource hands, float pt) {
        heldItem = 0;
        if (!active) return;
        active = itemActive = false;
        boolean pack = BodyAura.shaderPack();
        if (!pack) hands.endBatch(); // so what is held in front of the arm is there to hide it
        ITEM.flush();
        LAYER.flush(); // while the hand's own matrices are in place
        if (pack) return; // finish() lays it over the pack's finished picture
        draw(pt);
    }

    /** Once the world is finished: the light of a hand that a shader pack drew along the way. */
    static void finish(float pt) {
        if (LAYER.pending() || ITEM.pending()) draw(pt);
    }

    private static void draw(float pt) {
        float k = Mth.lerp(pt, strengthO, strength);
        LAYER.draw(pt, k, hue(pt), 0.6F);
        ITEM.draw(pt, k, hue(pt), 0.0F);
    }

    /** The astral look drifts slowly between blue (0) and violet (1), on bodies and on your own arm alike. */
    static float hue(float pt) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? 0.5F : 0.5F + 0.5F * Mth.sin((mc.player.tickCount + pt) * 0.06F);
    }

    private static ResourceLocation textureOf(RenderType type) {
        if (type.format() != DefaultVertexFormat.NEW_ENTITY || type.mode() != VertexFormat.Mode.QUADS) return null;
        return AuraOutline.textureOf(type);
    }

    private HandAura() {}
}
