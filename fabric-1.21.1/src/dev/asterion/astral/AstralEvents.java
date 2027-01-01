package dev.asterion.astral;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import dev.asterion.astral.fabric.bus.api.SubscribeEvent;
import dev.asterion.astral.fabric.neoforge.common.util.TriState;
import dev.asterion.astral.fabric.neoforge.event.RegisterCommandsEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.EntityMountEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.EntityTravelToDimensionEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.item.ItemTossEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.living.LivingChangeTargetEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.living.LivingDeathEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.living.LivingEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.living.LivingFallEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.living.LivingIncomingDamageEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.player.AttackEntityEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.player.ItemEntityPickupEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.player.PlayerEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.player.PlayerInteractEvent;
import dev.asterion.astral.fabric.neoforge.event.entity.player.PlayerXpEvent;
import dev.asterion.astral.fabric.neoforge.event.level.BlockEvent;
import dev.asterion.astral.fabric.neoforge.event.server.ServerStoppedEvent;
import dev.asterion.astral.fabric.neoforge.event.server.ServerStoppingEvent;
import dev.asterion.astral.fabric.neoforge.event.server.ServerAboutToStartEvent;
import dev.asterion.astral.fabric.neoforge.event.tick.PlayerTickEvent;
import dev.asterion.astral.fabric.neoforge.event.tick.ServerTickEvent;

/** Game-bus handlers that keep an intangible spirit from touching the world (and the world from touching it). */
public final class AstralEvents {
    private static boolean tossGuard;

    private static boolean intangible(Object e) {
        return e instanceof ServerPlayer p && AstralManager.isIntangible(p);
    }

