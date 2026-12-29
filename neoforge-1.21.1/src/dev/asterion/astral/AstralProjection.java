package dev.asterion.astral;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Astral Projection: leave your body behind as a translucent spirit, tethered to it by a silver cord.
 * Common entrypoint; the client half lives in {@link dev.asterion.astral.client.AstralProjectionClient}.
 */
@Mod(AstralProjection.MODID)
public final class AstralProjection {
    public static final String MODID = "asterian_astral";
    public static final Logger LOG = LogUtils.getLogger();

    public AstralProjection(IEventBus modBus, ModContainer container) {
        AstralEntities.ENTITIES.register(modBus);
        modBus.addListener(AstralEntities::onAttributes);
        modBus.addListener(AstralNetwork::register);
        container.registerConfig(ModConfig.Type.SERVER, AstralConfig.SERVER_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, AstralConfig.CLIENT_SPEC);
        NeoForge.EVENT_BUS.register(AstralEvents.class);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
