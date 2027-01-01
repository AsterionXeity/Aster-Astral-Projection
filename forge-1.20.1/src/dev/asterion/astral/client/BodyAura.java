package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import dev.asterion.astral.AstralRegistry;
import java.lang.reflect.Method;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * The light around bodies in the world: anyone wielding a power, and whatever aura sight or ESP picks out. While such an
 * entity is drawn, everything solid and textured it draws is marked in the mod's own {@link AuraLayer} as well; once
 * the world is finished the light is laid over it, and whoever wields a power is steeped in the astral look. Nothing is
 * drawn a second time over the body: two renders of one body never quite agree, and flicker where they cross.
 */
public final class BodyAura {
    private static final AuraLayer LAYER = new AuraLayer("bodies"), SPIRITS = AuraLayer.ofFigures("spirits"), EYES = AuraLayer.ofEyes("eyes");
    private static Tap tap;
    private static Method irisInUse, irisShadows;
    private static Object iris;
    private static boolean irisLooked;

    /** Passes everything on, marking each textured part on its way. */
    private record Tap(MultiBufferSource src, int rgb, float strength, float steep, float cast) implements MultiBufferSource {
        @Override
        public VertexConsumer getBuffer(RenderType type) {
            if (LAYER.owns(type)) return LAYER.mark(type, rgb, strength, 0.0F); // an unseen body: only its light
            VertexConsumer main = src.getBuffer(type);
            ResourceLocation tex = AuraOutline.textureOf(type);
            if (tex == null) return main;
            VertexConsumer both = strength <= 0.01F ? main : VertexMultiConsumer.create(LAYER.mark(tex, rgb, strength, steep), main);
            if (cast <= 0.01F || type.format() != DefaultVertexFormat.NEW_ENTITY || HandAura.drawingHeldItem()) return both;
            return VertexMultiConsumer.create(light(tex, CAST_R * cast, CAST_G * cast, CAST_B * cast), both);
        }
    }

    /** The light that fills a body casting a teleport. */
    static final float CAST_R = 0.62F, CAST_G = 0.9F, CAST_B = 1.0F;
    /** An entity of the world is being drawn (not one in a menu, nor for a shader pack's shadows). */
    private static boolean inWorld, inShadow;

    /** Additive light for one texture of a body, to be fed the very vertices the body is drawn from. */
    static VertexConsumer light(ResourceLocation texture, float r, float g, float b) {
        return new TintedConsumer(AuraLayer.LIGHT.getBuffer(RenderType.eyes(texture)), Math.min(1.0F, r), Math.min(1.0F, g), Math.min(1.0F, b), 1.0F);
    }

    /**
     * A see-through body in the world: r, g, b tint its skin, a is how solid it is, and light is added on top. It goes to
     * a picture of its own that is laid over the finished world: drawn among the entities it would keep ice and water
     * from being drawn behind it, and a shader pack would shade it away. Null where that cannot be.
     */
    static VertexConsumer figure(ResourceLocation texture, float r, float g, float b, float a, float lightR, float lightG, float lightB) {
        if (!inWorld || inShadow || !SPIRITS.begin()) return null;
        VertexConsumer body = SPIRITS.paint(texture, r * a + lightR, g * a + lightG, b * a + lightB, a);
        if (tap == null || tap.strength <= 0.01F) return body;
        return VertexMultiConsumer.create(LAYER.mark(texture, tap.rgb, tap.strength, tap.steep), body);
    }

    /**
     * Light in someone's eyes, laid over the finished world as a spirit is, so a shader pack cannot shade it away.
     * Null where that cannot be (in a menu, say).
     */
    static VertexConsumer eyes(ResourceLocation map) {
        return !inWorld || inShadow || AstralRenderTypes.eyeShader == null || !EYES.begin() ? null : EYES.eyes(map);
    }

    /** No light is laid on what a shader pack draws for its shadows. */
    static boolean lights() {
        return !inShadow;
    }

