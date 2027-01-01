package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralNetwork;
import dev.asterion.astral.AstralRegistry;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.CameraType;
import dev.asterion.astral.fabric.neoforge.client.settings.AstralKey;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import dev.asterion.astral.fabric.bus.api.EventPriority;
import dev.asterion.astral.fabric.bus.api.SubscribeEvent;
import dev.asterion.astral.fabric.neoforge.client.event.ClientPlayerNetworkEvent;
import dev.asterion.astral.fabric.neoforge.client.event.ClientTickEvent;
import dev.asterion.astral.fabric.neoforge.client.event.ComputeFovModifierEvent;
import dev.asterion.astral.fabric.neoforge.client.event.InputEvent;
import dev.asterion.astral.fabric.neoforge.client.event.MovementInputUpdateEvent;
import dev.asterion.astral.fabric.neoforge.client.event.RenderGuiLayerEvent;
import dev.asterion.astral.fabric.neoforge.client.event.RenderHandEvent;
import dev.asterion.astral.fabric.neoforge.client.event.RenderHighlightEvent;
import dev.asterion.astral.fabric.neoforge.client.event.RenderLevelStageEvent;
import dev.asterion.astral.fabric.neoforge.client.event.RenderPlayerEvent;
import dev.asterion.astral.fabric.neoforge.client.event.ScreenEvent;
import dev.asterion.astral.fabric.neoforge.client.event.ViewportEvent;
import dev.asterion.astral.fabric.neoforge.client.gui.VanillaGuiLayers;
import dev.asterion.astral.fabric.neoforge.client.settings.KeyConflictContext;
import dev.asterion.astral.fabric.neoforge.client.settings.KeyModifier;
import dev.asterion.astral.fabric.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Client state of every projecting player, the keys, and the game-bus client hooks. */
public final class ClientAstral {
    static {
        dev.asterion.astral.Fx.client = ClientFx::play; // the mod's effects are drawn here, by this client
    }

    public static final String CATEGORY = "key.categories.asterian_astral";
    public static final AstralKey KEY_PROJECT = ClientPowers.key("project", KeyModifier.SHIFT, GLFW.GLFW_KEY_Z);
    public static final AstralKey KEY_PLANE = ClientPowers.key("plane", KeyModifier.NONE, GLFW.GLFW_KEY_X);
    public static final AstralKey KEY_POCKET = new AstralKey("key.asterian_astral.pocket", KeyConflictContext.IN_GAME, InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_4, CATEGORY);

    public static final class Info {
        public final int bodyId;
        /** Where the body is; it moves only while another walks about in it. */
        public Vec3 body;
        /** In another's body: whose, and that body's entity here. Null for an ordinary spirit. */
        public final UUID host;
        public final int vessel;
        /** Who is in this one's body right now, if anyone. */
        UUID guest;
        public final long start;
        public final int duration;
        public final int returnDelay;
        public final float range;
        public final boolean phase, physical, etheric, visible;

        Info(AstralNetwork.StatePayload p) {
            bodyId = p.bodyId();
            body = new Vec3(p.bx(), p.by(), p.bz());
            start = p.start();
            duration = p.duration();
            returnDelay = p.returnDelay();
            range = p.range();
            phase = p.phase();
            physical = p.physical();
            etheric = p.etheric();
            visible = p.visible();
            host = p.host();
            if (host != null) ModelCompat.install();
            vessel = p.vessel();
        }
    }

    private static final Map<UUID, Info> STATES = new ConcurrentHashMap<>();
    private static int charge;
    private static boolean chargeLocked;
    private static boolean projectDownLast;
    private static boolean meditateSent;
    /** Ticks to keep the seated pose after asking to project, until the server answers. */
    private static int projectPending;
    private static int returnCountdown = -1;
    private static int returnSentAge = -1;
    /** Game time the local spirit last went back into its body, for the instant re-entry window. */
    private static long lastExit = -1;
    private static double auraRangeSq = 32 * 32;
    static boolean renderingGhost;
    public static boolean renderingHand;
    private static float flightFov = 1.0F;
    private static int flightFovTick;

