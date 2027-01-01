package dev.asterion.astral.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralProjection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The mod's own aura layer. Silhouettes are drawn into a mask that belongs to the mod, and a small chain of shaders
 * (shaders/post/player_aura.json) grows the light from it and lays it over the finished picture. Minecraft's glowing
 * layer has no part in it. One layer serves the bodies in the world, another your first-person arm.
 * A third kind holds spirits themselves, skin and all, and lays them over the finished world (shaders/post/figure.json).
 */
final class AuraLayer {
    private static final ResourceLocation CHAIN = AstralProjection.id("shaders/post/player_aura.json"), FIGURES = AstralProjection.id("shaders/post/figure.json");

    private final String name;
    private final float reach;
    private final boolean figures;
    /** For figures: how much of them is seen through whatever stands in front, and how much nearer that has to be. */
    private float through = 0.6F, slack = 0.005F;
    /** How strongly the light runs over the shape itself. */
    private float inner;
    private final Map<ResourceLocation, RenderType> types = new HashMap<>();
    private final Set<RenderType> own = Collections.newSetFromMap(new IdentityHashMap<>());
    private PostChain chain;
    private boolean failed;
    private int width, height;
    private final Batches batches = new Batches();
    private final Map<ResourceLocation, RenderType> eyeTypes = new HashMap<>();
    private boolean drawn;
    private int cameFrom;

    /** Light laid on a body in the same render that draws it, so both have exactly the same shape (see BodyAura). */
    static final Batches LIGHT = new Batches();

    /** Keeps every render type's geometry until it is asked for: a shared buffer would draw one as the next begins, before the bodies are there. */
    static final class Batches {
        private final Map<RenderType, MultiBufferSource.BufferSource> each = new HashMap<>();

        VertexConsumer getBuffer(RenderType type) {
            return each.computeIfAbsent(type, t -> MultiBufferSource.immediate(new ByteBufferBuilder(1 << 13))).getBuffer(type);
        }

        void endBatch() {
            for (MultiBufferSource.BufferSource b : each.values()) b.endBatch();
        }
    }

    AuraLayer(String name) {
        this(name, 30.0F);
    }

    /** reach is how far the light goes, in pixels of a 1080p screen. */
    AuraLayer(String name, float reach) {
        this(name, reach, false);
    }

    private AuraLayer(String name, float reach, boolean figures) {
        this.name = name;
        this.reach = reach;
        this.figures = figures;
    }

    /** A layer that holds spirits, instead of the light around something. */
    static AuraLayer ofFigures(String name) {
        return new AuraLayer(name, 0.0F, true);
    }

    /**
     * A layer that holds the light of eyes: whatever is in front hides it altogether. A shader pack draws some bodies
     * late, so only the finished world tells what is in front; glass and water count as well, or heads would not.
     */
    static AuraLayer ofEyes(String name) {
        AuraLayer made = new AuraLayer(name, 0.0F, true);
        made.through = 0.0F;
        made.slack = 0.002F;
        return made;
    }

    /** A layer for your own arm: the light also runs over it, not only around it. */
    static AuraLayer ofArm(String name, float reach) {
        AuraLayer made = new AuraLayer(name, reach);
        made.inner = 1.0F;
        return made;
    }

    /** Ready to take silhouettes this frame; the first call of a frame wipes the mask. */
    boolean begin() {
        if (failed || (figures ? AstralRenderTypes.figureShader : AstralRenderTypes.silhouetteShader) == null) return false;
        if (drawn) return true;
        if (!ensureChain()) return false;
        RenderTarget mask = chain.getTempTarget("mask");
        if (mask == null) return false;
        bind();
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(true, true, true, true);
        mask.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        mask.clear(Minecraft.ON_OSX);
        unbind();
        drawn = true;
        return true;
    }

    /** Something has been marked since the last {@link #draw}. */
    boolean pending() {
        return drawn;
    }

    /**
     * Takes geometry of any layout that has a texture, and marks its shape in a colour: strength is how brightly light
     * shines around it, steep how far the shape itself takes on the astral look.
     */
    VertexConsumer mark(ResourceLocation texture, int rgb, float strength, float steep) {
        return mark(type(texture), rgb, strength, steep);
    }

