package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Wraps a buffer source so a player renders as a spirit: anything drawn with the player's skin is redirected
 * to a render type of our choosing and tinted; everything else is dropped.
 *
 * The texture of a render type is read from its description, so skins swapped in by other mods still count.
 */
final class GhostBuffers implements MultiBufferSource {
    private enum Mode { SOLID, SPIRIT, TEXT, NO_TEXT, ITEM_WASH }

    private record Parsed(ResourceLocation texture, boolean text, boolean glint, boolean entity) {}

    private static final Map<RenderType, Parsed> PARSED = Collections.synchronizedMap(new WeakHashMap<>());

    private final MultiBufferSource src;
    private final ResourceLocation skin;
    private final Mode mode;
    private final float r, g, b, a;
    private float lightR, lightG, lightB;

    private GhostBuffers(MultiBufferSource src, ResourceLocation skin, Mode mode, float r, float g, float b, float a) {
        this.src = src;
        this.skin = skin;
        this.mode = mode;
        this.r = r;
        this.g = g;
        this.b = b;
        this.a = a;
    }

    /** The skin alone, tinted and solid. */
    static GhostBuffers solid(MultiBufferSource src, ResourceLocation skin, float r, float g, float b) {
        return new GhostBuffers(src, skin, Mode.SOLID, r, g, b, 1.0F);
    }

    /** The skin alone, tinted and see-through, with light laid on it in the same render, so the two can never part. Follow it with BodyAura.settle. */
    static GhostBuffers spirit(MultiBufferSource src, ResourceLocation skin, float r, float g, float b, float a, float lightR, float lightG, float lightB) {
        GhostBuffers it = new GhostBuffers(src, skin, Mode.SPIRIT, r, g, b, a);
        it.lightR = lightR;
        it.lightG = lightG;
        it.lightB = lightB;
        return it;
    }

    /** Light over a lone item, only on its solid pixels, so a flat item glows in its own shape. */
    static GhostBuffers itemWash(MultiBufferSource src, float r, float g, float b, float a) {
        return new GhostBuffers(src, null, Mode.ITEM_WASH, r, g, b, a);
    }

    static GhostBuffers textOnly(MultiBufferSource src) {
        return new GhostBuffers(src, null, Mode.TEXT, 1, 1, 1, 1);
    }

    static GhostBuffers noText(MultiBufferSource src) {
        return new GhostBuffers(src, null, Mode.NO_TEXT, 1, 1, 1, 1);
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        Parsed p = parse(type);
        if (mode == Mode.NO_TEXT) return p.text ? NoopConsumer.none() : src.getBuffer(type);
        if (p.text) return mode == Mode.TEXT ? src.getBuffer(type) : NoopConsumer.none();
        if (mode == Mode.TEXT) return NoopConsumer.none();
        // only parts drawn in the entity vertex layout can be redrawn as entity light: anything else (name tags under
        // a mod's own text type, effects) leaves out data that layout needs, which crashes the game
        if (!p.entity) return NoopConsumer.none();
        if (mode == Mode.ITEM_WASH) {
            if (p.texture == null || p.glint || AuraOutline.skips(p.texture) || HandAura.drawingHeldItem()) return NoopConsumer.none();
            return new TintedConsumer(src.getBuffer(AstralRenderTypes.cutGlow(p.texture)), r, g, b, a);
        }
        if (p.texture != null && !p.glint && isSkin(p.texture)) {
            VertexConsumer figure = mode == Mode.SPIRIT ? BodyAura.figure(p.texture, r, g, b, a, lightR, lightG, lightB) : null;
            if (figure != null) return figure;
            RenderType target = mode == Mode.SOLID ? RenderType.entityCutoutNoCull(p.texture) : RenderType.entityTranslucent(p.texture);
            VertexConsumer body = new TintedConsumer(src.getBuffer(target), r, g, b, a);
            if (mode != Mode.SPIRIT || !BodyAura.lights()) return body;
            return VertexMultiConsumer.create(BodyAura.light(p.texture, lightR, lightG, lightB), body);
        }
        return NoopConsumer.none();
    }

    private boolean isSkin(ResourceLocation tex) {
        if (tex.equals(skin)) return true;
        String path = tex.getPath();
        if (ModelCompat.isModel(path)) return true;
        return path.startsWith("skins/") || path.contains("entity/player/") || path.contains("skin");
    }

    private static Parsed parse(RenderType type) {
        Parsed p = PARSED.get(type);
        if (p != null) return p;
        String s = type.toString();
        ResourceLocation tex = null;
        // the texture shard prints as texture[Optional[namespace:path](blur=..., mipmap=...)]
        int i = s.indexOf("texture[Optional[");
        if (i >= 0) {
            int start = i + "texture[Optional[".length();
            int end = s.indexOf(']', start);
            if (end > start) tex = ResourceLocation.tryParse(s.substring(start, end));
        }
        p = new Parsed(tex, s.startsWith("RenderType[text"), s.contains("glint"), type.format() == DefaultVertexFormat.NEW_ENTITY && type.mode() == VertexFormat.Mode.QUADS);
        PARSED.put(type, p);
        return p;
    }
}