    /**
     * In flight the view widens and narrows slowly. A spirit flies by the usual rules, where sprinting ends the instant
     * you fly backward and the view would snap in with it.
     */
    private static float easeFlightFov(net.minecraft.world.entity.player.Player p, float to, boolean tk) {
        if (!tk && !(isLocalAstral() && p.getAbilities().flying)) flightFov = to;
        else if (flightFovTick != p.tickCount) flightFov += (to - flightFov) * 0.12F;
        flightFovTick = p.tickCount;
        return flightFov;
    }

    /** Set while a spirit (or its first-person hand) is being drawn: it wears no armour. */
    static boolean bareSpirit;

    /** Only on the render thread: in single player the server reads the same slots on its own thread. */
    public static boolean hidesArmor() {
        return bareSpirit && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
    }

    /** Around the first-person hands: bare while you are out of your body, on every plane. */
    public static void handsBegin() {
        bareSpirit = localInfo() != null;
    }

    public static void handsEnd() {
        bareSpirit = false;
    }

    // ------------------------------------------------------------------ state

    public static void handleState(AstralNetwork.StatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        boolean local = mc.player != null && p.player().equals(mc.player.getUUID());
        Info old = STATES.get(p.player());
        if (p.active()) {
            Info info = new Info(p);
            if (old != null) info.guest = old.guest;
            STATES.put(p.player(), info);
            AstralRegistry.CLIENT.put(p.player(), (info.phase ? AstralRegistry.PHASE : 0) | (info.physical ? AstralRegistry.PHYSICAL : 0) | (info.etheric ? AstralRegistry.ETHERIC : 0)
                    | (info.host != null ? AstralRegistry.POSSESS : 0));
            if (local) {
                projectPending = 0;
                if (old == null) {
                    AstralFx.enter();
                    // seen as the veil opens again: the land answers in light, out from where your body lies
                    ScreenFx.wave(info.body.x, info.body.y + 1.0, info.body.z, 150.0F, 90, Vfx.VIOLET, 1.1F);
                    chargeLocked = true;
                } else if (old.physical != info.physical || old.etheric != info.etheric) {
                    AstralFx.planeShift();
                }
            }
        } else {
            STATES.remove(p.player());
            AstralRegistry.CLIENT.remove(p.player());
            FlightAnimator.forget(p.player());
            if (local && old != null) {
                ScreenFx.wave(old.body.x, old.body.y + 1.0, old.body.z, 90.0F, 60, Vfx.CYAN, 0.7F);
                lastExit = mc.level != null ? mc.level.getGameTime() : -1;
                AstralFx.exit(returnSentAge >= 0 || returnCountdown >= 0);
                returnCountdown = -1;
                returnSentAge = -1;
                chargeLocked = true;
            }
        }
    }

    public static void handleMeditate(AstralNetwork.MeditatePayload p) {
        MeditationAnimator.setRemote(p.player(), p.on());
    }

    /** A spirit, if this player is one: someone walking about in another's body looks and acts like anyone else. */
    public static Info info(UUID id) {
        Info i = STATES.get(id);
        return i == null || i.host != null ? null : i;
    }

    public static Info localInfo() {
        LocalPlayer pl = Minecraft.getInstance().player;
        return pl == null ? null : info(pl.getUUID());
    }

    /** The local player's projection when they are in another's body, null otherwise. */
    static Info localGuest() {
        LocalPlayer pl = Minecraft.getInstance().player;
        Info i = pl == null ? null : STATES.get(pl.getUUID());
        return i == null || i.host == null ? null : i;
    }

    /** Whose body this player is walking about in, or null. */
    public static net.minecraft.client.multiplayer.PlayerInfo hostOf(net.minecraft.world.entity.player.Player p) {
        if (AstralDoubleRenderer.isDouble(p)) return null;
        Info i = STATES.isEmpty() ? null : STATES.get(p.getUUID());
        Minecraft mc = Minecraft.getInstance();
        return i == null || i.host == null || mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(i.host);
    }