    /** After a body with its own light on it: in the world the light waits for the entities, anywhere else it is due now. */
    static void settle(MultiBufferSource src) {
        if (inWorld) return;
        if (src instanceof MultiBufferSource.BufferSource b) b.endBatch();
        AuraLayer.LIGHT.endBatch();
    }

    /** Around an entity's render in the world: what it should draw into. */
    public static MultiBufferSource begin(Entity e, float pt, MultiBufferSource src) {
        tap = null;
        inWorld = true;
        inShadow = ask(false);
        float k = ClientAstral.auraStrength(e, pt), cast = ClientCast.bodyLight(e, pt);
        if (k <= 0.01F && cast <= 0.01F || inShadow) return src; // (nothing to mark in a shader pack's shadow pass)
        if (!LAYER.begin()) k = 0.0F;
        int c = AstralRegistry.glowColor(e);
        tap = new Tap(src, c >= 0 ? c : AstralRegistry.POWER_COLOR, k, ClientCast.steeped(e, pt), cast);
        return tap;
    }

    public static void end() {
        tap = null;
        inWorld = inShadow = false;
    }

    /** An invisible body draws nothing; while it is sensed, its shape is still marked. */
    public static RenderType unseen(ResourceLocation texture) {
        return tap == null || ClientAstral.renderingGhost ? null : LAYER.type(texture);
    }

    /** Marks a loose shape (a sonic ring) for this frame, or null if the layer is not there. */
    static VertexConsumer shape(ResourceLocation texture, int rgb) {
        return LAYER.begin() ? LAYER.mark(texture, rgb, 1.0F, 0.0F) : null;
    }

    /** After the entities, under their matrices. */
    static void flush() {
        end(); // the entities are done, even if another mod cut the last one's render short
        AuraLayer.LIGHT.endBatch();
    }

    /** Once everything solid is drawn: the light on bodies and the spirits, as far as it leaves them in sight. */
    static void flushSpirits() {
        LAYER.flush();
        SPIRITS.flush();
        EYES.flush();
    }

    /** Once the world is finished. */
    static void finish(float pt) {
        tap = null;
        if (ClientPocket.inside() || StarTreeScreen.showing()) {
            SPIRITS.drop();
            EYES.drop();
            LAYER.drop();
            return;
        }
        SPIRITS.draw(pt, 1.0F, 0.0F, 0.0F);
        EYES.draw(pt, 1.0F, 0.0F, 0.0F);
        LAYER.draw(pt, 1.0F, HandAura.hue(pt), 0.3F);
    }

    // ------------------------------------------------------------------ shader packs

    /** A shader pack is drawing the world its own way. */
    static boolean shaderPack() {
        return ask(true);
    }

    /** Asks Iris (or Oculus), if there is one: is a pack in use, or else is the world being drawn for its shadows right now? */
    private static boolean ask(boolean inUse) {
        try {
            if (!irisLooked) {
                irisLooked = true;
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisInUse = api.getMethod("isShaderPackInUse");
                irisShadows = api.getMethod("isRenderingShadowPass");
                iris = api.getMethod("getInstance").invoke(null);
            }
            return iris != null && (Boolean) (inUse ? irisInUse : irisShadows).invoke(iris);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            iris = null;
            return false;
        }
    }

    /** True while a shader pack draws the hands for the second time, for what is see-through of them. */
    static boolean seeThroughHands() {
        if (!shaderPack()) return false;
        try {
            if (!handsLooked) {
                handsLooked = true;
                Class<?> c;
                try {
                    c = Class.forName("net.irisshaders.iris.pathways.HandRenderer");
                } catch (ClassNotFoundException older) {
                    c = Class.forName("net.coderbot.iris.pipeline.HandRenderer");
                }
                handsActive = c.getMethod("isActive");
                handsSolid = c.getMethod("isRenderingSolid");
                hands = c.getField("INSTANCE").get(null);
            }
            return hands != null && (Boolean) handsActive.invoke(hands) && !(Boolean) handsSolid.invoke(hands);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            hands = null;
            return false;
        }
    }

    private static Object hands;
    private static java.lang.reflect.Method handsActive, handsSolid;
    private static boolean handsLooked;

    private BodyAura() {}
}
