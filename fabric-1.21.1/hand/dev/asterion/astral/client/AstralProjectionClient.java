package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralEntities;
import dev.asterion.astral.AstralProjection;
import dev.asterion.astral.fabric.neoforge.client.event.ClientTickEvent;
import dev.asterion.astral.fabric.neoforge.client.event.RenderHighlightEvent;
import dev.asterion.astral.fabric.neoforge.client.settings.AstralKey;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;

public final class AstralProjectionClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        AstralConfig.CLIENT_SPEC.open(AstralProjection.MODID + "-client.toml");
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("fzzy_config")) {
            dev.asterion.astral.fabric.fzzy.FzzySettings.client(() -> net.minecraft.client.Minecraft.getInstance().getConnection() == null
                    || net.minecraft.client.Minecraft.getInstance().hasSingleplayerServer());
        }
        for (KeyMapping k : new KeyMapping[] {ClientAstral.KEY_PROJECT, ClientAstral.KEY_PLANE, ClientTelekinesis.KEY_TK, ClientTelekinesis.KEY_SHIELD, ClientTelekinesis.KEY_FLIGHT,
                ClientTeleport.KEY_TELEPORT, ClientTeleport.KEY_MODE, ClientEsp.KEY_ESP, ClientAstral.KEY_POCKET, ClientHoles.KEY_HOLE, ClientHoles.KEY_BLOCKS, TkFlight.KEY_EFFECTS,
                ClientTelekinesis.KEY_MEDITATE, ClientTelekinesis.KEY_TAKE}) KeyBindingHelper.registerKeyBinding(k);
        for (KeyMapping k : ClientPowers.KEYS) KeyBindingHelper.registerKeyBinding(k);
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> AstralKey.load());

        EntityRendererRegistry.register(AstralEntities.BODY.get(), AstralBodyRenderer::new);
        EntityRendererRegistry.register(AstralEntities.TK_BLOCK.get(), TelekineticBlockRenderer::new);
        EntityRendererRegistry.register(AstralEntities.BLACK_HOLE.get(), BlackHoleRenderer::new);
        EntityRendererRegistry.register(AstralEntities.HOLE_DEBRIS.get(), HoleDebrisRenderer::new);
        EntityRendererRegistry.register(AstralEntities.STARFALL.get(), StarfallRenderer::new);
        EntityRendererRegistry.register(AstralEntities.MARVEL.get(), MarvelRenderer::new);
        EntityRendererRegistry.register(AstralEntities.GRAVITY_FIELD.get(), GravityFieldRenderer::new);
        EntityRendererRegistry.register(AstralEntities.RIFT.get(), RiftRenderer::new);
        EntityRendererRegistry.register(AstralEntities.DOUBLE.get(), AstralDoubleRenderer::new);
        EmfCompat.register(); // keep astral poses under model packs
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (!(renderer instanceof PlayerRenderer r)) return;
            helper.register(new EyeGlow(r));
            helper.register(new GrimoireLayer(r));
        });
        CoreShaderRegistrationCallback.EVENT.register(ctx -> {
            ctx.register(AstralProjection.id("cast_thread"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> AstralRenderTypes.threadShader = s);
            ctx.register(AstralProjection.id("silhouette"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> AstralRenderTypes.silhouetteShader = s);
            ctx.register(AstralProjection.id("figure"), DefaultVertexFormat.NEW_ENTITY, s -> AstralRenderTypes.figureShader = s);
            ctx.register(AstralProjection.id("pocket_sky"), DefaultVertexFormat.POSITION_COLOR, s -> AstralRenderTypes.pocketSkyShader = s);
            ctx.register(AstralProjection.id("pocket_wall"), DefaultVertexFormat.POSITION_COLOR, s -> AstralRenderTypes.pocketWallShader = s);
            ctx.register(AstralProjection.id("soft_glow"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> AstralRenderTypes.softGlowShader = s);
            ctx.register(AstralProjection.id("eye_light"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> AstralRenderTypes.eyeShader = s);
            ctx.register(AstralProjection.id("rift_view"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> AstralRenderTypes.riftViewShader = s);
        });

        NeoForge.EVENT_BUS.register(ClientAstral.class);
        ClientTickEvents.START_CLIENT_TICK.register(mc -> NeoForge.EVENT_BUS.post(new ClientTickEvent.Pre()));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> NeoForge.EVENT_BUS.post(new ClientTickEvent.Post()));
        WorldRenderEvents.BLOCK_OUTLINE.register((world, block) -> !NeoForge.EVENT_BUS.post(new RenderHighlightEvent.Block()).isCanceled());
        // the driver that plays scenes, only in test builds
        for (String test : new String[] {"TestDriver", "TestFilm"}) {
            try {
                NeoForge.EVENT_BUS.register(Class.forName("dev.asterion.astral.client." + test));
            } catch (ClassNotFoundException ignored) {
                // not a test build
            }
        }
    }
}