    /** The name of the body this player is in, in its team's colours. Null for everyone else. */
    public static net.minecraft.network.chat.Component borrowedName(net.minecraft.world.entity.player.Player p) {
        if (STATES.isEmpty() || !p.level().isClientSide()) return null;
        var host = hostOf(p);
        return host == null ? null : net.minecraft.world.scores.PlayerTeam.formatNameForTeam(host.getTeam(), net.minecraft.network.chat.Component.literal(host.getProfile().getName()));
    }

    /** What a player in another's body wears: that body's armour. Null for everyone else. */
    public static net.minecraft.world.item.ItemStack borrowedArmor(net.minecraft.world.entity.player.Player p, net.minecraft.world.entity.EquipmentSlot slot) {
        if (AstralDoubleRenderer.isDouble(p) || STATES.isEmpty() || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return null; // the server's own thread reads the real slots
        Info i = STATES.get(p.getUUID());
        if (i == null || i.host == null || !p.level().isClientSide()) return null;
        return p.level().getEntity(i.vessel) instanceof dev.asterion.astral.AstralBodyEntity b ? b.getItemBySlot(slot) : null;
    }

    /** A borrowed body goes where its guest goes: keep its owner's cord fastened to it. */
    private static void carryBodies(Minecraft mc) {
        for (Info i : STATES.values()) i.guest = null;
        for (Map.Entry<UUID, Info> e : STATES.entrySet()) {
            UUID host = e.getValue().host;
            Info owner = host == null ? null : STATES.get(host);
            net.minecraft.world.entity.player.Player g = owner == null ? null : mc.level.getPlayerByUUID(e.getKey());
            if (g == null) continue;
            owner.guest = e.getKey();
            owner.body = g.position();
        }
    }

    public static boolean isLocalAstral() {
        return localInfo() != null;
    }

    public static boolean isLocalIntangible() {
        Info me = localInfo();
        return me != null && !me.physical;
    }

    /**
     * Whether the local player sees this spirit: always their own, always while projecting themselves, and otherwise
     * when the server shows spirits to mortals, or the spirit has lowered itself to the physical plane.
     */
    static boolean canSee(Info info, boolean self) {
        return self || info.visible || info.physical || info.etheric || isLocalAstral();
    }

    public static Iterable<Map.Entry<UUID, Info>> all() {
        return STATES.entrySet();
    }

    public static float chargeProgress(float partialTick) {
        if (charge <= 0) return 0;
        return Math.min(1.0F, (charge + partialTick) / chargeTicks());
    }

    static int reentryTicks() {
        return (int) Math.round(AstralConfig.REENTRY_WINDOW.get() * 20.0);
    }

    /** 1 just after returning to the body, falling to 0 as the chance to slip straight back out passes. */
    static float reentryLeft(float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (lastExit < 0 || mc.level == null || isLocalAstral()) return 0.0F;
        int window = reentryTicks();
        if (window <= 0) return 0.0F;
        return Math.max(0.0F, 1.0F - (mc.level.getGameTime() - lastExit + pt) / window);
    }

    /** 0..1: how strongly the astral light shows around someone: aura sight while projecting, ESP, and anyone using a power. */
    static float auraStrength(Entity entity, float pt) {
        if (ClientPocket.inside() || StarTreeScreen.showing()) return 0.0F; // nobody is seen from the pocket realm, or past the star tree
        if (entity instanceof dev.asterion.astral.AstralBodyEntity b && b.isWorn()) return 0.0F;
        if (AstralRegistry.auraActive ? shouldAuraGlow(entity) : ClientEsp.senses(entity)) return 1.0F;
        return entity instanceof net.minecraft.world.entity.player.Player ? Math.max(EyeGlow.strength(entity.getUUID(), pt), spiritLight(entity)) : 0.0F;
    }

    /** 0..1: how strongly a projected self wears the astral light, as faint as the veil it is seen through; 0 for a body. */
    static float spiritLight(Entity entity) {
        Info info = info(entity.getUUID());
        if (info == null) return 0.0F;
        boolean self = entity == Minecraft.getInstance().player;
        if (!canSee(info, self)) return 0.0F;
        return self || isLocalAstral() || info.physical ? 1.0F : info.etheric ? 0.5F : 0.25F;
    }

    /** The local player is holding still with the Astral key down, gathering themselves to leave. */
    static boolean isCharging() {
        return charge > 0 || projectPending > 0;
    }

    static int chargeTicks() {
        return Math.max(1, (int) Math.round(AstralConfig.MEDITATION_SECONDS.get() * 20.0));
    }

    /** 0 at ease, 1 when the cord is about to snap or time is nearly up. */
    public static float strain(LocalPlayer pl, Info me, float partialTick) {
        if (me == null || ClientPocket.inside()) return 0; // no strain felt from inside the pocket realm
        double dist = pl.getPosition(partialTick).distanceTo(me.body);
        float s = me.range > 0 ? (float) Math.max(0, Math.min(1, (dist / me.range - 0.7) / 0.3)) : 0.0F;
        if (me.duration > 0) {
            long left = me.start + me.duration - pl.level().getGameTime();
            if (left < 200) s = Math.max(s, 1.0F - Math.max(0, left) / 200.0F);
        }
        return s;
    }

    public static boolean shouldAuraGlow(Entity entity) {
        LocalPlayer pl = Minecraft.getInstance().player;
        if (pl == null || entity == pl || !(entity instanceof LivingEntity)) return false;
        return entity.distanceToSqr(pl) <= auraRangeSq;
    }

    static void send(int action) {
        PacketDistributor.sendToServer(new AstralNetwork.ActionPayload(action));
    }

    static void reset() {
        STATES.clear();
        AstralRegistry.CLIENT.clear();
        AstralRegistry.auraActive = false;
        AstralRegistry.localPhasing = false;
        FlightAnimator.clear();
        MeditationAnimator.clear();
        HandAura.reset();
        EyeGlow.clear();
        ClientTelekinesis.reset();
        ClientTeleport.reset();
        ClientEsp.reset();
        ClientCast.reset();
        GlitterFx.reset();
        Vfx.reset();
        PlayerFx.reset();
        ClientStarfall.reset();
        ClientFx.reset();
        SonicFx.reset();
        ClientPocket.reset();
        ClientHoles.reset();
        ClientPowers.reset();
        GrimoireLayer.reset();
        CombatCompat.reset();
        SolidView.reset();
        lastExit = -1;
        charge = 0;
        meditateSent = false;
        projectPending = 0;
        chargeLocked = false;
        returnCountdown = -1;
        returnSentAge = -1;
    }

    // ------------------------------------------------------------------ ticking

    @SubscribeEvent
    public static void onClientTickPre(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer pl = mc.player;
        if (pl == null) return;
        Pad.tick(mc);
        if (mc.screen instanceof StarTreeScreen || mc.screen instanceof TeleportSkyScreen || mc.screen instanceof TeleportMapScreen) Pad.cursor();
        Info me = STATES.get(pl.getUUID());
        if (ClientPocket.dreaming()) {
            // the sleeper's keys as well as the visitors': the pocket key wakes you out of it, and nothing is let go of
            while (mc.options.keyDrop.consumeClick()) { }
            while (Pad.clicked(KEY_POCKET)) ClientPocket.pressKey();
        }
        if (me != null) {
            Pad.release(KEY_PROJECT);
            // a spirit can't let go of things, except in its pocket, where whatever it drops is kept
            if (!me.physical && !me.etheric && !ClientPocket.inside()) {
                while (mc.options.keyDrop.consumeClick()) { }
            }
            while (Pad.clicked(KEY_POCKET)) ClientPocket.pressKey();
            // the key that started the projection is often still held, and its auto-repeat counts as presses:
            // only a fresh press after letting go asks to return
            if (chargeLocked && !Pad.down(KEY_PROJECT)) chargeLocked = false;
            boolean fresh = !projectDownLast && !chargeLocked;
            while (Pad.clicked(KEY_PROJECT)) {
                if (ClientPowers.sneaks(pl, KEY_PROJECT)) {
                    // sneak + the project key: shift plane, so one key does both (a held key's repeats don't count)
                    if (fresh) send(AstralNetwork.PLANE_NEXT);
                    fresh = false;
                    continue;
                }
                if (chargeLocked || returnCountdown >= 0 || returnSentAge >= 0) continue;
                if (pl.level().getGameTime() - me.start < me.returnDelay) {
                    // too soon after leaving: the spirit is still settling
                    mc.gui.setOverlayMessage(Component.translatable("message.asterian_astral.settling").withStyle(st -> st.withColor(0xC9B6FF)), false);
                } else {
                    returnCountdown = AstralFx.beginManualReturn();
                }
            }
            while (Pad.clicked(KEY_PLANE)) send(AstralNetwork.PLANE);
            charge = 0;
        } else {
            // just back in the body: a fresh press slips straight out again, no meditation
            boolean quick = reentryLeft(0.0F) > 0.0F && mc.screen == null;
            while (Pad.clicked(KEY_PROJECT)) {
                if (quick && !chargeLocked && projectPending == 0) {
                    send(AstralNetwork.PROJECT);
                    projectPending = 10;
                    chargeLocked = true;
                    lastExit = -1;
                }
            }
            while (Pad.clicked(KEY_PLANE)) { }
            while (Pad.clicked(KEY_POCKET)) {
                mc.gui.setOverlayMessage(Component.translatable("message.asterian_astral.pocket.body").withStyle(st -> st.withColor(0xFF9FB8)), false);
            }
            // picked on the wheel, the key stays down for you: until you leave, open something, or move after all
            if (chargeLocked || mc.screen != null) Pad.release(KEY_PROJECT);
            boolean held = Pad.down(KEY_PROJECT) && mc.screen == null;
            if (!held) {
                charge = 0;
                chargeLocked = false;
            } else if (!chargeLocked) {
                Input in = pl.input;
                boolean moving = in.forwardImpulse != 0 || in.leftImpulse != 0 || in.jumping;
                if (moving) {
                    if (charge > 5 || Pad.latchAge() > 30) Pad.release(KEY_PROJECT);
                    charge = 0;
                } else if (++charge >= chargeTicks()) {
                    send(AstralNetwork.PROJECT);
                    projectPending = 10;
                    charge = 0;
                    chargeLocked = true;
                }
            }
        }
        projectDownLast = Pad.down(KEY_PROJECT);
        // tell others when we start or stop meditating, so they see the model settle into the pose too
        if (projectPending > 0) projectPending--;
        boolean meditating = me == null && isCharging();
        if (meditating != meditateSent) {
            meditateSent = meditating;
            send(meditating ? AstralNetwork.MEDITATE_ON : AstralNetwork.MEDITATE_OFF);
        }
        if (returnCountdown >= 0 && returnCountdown-- == 0) {
            send(AstralNetwork.RETURN);
            returnSentAge = 0;
        }
        if (returnSentAge >= 0 && ++returnSentAge > 40) {
            // no answer from the server: open the rift again
            returnSentAge = -1;
            AstralFx.cancelReturn();
        }
        ClientTelekinesis.tick(mc, pl);
        ClientHoles.tick(mc, pl);
        ClientPowers.tick(mc, pl);
        GrimoireLayer.tick(mc, pl);
        ClientTeleport.tick(mc, pl);
        TkFlight.preTick(mc, pl);
        CombatCompat.tick(mc, pl);
    }

    @SubscribeEvent
    public static void onClientTickPost(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer pl = mc.player;
        if (pl == null || mc.level == null) {
            if (!STATES.isEmpty()) reset();
            AstralFx.reset(mc);
            return;
        }
        ClientPocket.tick(mc, pl);
        carryBodies(mc);
        Info me = localInfo();
        if (me != null) {
            Abilities a = pl.getAbilities();
            a.mayfly = true;
            a.flying = true;
        }
        AstralRegistry.localPhasing = me != null && me.phase;
        AstralRegistry.auraActive = me != null && AstralConfig.AURA_SIGHT.get() && ClientEsp.auraSight();
        int r = AstralConfig.AURA_RANGE.get();
        auraRangeSq = (double) r * r;
        ClientEsp.tick(mc, pl, me != null);
        ClientCast.tick(mc);
        HandAura.tick(mc);
        AstralHum.tickAll(mc);
        EyeGlow.tick(mc);
        GlitterFx.tick(mc);
        Vfx.tick(mc);
        Spectacle.tick(mc);
        ScreenFx.tick(mc);
        ClientStarfall.tick(mc, pl);
        PlayerFx.tick(mc);
        SonicFx.tick(mc);

        FlightAnimator.tick(mc);
        MeditationAnimator.tick(mc);
        SolidView.tick(mc, pl);
        AstralFx.tick(mc, me, strain(pl, me, 1.0F));
        AstralParticles.tick(mc, pl);
        TkFlight.postTick(pl);
        TkFlight.tick(mc);
        ClientTelekinesis.endTick(mc);
    }

    // ------------------------------------------------------------------ rendering hooks

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre e) {
        if (ClientCast.renderPre(e)) return; // fading out or in mid-teleport
        GhostRenderer.renderPlayer(e);
    }

