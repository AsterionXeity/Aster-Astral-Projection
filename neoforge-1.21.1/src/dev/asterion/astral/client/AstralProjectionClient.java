package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import dev.asterion.astral.AstralEntities;
import dev.asterion.astral.AstralProjection;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = AstralProjection.MODID, dist = Dist.CLIENT)
public final class AstralProjectionClient {
    public AstralProjectionClient(IEventBus modBus, ModContainer container) {
        modBus.addListener(AstralProjectionClient::onKeys);
        modBus.addListener(AstralProjectionClient::onRenderers);
        modBus.addListener(AstralProjectionClient::onGuiLayers);
        modBus.addListener(AstralProjectionClient::onShaders);
        modBus.addListener(AstralProjectionClient::onLayers);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        NeoForge.EVENT_BUS.register(ClientAstral.class);
    }

    private static void onKeys(RegisterKeyMappingsEvent e) {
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

    private static void onRenderers(EntityRenderersEvent.RegisterRenderers e) {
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

    private static void onLayers(EntityRenderersEvent.AddLayers e) {
        for (net.minecraft.client.resources.PlayerSkin.Model skin : e.getSkins()) {
            if (e.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer r) {
                r.addLayer(new EyeGlow(r));
                r.addLayer(new GrimoireLayer(r));
            }
        }
    }

    private static void onShaders(RegisterShadersEvent e) {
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

    private static void onGuiLayers(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, AstralProjection.id("astral_overlay"), AstralHud::render);
        e.registerAbove(VanillaGuiLayers.CROSSHAIR, AstralProjection.id("pocket_tooltip"), (g, delta) -> ClientPocket.renderHud(g));
    }
}