    VertexConsumer mark(RenderType own, int rgb, float strength, float steep) {
        int shine = Math.max(1, Math.min(15, Math.round(strength * 15.0F))), in = Math.max(0, Math.min(15, Math.round(steep * 15.0F)));
        return new SilhouetteConsumer(batches.getBuffer(own), (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF,
                shine << 4 | in);
    }

    /** For a layer of figures: takes a body's geometry in the entity layout. The colour is the light it gives off, a how much it hides. */
    VertexConsumer paint(ResourceLocation texture, float r, float g, float b, float a) {
        return new TintedConsumer(batches.getBuffer(type(texture)), Math.min(1.0F, r), Math.min(1.0F, g), Math.min(1.0F, b), a);
    }

    /** For a layer of eyes: takes the face of a head, to be lit by the map of its skin's eyes. */
    VertexConsumer eyes(ResourceLocation map) {
        return batches.getBuffer(eyeTypes.computeIfAbsent(map, t -> AstralRenderTypes.eyeLight(t, this::bind, this::unbind)));
    }

    RenderType type(ResourceLocation texture) {
        return types.computeIfAbsent(texture, t -> {
            RenderType made = figures ? AstralRenderTypes.figure(t, this::bind, this::unbind) : AstralRenderTypes.silhouette(name, t, this::bind, this::unbind);
            own.add(made);
            return made;
        });
    }

    /** Whether a render type is one of this layer's own. */
    boolean owns(RenderType type) {
        return own.contains(type);
    }

    /** Draws what is still waiting; to be called while the matrices it was drawn under are in place. */
    void flush() {
        if (drawn) batches.endBatch();
    }

    /** Forgets this frame's silhouettes. */
    void drop() {
        flush();
        drawn = false;
    }

    /** Grows the light from the mask and lays it over the picture. edges is how brightly the details on a steeped body are traced. */
    void draw(float pt, float strength, float hue, float edges) {
        if (!drawn) return;
        drop();
        Minecraft mc = Minecraft.getInstance();
        List<?> passes = AstralFx.passes(chain);
        RenderTarget main = mc.getMainRenderTarget(), glow = chain.getTempTarget("glow");
        if (passes == null || glow == null || mc.level == null) return;
        float time = ((mc.level.getGameTime() % 24000L) + pt) / 20.0F;
        for (Object o : passes) {
            if (!(o instanceof PostPass pass)) continue;
            EffectInstance fx = pass.getEffect();
            fx.safeGetUniform("AuraTime").set(time);
            fx.safeGetUniform("Strength").set(strength);
            fx.safeGetUniform("Hue").set(hue);
            fx.safeGetUniform("Edges").set(edges);
            fx.safeGetUniform("Reach").set(reach);
            fx.safeGetUniform("Inner").set(inner);
            fx.safeGetUniform("Through").set(through);
            fx.safeGetUniform("Slack").set(slack);
            fx.safeGetUniform("Hand").set(RiftView.active() ? 0.0F : 1.0F);
        }
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        chain.process(pt);
        main.bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(figures ? GlStateManager.SourceFactor.ONE : GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        glow.blitToScreen(main.width, main.height, false);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.restoreProjectionMatrix();
        RenderSystem.enableDepthTest();
        main.bindWrite(true);
    }

    /** A shader pack may be drawing into targets of its own in the middle of the world: go back to where it was after. */
    private void bind() {
        RenderTarget mask = chain == null ? null : chain.getTempTarget("mask");
        cameFrom = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (mask != null) mask.bindWrite(false);
        RenderSystem.setShaderTexture(1, Minecraft.getInstance().getMainRenderTarget().getDepthTextureId());
    }

    private void unbind() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        main.bindWrite(false);
        if (cameFrom != main.frameBufferId) GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, cameFrom);
    }

    private boolean ensureChain() {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (chain != null && main.width == width && main.height == height) return true;
        int from = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            if (chain == null) {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, figures ? FIGURES : CHAIN);
            }
            chain.resize(main.width, main.height);
            width = main.width;
            height = main.height;
            return true;
        } catch (Exception ex) {
            failed = true;
            chain = null;
            AstralProjection.LOG.warn("The astral {} shader could not be loaded; the {} will do without it", figures ? "figure" : "aura", name, ex);
            return false;
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, from);
        }
    }
}