    /** Telekinetic flyers lean into their flight; runs last, so nothing cancels the render after the pose is pushed. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPlayerTilt(RenderPlayerEvent.Pre e) {
        TkFlight.preRender(e);
    }

    /** The double is only a likeness: it never carries a name, whoever would draw one. */
    @SubscribeEvent
    public static void onNameTag(dev.asterion.astral.fabric.neoforge.client.event.RenderNameTagEvent e) {
        if (e.getEntity() instanceof dev.asterion.astral.AstralDoubleEntity || AstralDoubleRenderer.isDouble(e.getEntity())) e.setCanRender(dev.asterion.astral.fabric.neoforge.common.util.TriState.FALSE);
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post e) {
        TkFlight.postRender(e);
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent e) {
        if (ClientTeleport.viewRaised() || ClientPocket.inside() || StarTreeScreen.showing()) {
            e.setCanceled(true); // the view is up in the sky (or in the pocket realm); your hands are down there with you
            return;
        }
        if (MeditationAnimator.handsFolded(e.getPartialTick())) {
            e.setCanceled(true); // arms folded in meditation
            return;
        }
        if (HoleHands.renderHand(e)) return; // both are round a black hole
        GrimoireLayer.renderHand(e);
        GhostRenderer.renderHand(e);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            SonicFx.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
            BodyAura.flush();
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            BodyAura.flushSpirits();
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            // in the pocket realm the world, and all that is drawn in it (your cord too), is out of sight
            if (!ClientPocket.inside()) {
                CordRenderer.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
                ClientTelekinesis.renderShields(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
                ClientEsp.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
                ClientCast.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
                GlitterFx.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
                ClientFx.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
                PlayerFx.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
                ClientPowers.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
                ClientTeleport.renderMarker(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
            }
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            RiftView.renderLast(e.getPoseStack(), e.getModelViewMatrix(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
            BodyAura.finish(e.getPartialTick().getGameTimeDeltaPartialTick(false));
            if (RiftView.active()) return; // what follows belongs to your own view
            ClientPocket.renderLast(e.getPoseStack(), e.getModelViewMatrix(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
            StarTreeScreen.renderSky(e.getPoseStack(), e.getModelViewMatrix(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
            AstralFx.upload(e.getCamera(), e.getProjectionMatrix(), e.getModelViewMatrix(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
    }

    /** Last of all, for controller mods that fill in the movement here themselves. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onMovementInput(MovementInputUpdateEvent e) {
        Minecraft mc = Minecraft.getInstance();
        PowerWheelScreen.steer(e.getInput());
        if (e.getEntity() == mc.player) Steering.read(mc.player, e.getInput(), mc.options);
        ClientPocket.onInput(e.getInput());
    }

    @SubscribeEvent
    public static void onGuiLayer(RenderGuiLayerEvent.Pre e) {
        var name = e.getName();
        if (StarTreeScreen.showing()) {
            e.setCanceled(true); // only the stars
            return;
        }
        if (ClientTeleport.viewRaised() && name.equals(VanillaGuiLayers.CROSSHAIR)) {
            e.setCanceled(true); // the view is out of your eyes
            return;
        }
        if (isLocalAstral() && (name.equals(VanillaGuiLayers.PLAYER_HEALTH) || name.equals(VanillaGuiLayers.ARMOR_LEVEL) || name.equals(VanillaGuiLayers.FOOD_LEVEL)
                || name.equals(VanillaGuiLayers.AIR_LEVEL) || name.equals(VanillaGuiLayers.VEHICLE_HEALTH))) {
            // a spirit has no hunger and no hearts to watch; the screen edges warn of danger instead
            e.setCanceled(true);
            return;
        }
        if (ClientPocket.hidesLayer(name.toString())) {
            e.setCanceled(true); // in the pocket realm: no hotbar or bars, the slots still work
            return;
        }
        if (!isLocalIntangible() || !AstralConfig.HIDE_HOTBAR.get()) return;
        if (name.equals(VanillaGuiLayers.HOTBAR) || name.equals(VanillaGuiLayers.EXPERIENCE_BAR)
                || name.equals(VanillaGuiLayers.EXPERIENCE_LEVEL) || name.equals(VanillaGuiLayers.SELECTED_ITEM_NAME)) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onInteract(InputEvent.InteractionKeyMappingTriggered e) {
        if (Pad.triggersTaken()) {
            e.setSwingHand(false);
            e.setCanceled(true);
            return;
        }
        if (ClientHoles.onClick(e)) return;
        if (ClientTelekinesis.onClick(e)) return;
        if (ClientPocket.onClick(e)) return;
        if (isLocalIntangible()) {
            e.setSwingHand(false);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent e) {
        ClientTelekinesis.onScroll(e);
    }

    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog e) {
        SolidView.onFog(e);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor e) {
        SolidView.onFogColor(e);
    }

    @SubscribeEvent
    public static void onHighlight(RenderHighlightEvent.Block e) {
        if (isLocalIntangible() || ClientTeleport.viewRaised()) e.setCanceled(true);
    }

    /**
     * True for a player in the world on this client who is flying with a pose of ours (a spirit, or telekinetic flight):
     * their walk animation is fed no movement, so no animator swings their legs as if walking.
     */
    public static boolean flightPosed(net.minecraft.world.entity.LivingEntity e) {
        if (!(e instanceof net.minecraft.world.entity.player.Player p) || !p.level().isClientSide() || !AstralConfig.FLIGHT_ANIMATIONS.get()) return false;
        if (AstralDoubleRenderer.isDouble(p)) return AstralDoubleRenderer.isHovering(p);
        if (AstralRegistry.isAstral(p)) return !p.onGround() || p.getAbilities().flying;
        return TkFlight.animating(p);
    }

    /** The game has just moved a player's cape: a flyer's hangs the way the body flies. */
    public static void hangCape(net.minecraft.world.entity.player.Player p) {
        if (!flightPosed(p) || AstralDoubleRenderer.isDouble(p)) return;
        if (AstralRegistry.isAstral(p)) FlightAnimator.hangCape(p);
        else TkFlight.hangCape(p);
    }

    /** Great effects shake the view, whatever else is turning it. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCameraShake(ViewportEvent.ComputeCameraAngles e) {
        float[] s = ScreenFx.shakeAngles((float) e.getPartialTick());
        if (s == null) return;
        e.setYaw(e.getYaw() + s[0]);
        e.setPitch(e.getPitch() + s[1]);
        e.setRoll(e.getRoll() + s[2]);
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer pl = mc.player;
        if (StarTreeScreen.showing()) {
            // the constellation tree: the mouse turns the view about the sky
            e.setYaw(StarTreeScreen.yaw());
            e.setPitch(StarTreeScreen.pitch());
            e.setRoll(0.0F);
            return;
        }
        if (ClientPocket.dreaming() && pl != null) {
            // the bed holds a sleeper's own view still; in the dream it is free
            e.setYaw(pl.getViewYRot((float) e.getPartialTick()));
            e.setPitch(pl.getViewXRot((float) e.getPartialTick()));
            e.setRoll(0.0F);
            return;
        }
        float down = ClientTeleport.lookDown((float) e.getPartialTick());
        if (down > 0.0F && pl != null && e.getCamera().getEntity() == pl) {
            // rising for the sky map: the view turns to look straight down
            e.setPitch(e.getPitch() + (90.0F - e.getPitch()) * down);
            e.setRoll(e.getRoll() * (1.0F - down));
        }
        float cine = ClientTeleport.cineBlend((float) e.getPartialTick());
        if (cine > 0.0F && pl != null && e.getCamera().getEntity() == pl) {
            // watching your own cast: turn to face it
            Vec3 v = ClientTeleport.cineFocus().subtract(e.getCamera().getPosition());
            float yaw = (float) Math.toDegrees(Math.atan2(-v.x, v.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(v.y, Math.sqrt(v.x * v.x + v.z * v.z)));
            e.setYaw(Mth.rotLerp(cine, e.getYaw(), yaw));
            e.setPitch(Mth.lerp(cine, e.getPitch(), pitch));
            e.setRoll(e.getRoll() * (1.0F - cine));
            return;
        }
        boolean tk = pl != null && !isLocalAstral() && TkFlight.animating(pl);
        if (pl == null || e.getCamera().getEntity() != pl || !(isLocalAstral() || tk) || !AstralConfig.CAMERA_SWAY.get()) return;
        if (mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) return;
        float k = (float) (double) mc.options.screenEffectScale().get();
        if (k <= 0.0F) return;
        float[] sway = ClientPocket.inside() ? ClientPocket.cameraSway((float) e.getPartialTick()) : tk ? TkFlight.cameraSway(pl, (float) e.getPartialTick()) : FlightAnimator.cameraSway(pl, (float) e.getPartialTick());
        e.setYaw(e.getYaw() + sway[0] * k);
        e.setPitch(e.getPitch() + sway[1] * k);
        e.setRoll(e.getRoll() + sway[2] * k);
    }

    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent e) {
        float tk = TkFlight.fovModifier(e.getPlayer());
        if (!Float.isNaN(tk)) e.setNewFovModifier(tk);
        e.setNewFovModifier(easeFlightFov(e.getPlayer(), e.getNewFovModifier(), !Float.isNaN(tk)));
        float k = AstralFx.fovScale() * ClientTeleport.fovScale(1.0F);
        if (k != 1.0F) e.setNewFovModifier(e.getNewFovModifier() * k);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onKickFov(ViewportEvent.ComputeFov e) {
        if (e.usedConfiguredFov()) e.setFOV(Lumen.fov(e.getFOV()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onComputeFov(ViewportEvent.ComputeFov e) {
        if (e.usedConfiguredFov()) ClientTeleport.recordFov(e.getFOV()); // the world view, not the hand's fixed one
    }

    /** The sleeping screen stays away while the sleeper has company in their dream. */
    @SubscribeEvent
    public static void onScreen(ScreenEvent.Opening e) {
        if (e.getNewScreen() instanceof net.minecraft.client.gui.screens.InBedChatScreen && ClientPocket.dreaming()) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut e) {
        reset();
        AstralFx.reset(Minecraft.getInstance());
    }

    private ClientAstral() {}
}
