package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;

/** Extends RenderType only to reach its protected state shards. */
final class AstralRenderTypes extends RenderType {
    /** Additive, double-sided, no depth writes: a glowing ribbon. */
    static final RenderType CORD = create("asterian_astral_cord", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, true,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /** The cast_thread core shader (loaded by the client setup), or null if it could not be. */
    static ShaderInstance threadShader;
    /** The silhouette core shader, or null if it could not be loaded (there is no light around bodies then). */
    static ShaderInstance silhouetteShader;
    /** The pocket_sky core shader, or null if it could not be loaded (the plain backdrop is used then). */
    static ShaderInstance pocketSkyShader;
    static ShaderInstance pocketWallShader;
    /** The soft_glow core shader: like the game's textured one, which cuts faint edges off into hard discs. */
    static ShaderInstance softGlowShader;
    /** The rift_view core shader, or null if it could not be loaded (rifts show only deep space then). */
    static ShaderInstance riftViewShader;
    /** The picture of the far side that the next window shows. */
    static int riftPicture;
    private static final EmptyTextureStateShard RIFT_PICTURE = new EmptyTextureStateShard(
            () -> com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, riftPicture), () -> {});

    /** A rift's opening onto its far side, in the world. */
    static final RenderType RIFT_WINDOW = create("asterian_astral_rift_window", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 4096, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> riftViewShader))
                    .setTextureState(RIFT_PICTURE)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /** The same laid over the finished world, with a shader pack. */
    static final RenderType RIFT_WINDOW_OVER = create("asterian_astral_rift_window_over", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 4096, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> riftViewShader))
                    .setTextureState(RIFT_PICTURE)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));



    /** A body's or arm's shape, cut from its texture, written to an {@link AuraLayer}'s mask (bound and left by the given steps). */
    static RenderType silhouette(String layer, ResourceLocation texture, Runnable bind, Runnable unbind) {
        return create("asterian_astral_silhouette", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> silhouetteShader))
                        .setTextureState(new TextureStateShard(texture, false, false))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setDepthTestState(LEQUAL_DEPTH_TEST) // against the other shapes in the mask, not the world
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .setCullState(NO_CULL)
                        .setOutputState(new OutputStateShard("asterian_astral_mask_" + layer, bind, unbind))
                        .createCompositeState(false));
    }

    /** The figure core shader, or null if it could not be loaded (spirits are then drawn among the world's entities). */
    static ShaderInstance figureShader;

    /** The eye_light core shader, or null if it could not be loaded (eyes are lit by plain squares then). */
    static ShaderInstance eyeShader;
    /** What is drawn covers by its alpha, and its colour is already multiplied by that. */
    private static final TransparencyStateShard READY = new TransparencyStateShard("asterian_astral_ready", () -> {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }, () -> {
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
    });

    /** Light in the eyes, by the map of one skin's eyes, written to the picture of an {@link AuraLayer} for eyes. */
    static RenderType eyeLight(ResourceLocation eyes, Runnable bind, Runnable unbind) {
        return create("asterian_astral_eye_light", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> eyeShader))
                        .setTextureState(new TextureStateShard(eyes, false, false))
                        .setTransparencyState(READY)
                        .setDepthTestState(LEQUAL_DEPTH_TEST) // against other eyes; the shader minds the world
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .setCullState(NO_CULL)
                        .setOutputState(new OutputStateShard("asterian_astral_eye_target", bind, unbind))
                        .createCompositeState(false));
    }

    /** A spirit's skin, written to the picture of an {@link AuraLayer} that holds spirits. */
    static RenderType figure(ResourceLocation texture, Runnable bind, Runnable unbind) {
        return create("asterian_astral_figure", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> figureShader))
                        .setTextureState(new TextureStateShard(texture, false, false))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setDepthTestState(LEQUAL_DEPTH_TEST) // against its own limbs and other spirits; the shader minds the world
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .setCullState(NO_CULL)
                        .setOutputState(new OutputStateShard("asterian_astral_figure_target", bind, unbind))
                        .createCompositeState(false));
    }

    /** Additive, double-sided, no depth writes, through the cast_thread shader: threads spun from specks of light. */
    static final RenderType THREAD = create("asterian_astral_thread", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 8192, false, true,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> threadShader))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /** The same threads, seen through walls like the outlines they lead to (ESP). */
    static final RenderType THREAD_THROUGH = create("asterian_astral_thread_through", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 8192, false, true,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> threadShader))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /** Ordinary see-through blending, double-sided, no depth writes: dark smoke and ink, which added light cannot draw. */
    static final RenderType INK = create("asterian_astral_ink", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, true,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /** A black hole's horizon: solid black, hiding what is behind it. */
    static final RenderType HORIZON = create("asterian_astral_horizon", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /**
     * Passes the depth test whatever is there, and still writes depth (which the game's own "no depth test" does not):
     * a shader pack can leave the world's depth behind, and the realm has to cover that world all the same.
     */
    private static final TexturingStateShard OVER_ALL = new TexturingStateShard("asterian_astral_over_all", () -> {
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_ALWAYS);
        com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
    }, () -> com.mojang.blaze3d.systems.RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL));

    /** The pocket realm's backdrop: drawn on a cleared depth buffer, so it covers the world and sets the depth for the realm. */
    static final RenderType BACKDROP = create("asterian_astral_backdrop", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 8192, false, true,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setTexturingState(OVER_ALL)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /** The pocket realm's sky sphere, painted by its own shader (nebula and star field); same depth rules as the backdrop. */
    static final RenderType POCKET_SKY = create("asterian_astral_pocket_sky", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 65536, false, true,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> pocketSkyShader))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setTexturingState(OVER_ALL)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /** The pocket realm's wall: a see-through red veil, drawn over the sky without hiding anything behind it. */
    static final RenderType POCKET_WALL = create("asterian_astral_pocket_wall", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 65536, false, true,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> pocketWallShader))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /** Depth only, right in front of the eye: after the realm, nothing more of the world can draw over it. */
    static final RenderType DEPTH_CAP = create("asterian_astral_depth_cap", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setWriteMaskState(DEPTH_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /** Textured, additive, smooth-filtered, no depth writes: glitter and glints from a glow texture. */
    static RenderType glint(ResourceLocation texture) {
        return create("asterian_astral_glint", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 8192, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new TextureStateShard(texture, true, false))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
    }

    /** {@link #glint} with its faintest edges kept, for the pocket realm's sky, motes and halos. */
    static RenderType softGlow(ResourceLocation texture) {
        return create("asterian_astral_soft_glow", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 8192, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> softGlowShader != null ? softGlowShader : GameRenderer.getPositionTexColorShader()))
                        .setTextureState(new TextureStateShard(texture, true, false))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
    }

    private static final java.util.Map<ResourceLocation, RenderType> CUT_GLOW = new java.util.HashMap<>();

    /**
     * Light added over a textured part, only where its texture is solid. The game's "eyes" type lights the see-through
     * pixels too, which shows a flat item's whole square.
     */
    static RenderType cutGlow(ResourceLocation texture) {
        return CUT_GLOW.computeIfAbsent(texture, t -> create("asterian_astral_cut_glow", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                        .setTextureState(new TextureStateShard(t, false, false))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .setOverlayState(OVERLAY)
                        .createCompositeState(false)));
    }

    private AstralRenderTypes() {
        super("asterian_astral_dummy", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 256, false, false, () -> { }, () -> { });
    }
}