    /** Astral plane only: cannot use anything at all. (The etheric plane may use blocks and pick things up.) */
    private static boolean noHands(Object e) {
        return intangible(e) && !AstralManager.isEtheric((ServerPlayer) e);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            AstralManager.tick(p);
            Telekinesis.tick(p);
            Teleport.tick(p);
            Pocket.tick(p);
            Powers.tick(p);
        }
    }

    // ---- the spirit cannot touch the world unless it lowers itself to the physical plane

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (noHands(e.getEntity())) e.setCanceled(true);
        else if (intangible(e.getEntity())) e.setUseItem(TriState.FALSE); // etheric: doors and chests yes, placing no
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem e) {
        if (intangible(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock e) {
        if (intangible(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract e) {
        if (noHands(e.getEntity()) || intangible(e.getTarget())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific e) {
        if (noHands(e.getEntity()) || intangible(e.getTarget())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent e) {
        if (intangible(e.getEntity()) || intangible(e.getTarget())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (!Telekinesis.acting && intangible(e.getPlayer())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (!Telekinesis.acting && intangible(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Pre e) {
        if (noHands(e.getPlayer())) e.setCanPickup(TriState.FALSE);
    }

    @SubscribeEvent
    public static void onXp(PlayerXpEvent.PickupXp e) {
        if (noHands(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onToss(ItemTossEvent e) {
        if (!tossGuard && e.getPlayer() instanceof ServerPlayer sp && Pocket.inside(sp)) {
            // let go in the pocket realm: kept there, with its kind if it has one
            ItemStack kept = e.getEntity().getItem().copy();
            e.setCanceled(true);
            if (!kept.isEmpty() && !Pocket.deposit(sp, kept)) {
                tossGuard = true;
                try {
                    sp.getInventory().placeItemBackInInventory(kept);
                } finally {
                    tossGuard = false;
                }
            }
            return;
        }
        if (tossGuard || !noHands(e.getPlayer())) return;
        // cancelling a toss deletes the stack, so hand it back
        ItemStack stack = e.getEntity().getItem().copy();
        e.setCanceled(true);
        tossGuard = true;
        try {
            e.getPlayer().getInventory().placeItemBackInInventory(stack);
        } finally {
            tossGuard = false;
        }
    }

    @SubscribeEvent
    public static void onMount(EntityMountEvent e) {
        if (e.isMounting() && e.getEntityMounting() instanceof ServerPlayer p && AstralManager.isAstral(p)) e.setCanceled(true);
    }

    // ---- nothing can harm, target or notice an intangible spirit

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !AstralManager.isAstral(p)) return;
        DamageSource src = e.getSource();
        if (src.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            e.setCanceled(true);
            AstralManager.returnToBody(p, AstralManager.Reason.VOID);
            return;
        }
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            // /kill and the like: put the soul back first, then let it land
            AstralManager.returnToBody(p, AstralManager.Reason.KILL);
            return;
        }
        e.setCanceled(true); // even lowered to the physical plane, a spirit cannot be hurt or killed
        if (AstralManager.riding(p)) AstralManager.hostHurt(p, src, e.getAmount()); // but the body it walks in can
    }

    @SubscribeEvent
    public static void onShieldDamage(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (e.getAmount() > 0.0F) Telekinesis.onHurt(p); // a blow breaks meditation
        float amount = Telekinesis.shieldDamage(p, e.getSource(), e.getAmount());
        if (amount != e.getAmount()) e.setAmount(amount);
    }

    /** Flying or gliding down by telekinesis, you never land hard. */
    @SubscribeEvent
    public static void onFall(LivingFallEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && Telekinesis.softLanding(p)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent e) {
        if (intangible(e.getNewAboutToBeSetTarget())) {
            e.setCanceled(true);
            return;
        }
        if (e.getNewAboutToBeSetTarget() instanceof ServerPlayer p) {
            AstralDoubleEntity decoy = Doubles.decoyFor(e.getEntity(), p);
            if (decoy != null) e.setNewAboutToBeSetTarget(decoy); // it goes for the double instead
        }
    }

    @SubscribeEvent
    public static void onVisibility(LivingEvent.LivingVisibilityEvent e) {
        if (intangible(e.getEntity())) e.modifyVisibility(0.0);
    }

    @SubscribeEvent
    public static void onTravel(EntityTravelToDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && AstralManager.isAstral(p)) e.setCanceled(true);
    }

    // ---- lifecycle

    @SubscribeEvent
    public static void onGameMode(PlayerEvent.PlayerChangeGameModeEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Telekinesis.onGameMode(p);
        if (AstralManager.isAstral(p)) AstralManager.returnToBody(p, AstralManager.Reason.GAMEMODE);
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Telekinesis.onDimension(p);
        Mending.stop(p);
        Dreams.leave(p, true);
        if (AstralManager.isAstral(p)) AstralManager.returnToBody(p, AstralManager.Reason.DIMENSION);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            AstralManager.onDeath(p);
            Telekinesis.onDeath(p);
            Powers.forget(p);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone e) {
        Pocket.copy(e.getOriginal(), e.getEntity()); // the realm stays yours through death
        Skill.copy(e.getOriginal(), e.getEntity()); // and so does your skill
        SkillTree.copy(e.getOriginal(), e.getEntity());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            AstralManager.onLogin(p);
            Telekinesis.onLogin(p);
            SkillTree.sync(p);
            AstralNetwork.sendToPlayer(p, new AstralNetwork.TunePayload(Tune.all()));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            Powers.forget(p);
            AstralManager.onLogout(p);
            Pocket.forget(p);
            Telekinesis.onLogout(p);
            Teleport.forget(p);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer viewer && e.getTarget() instanceof ServerPlayer target) {
            AstralManager.sendTo(viewer, target);
            Telekinesis.sendTo(viewer, target);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post e) {
        Ruin.tick(e.getServer());
    }

    @SubscribeEvent
    public static void onServerStarting(ServerAboutToStartEvent e) {
        Tune.load();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent e) {
        Ruin.stopAll();
        AstralManager.shutdown(e.getServer());
        Telekinesis.shutdown(e.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent e) {
        AstralRegistry.SERVER.clear();
        Powers.clear();
        Ruin.clear();
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        AstralCommands.register(e.getDispatcher());
    }

    private AstralEvents() {}
}
