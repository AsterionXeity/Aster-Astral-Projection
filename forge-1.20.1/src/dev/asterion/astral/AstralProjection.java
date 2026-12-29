package dev.asterion.astral;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Astral Projection: leave your body behind as a translucent spirit, tethered to it by a silver cord.
 * Common entrypoint; the client half subscribes itself through {@link dev.asterion.astral.client.AstralProjectionClient}.
 */
@Mod(AstralProjection.MODID)
public final class AstralProjection {
    public static final String MODID = "asterian_astral";
    public static final Logger LOG = LogUtils.getLogger();

    public AstralProjection() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        AstralEntities.ENTITIES.register(modBus);
        modBus.addListener(AstralEntities::onAttributes);
        AstralNetwork.register();
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, AstralConfig.SERVER_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, AstralConfig.CLIENT_SPEC);
        MinecraftForge.EVENT_BUS.register(AstralEvents.class);
    }

    @SuppressWarnings("removal")
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
}
