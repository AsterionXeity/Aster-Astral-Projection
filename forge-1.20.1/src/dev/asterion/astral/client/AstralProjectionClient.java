package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.client.event.RegisterShadersEvent;
import dev.asterion.astral.AstralEntities;
import dev.asterion.astral.AstralProjection;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client mod-bus setup; {@link ClientAstral} subscribes itself to the game bus. */
@Mod.EventBusSubscriber(modid = AstralProjection.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class AstralProjectionClient {
    @SubscribeEvent
    public static void onKeys(RegisterKeyMappingsEvent e) {
        e.register(ClientAstral.KEY_PROJECT);
        e.register(ClientAstral.KEY_PLANE);
        e.register(ClientTelekinesis.KEY_TK);
        e.register(ClientTelekinesis.KEY_SHIELD);
        e.register(ClientTelekinesis.KEY_FLIGHT);
        e.register(ClientTeleport.KEY_TELEPORT);
        e.register(ClientTeleport.KEY_MODE);
        e.register(ClientEsp.KEY_ESP);
        e.register(ClientAstral.KEY_POCKET);
        e.register(ClientHoles.KEY_HOLE);
        e.register(ClientHoles.KEY_BLOCKS);
        e.register(TkFlight.KEY_EFFECTS);
        e.register(ClientTelekinesis.KEY_MEDITATE);
        e.register(ClientTelekinesis.KEY_TAKE);
        for (net.minecraft.client.KeyMapping k : ClientPowers.KEYS) e.register(k);
    }

    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(AstralEntities.BODY.get(), AstralBodyRenderer::new);
        e.registerEntityRenderer(AstralEntities.TK_BLOCK.get(), TelekineticBlockRenderer::new);
        e.registerEntityRenderer(AstralEntities.BLACK_HOLE.get(), BlackHoleRenderer::new);
        e.registerEntityRenderer(AstralEntities.HOLE_DEBRIS.get(), HoleDebrisRenderer::new);
        e.registerEntityRenderer(AstralEntities.STARFALL.get(), StarfallRenderer::new);
        e.registerEntityRenderer(AstralEntities.MARVEL.get(), MarvelRenderer::new);
        e.registerEntityRenderer(AstralEntities.GRAVITY_FIELD.get(), GravityFieldRenderer::new);
        e.registerEntityRenderer(AstralEntities.RIFT.get(), RiftRenderer::new);
        e.registerEntityRenderer(AstralEntities.DOUBLE.get(), AstralDoubleRenderer::new);
        EmfCompat.register(); // keep astral poses under model packs
    }

    @SubscribeEvent
    public static void onLayers(EntityRenderersEvent.AddLayers e) {
        for (String skin : e.getSkins()) {
            if (e.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer r) {
                r.addLayer(new EyeGlow(r));
                r.addLayer(new GrimoireLayer(r));
            }
        }
    }

    @SubscribeEvent
    public static void onShaders(RegisterShadersEvent e) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), AstralProjection.id("cast_thread"), DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> AstralRenderTypes.threadShader = s);
        } catch (java.io.IOException ex) {
            AstralRenderTypes.threadShader = null; // the cast falls back to plain ribbons
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), AstralProjection.id("silhouette"), DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> AstralRenderTypes.silhouetteShader = s);
        } catch (java.io.IOException ex) {
            AstralRenderTypes.silhouetteShader = null; // no light around bodies or the first-person arm
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), AstralProjection.id("figure"), DefaultVertexFormat.NEW_ENTITY),
                    s -> AstralRenderTypes.figureShader = s);
        } catch (java.io.IOException ex) {
            AstralRenderTypes.figureShader = null; // spirits are drawn among the entities then
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), AstralProjection.id("pocket_sky"), DefaultVertexFormat.POSITION_COLOR),
                    s -> AstralRenderTypes.pocketSkyShader = s);
        } catch (java.io.IOException ex) {
            AstralRenderTypes.pocketSkyShader = null; // the pocket keeps its plain dark backdrop
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), AstralProjection.id("pocket_wall"), DefaultVertexFormat.POSITION_COLOR),
                    s -> AstralRenderTypes.pocketWallShader = s);
        } catch (java.io.IOException ex) {
            AstralRenderTypes.pocketWallShader = null; // the wall falls back to its plain lines
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), AstralProjection.id("soft_glow"), DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> AstralRenderTypes.softGlowShader = s);
        } catch (java.io.IOException ex) {
            AstralRenderTypes.softGlowShader = null; // the game's own textured shader does, with harder edges
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), AstralProjection.id("eye_light"), DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> AstralRenderTypes.eyeShader = s);
        } catch (java.io.IOException ex) {
            AstralRenderTypes.eyeShader = null; // eyes are lit by plain squares
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), AstralProjection.id("rift_view"), DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> AstralRenderTypes.riftViewShader = s);
        } catch (java.io.IOException ex) {
            AstralRenderTypes.riftViewShader = null; // rifts show only deep space
        }
    }

    @SubscribeEvent
    public static void onOverlays(RegisterGuiOverlaysEvent e) {
        e.registerAbove(VanillaGuiOverlay.PORTAL.id(), "astral_overlay", AstralHud::render);
        e.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "pocket_tooltip", (gui, g, pt, w, h) -> ClientPocket.renderHud(g));
    }

    private AstralProjectionClient() {}
}
