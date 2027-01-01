package dev.asterion.astral;

import com.mojang.logging.LogUtils;
import dev.asterion.astral.fabric.ServerHooks;
import dev.asterion.astral.fabric.fzzy.FzzySettings;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import dev.asterion.astral.fabric.neoforge.event.entity.EntityAttributeCreationEvent;
import dev.asterion.astral.fabric.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/**
 * Astral Projection: leave your body behind as a translucent spirit, tethered to it by a silver cord.
 * Common entrypoint on Fabric; the client half lives in {@link dev.asterion.astral.client.AstralProjectionClient}.
 */
public final class AstralProjection implements ModInitializer {
    public static final String MODID = "asterian_astral";
    public static final Logger LOG = LogUtils.getLogger();

    @Override
    public void onInitialize() {
        AstralEntities.ENTITIES.register();
        AstralEntities.onAttributes(new EntityAttributeCreationEvent());
        AstralNetwork.register(new RegisterPayloadHandlersEvent());
        AstralConfig.SERVER_SPEC.open(MODID + "-server.toml");
        if (FabricLoader.getInstance().isModLoaded("fzzy_config")) FzzySettings.common();
        NeoForge.EVENT_BUS.register(AstralEvents.class);
        ServerHooks.listen();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
