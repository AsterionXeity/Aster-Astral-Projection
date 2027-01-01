package dev.asterion.astral.fabric;

import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.fabric.neoforge.common.NeoForge;
import dev.asterion.astral.fabric.neoforge.common.util.TriState;
import dev.asterion.astral.fabric.neoforge.event.RegisterCommandsEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.player.AttackEntityEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.player.PlayerEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.player.PlayerInteractEvent;
import dev.asterion.astral.fabric.neoforge.event.level.BlockEvent;
import dev.asterion.astral.fabric.neoforge.event.server.ServerAboutToStartEvent;
import dev.asterion.astral.fabric.neoforge.event.server.ServerStoppedEvent;
import dev.asterion.astral.fabric.neoforge.event.server.ServerStoppingEvent;
import dev.asterion.astral.fabric.neoforge.event.tick.ServerTickEvent;
import dev.asterion.astral.fabric.neoforge.network.PacketDistributor;
import dev.asterion.astral.fabric.neoforge.network.registration.PayloadRegistrar;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;

/** What Fabric tells of by itself, passed on to the mod's listeners. The rest comes from the mixins beside this. */
public final class ServerHooks {
    public static void listen() {
        new PayloadRegistrar().playToClient(SettingsPayload.TYPE, SettingsPayload.CODEC, (payload, from) -> AstralConfig.SERVER_SPEC.hear(payload.all()));

        ServerLifecycleEvents.SERVER_STARTING.register(s -> NeoForge.EVENT_BUS.post(new ServerAboutToStartEvent(s)));
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> NeoForge.EVENT_BUS.post(new ServerStoppingEvent(s)));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> NeoForge.EVENT_BUS.post(new ServerStoppedEvent(s)));
        ServerTickEvents.END_SERVER_TICK.register(s -> NeoForge.EVENT_BUS.post(new ServerTickEvent.Post(s)));
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> NeoForge.EVENT_BUS.post(new RegisterCommandsEvent(dispatcher)));

        UseBlockCallback.EVENT.register((p, level, hand, hit) -> of(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p)).isCanceled()));
        UseItemCallback.EVENT.register((p, level, hand) -> NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(p)).isCanceled()
                ? InteractionResultHolder.fail(p.getItemInHand(hand)) : InteractionResultHolder.pass(p.getItemInHand(hand)));
        AttackBlockCallback.EVENT.register((p, level, hand, pos, side) -> of(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.LeftClickBlock(p)).isCanceled()));
        AttackEntityCallback.EVENT.register((p, level, hand, target, hit) -> of(NeoForge.EVENT_BUS.post(new AttackEntityEvent(p, target)).isCanceled()));
        UseEntityCallback.EVENT.register((p, level, hand, target, hit) -> of(hit != null ? NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteractSpecific(p, target)).isCanceled()
                : NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(p, target)).isCanceled()));
        PlayerBlockBreakEvents.BEFORE.register((level, p, pos, state, be) -> !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, p)).isCanceled());

        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p, from, to) -> NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(p)));
        ServerPlayerEvents.COPY_FROM.register((was, now, alive) -> NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(now, was)));
    }

    private static InteractionResult of(boolean canceled) {
        return canceled ? InteractionResult.FAIL : InteractionResult.PASS;
    }

    /** Whether what they hold may be used on a block (the block itself may answer them all the same). */
    public static boolean mayUseItem(Player p) {
        PlayerInteractEvent.RightClickBlock e = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p));
        return !e.isCanceled() && e.item != TriState.FALSE;
    }

    private static void tell(ServerPlayer p) {
        if (!p.server.isSingleplayerOwner(p.getGameProfile())) PacketDistributor.sendToPlayer(p, new SettingsPayload(AstralConfig.SERVER_SPEC.told()));
    }

    /** The world's settings have changed: everyone in it hears of it. */
    public static void tellAll(net.minecraft.server.MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(ServerHooks::tell);
    }

    public static void joined(ServerPlayer p) {
        tell(p);
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(p));
    }

    private ServerHooks() {}
}
