package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralNetwork;
import dev.asterion.astral.AstralRegistry;
import dev.asterion.astral.Skill;
import dev.asterion.astral.SkillTree;
import dev.asterion.astral.Teleport;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Camera;
import dev.asterion.astral.fabric.neoforge.client.settings.AstralKey;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import dev.asterion.astral.fabric.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

/**
 * The teleport key, in three modes (sneak + the key cycles them, or Alt + the key, or a key of its own):
 * <ul>
 * <li>sight: hold to focus on the point under the crosshair (the view narrows and the edges warp), let go to jump there;</li>
 * <li>sky map: the view rises into the sky and a map of the loaded land opens; click a spot, on the surface or in a cave;</li>
 * <li>souls: hold to sense every other player, their head and distance; look at one and let go to jump to them.</li>
 * </ul>
 */
public final class ClientTeleport {
    public static final AstralKey KEY_TELEPORT = ClientPowers.key("teleport", KeyModifier.NONE, GLFW.GLFW_KEY_V);
    /** Cycles the modes by itself, for anyone whose sneak and teleport keys do not go together. Unset until chosen. */
    public static final AstralKey KEY_MODE = ClientPowers.key("teleport_mode", KeyModifier.NONE, GLFW.GLFW_KEY_UNKNOWN);

    static final int SIGHT = 0, MAP = 1, SOULS = 2;
    private static final String[] MODE_KEYS = {"sight", "map", "souls"};
    /** How high the view rises above you for the sky map, in blocks. */
    static final float RISE = 48.0F;
    /** Once the view has risen this far it is out of your head: your body shows and your hand goes. */
    public static final float SHOW_SELF_ABOVE = 0.35F;
    private static final int ASCEND_TICKS = 14, DESCEND_TICKS = 10, ARRIVE_TICKS = 14;

    private enum Phase { IDLE, FOCUS, SOULS, ASCEND, MAP_OPEN, DESCEND, CAST, WARP_OUT, WAIT, ARRIVE, FIZZLE }

    private static int mode = SIGHT;
    private static Phase phase = Phase.IDLE;
    private static int phaseTick;
    private static boolean cycled;
    private static float focus, focusO;
    private static float warp, warpO;
    private static float fov = 1.0F, fovO = 1.0F, fovFrom = 1.0F, warpFrom;
    private static float rise, riseO, look, lookO;
    /** Sky view: how high the view wants to hover (the scroll wheel), and how far it has been moved over the land. */
    private static float riseTarget = RISE;
    private static double panX, panZ, panXO, panZO;
    /** Pick spots on the world itself from the sky (true), or on the drawn map; remembered between uses. */
    static boolean worldView = true;
    /** The cast seen from outside: the view swings out in front of you while you cast, and cuts back as you vanish. */
    private static float cine, cineO, cineYaw;
    private static int cineAge;
    private static Vec3 cineFocus = Vec3.ZERO;
    /** The spot under the mouse in the sky view. */
    private static Vec3 pickTarget;
    private static Vec3 target;
    private static List<AstralNetwork.Soul> souls = List.of();
    private static long soulsAsked = -100;
    private static UUID chosen;
    /** The vertical field of view of the last frame, in degrees, for placing markers on screen. */
    private static double lastFov = 70.0;

    // ------------------------------------------------------------------ network

    public static void handleResult(AstralNetwork.TeleportResultPayload p) {
        if (phase != Phase.CAST && phase != Phase.WARP_OUT && phase != Phase.WAIT) return;
        if (p.ok()) {
            setPhase(Phase.ARRIVE);
            // you are already down in the new place: the view snaps home, height, pitch and drift over the land alike
            rise = riseO = look = lookO = 0.0F;
            panX = panZ = panXO = panZO = 0.0;
        } else {
            setPhase(Phase.FIZZLE);
        }
    }

    /** Our own cast, as the server runs it: the warp-out starts at its peak. */
    static void onOwnCast(int castPhase) {
        if (castPhase == Teleport.CAST_DEPART && phase == Phase.CAST) setPhase(Phase.WARP_OUT);
        else if (castPhase == Teleport.CAST_CANCEL && phase == Phase.CAST) setPhase(Phase.FIZZLE);
    }

    private static void send(int mode) {
        AstralNetwork.sendToServer(new AstralNetwork.TeleportPayload(mode, 0, 0, 0, null));
    }

    public static void handleSouls(AstralNetwork.SoulsPayload p) {
        souls = p.souls();
    }

    static List<AstralNetwork.Soul> souls() {
        return souls;
    }

    static void askSouls(Level level) {
        if (level.getGameTime() - soulsAsked < 10) return;
        soulsAsked = level.getGameTime();
        AstralNetwork.sendToServer(new AstralNetwork.TeleportPayload(Teleport.QUERY, 0, 0, 0, null));
    }

    // ------------------------------------------------------------------ ticking

    private static void setPhase(Phase p) {
        if (p == Phase.CAST && phase != Phase.CAST) {
            LocalPlayer pl = Minecraft.getInstance().player;
            cineYaw = pl != null ? pl.yBodyRot : 0.0F;
            cineAge = 0;
        }
        phase = p;
        phaseTick = 0;
        fovFrom = fov;
        warpFrom = warp;
    }

    /** Whether the teleport key is pressed to change its mode: with sneak, or with Alt (unless that belongs to the key itself). */
    private static boolean switches(LocalPlayer pl) {
        return ClientPowers.sneaks(pl, KEY_TELEPORT)
                || net.minecraft.client.gui.screens.Screen.hasAltDown() && KEY_TELEPORT.getKeyModifier() != KeyModifier.ALT;
    }

    static void nextMode() {
        if (phase == Phase.IDLE) mode = (mode + 1) % 3;
    }

    /** The short name of the mode the key is in. */
    static Component modeName() {
        return Component.translatable("wheel.asterian_astral.teleport." + MODE_KEYS[mode]);
    }

    /** The mode the key is in, as the language file knows it: sight, map or souls. */
    static String modeKey() {
        return MODE_KEYS[mode];
    }

    /** Whether the key has to be held now, to aim. */
    static boolean aims() {
        return phase == Phase.IDLE && mode != MAP;
    }

    static void tick(Minecraft mc, LocalPlayer pl) {
        focusO = focus;
        warpO = warp;
        fovO = fov;
        riseO = rise;
        lookO = look;
        panXO = panX;
        panZO = panZ;
        cineO = cine;
        // picked on the power wheel there is no key to let go of: attack goes, use calls it off
        boolean hands = Pad.latched(KEY_TELEPORT), refused = false;
        if (hands) {
            Pad.takeTriggers();
            if (mc.screen != null || mc.options.keyUse.isDown()) {
                refused = true;
                Pad.release(KEY_TELEPORT);
            } else if (mc.options.keyAttack.isDown() && (phase == Phase.FOCUS && focus >= 0.8F && target != null || phase == Phase.SOULS && chosen != null)) {
                Pad.release(KEY_TELEPORT);
            }
        }
        boolean down = Pad.down(KEY_TELEPORT) && mc.screen == null;
        boolean pressed = false;
        while (Pad.clicked(KEY_TELEPORT)) pressed = true;
        if (!down) cycled = false;
        boolean next = false;
        while (KEY_MODE.consumeClick()) next = true;
        if (pressed && switches(pl)) next = true;
        if (next && phase == Phase.IDLE) {
            nextMode();
            cycled = true;
            pressed = false;
            mc.gui.setOverlayMessage(Component.translatable("message.asterian_astral.tp.mode",
                    Component.translatable("message.asterian_astral.tp.mode." + MODE_KEYS[mode])).withStyle(st -> st.withColor(0xC9B6FF)), false);
        }
        phaseTick++;
        switch (phase) {
            case IDLE -> {
                if (pressed && !cycled && AstralConfig.TELEPORT.get()) {
                    // the cast begins with the focus, so letting go only waits for what is left of it
                    if (mode == SIGHT) {
                        setPhase(Phase.FOCUS);
                        send(Teleport.CHARGE);
                    } else if (mode == MAP) {
                        send(Teleport.CHARGE); // the cast plays on your body below while you pick from the sky
                        riseTarget = RISE;
                        panX = panZ = panXO = panZO = 0.0;
                        pickTarget = null;
                        setPhase(Phase.ASCEND);
                        askSouls(pl.level());
                    } else {
                        setPhase(Phase.SOULS);
                        send(Teleport.CHARGE);
                        askSouls(pl.level());
                    }
                }
                focus = Math.max(0.0F, focus - 0.2F);
                comeDown(); // never leave the view hanging away from the body
            }
            case FOCUS -> {
                focus = Math.min(1.0F, focus + 1.0F / 12.0F);
                target = sightTarget(mc, pl);
                if (target != null && phaseTick % 2 == 0) marker(mc, target);
                if (!down) {
                    if (!refused && focus >= 0.8F && target != null) {
                        AstralNetwork.sendToServer(new AstralNetwork.TeleportPayload(Teleport.SIGHT, target.x, target.y, target.z, null));
                        setPhase(Phase.CAST);
                    } else {
                        send(Teleport.CANCEL);
                        setPhase(Phase.IDLE);
                    }
                }
            }
            case SOULS -> {
                focus = Math.min(1.0F, focus + 0.1F);
                askSouls(pl.level());
                chosen = pick(pl);
                if (!down) {
                    if (!refused && chosen != null) {
                        AstralNetwork.sendToServer(new AstralNetwork.TeleportPayload(Teleport.PLAYER, 0, 0, 0, chosen));
                        setPhase(Phase.CAST);
                    } else {
                        send(Teleport.CANCEL);
                        setPhase(Phase.IDLE);
                    }
                }
            }
            case ASCEND -> {
                float t = Math.min(1.0F, phaseTick / (float) ASCEND_TICKS);
                float e = ease(t);
                rise = RISE * e;
                look = e;
                if (t >= 1.0F) {
                    setPhase(Phase.MAP_OPEN);
                    // a world with a roof (the Nether) shows only its ceiling from above, so it always gets the map
                    // and if you are underground already, the underground map is what you want
                    boolean sky = worldView && !pl.level().dimensionType().hasCeiling() && pl.level().canSeeSky(pl.blockPosition().above());
                    mc.setScreen(sky ? new TeleportSkyScreen(pl) : new TeleportMapScreen(pl));
                }
            }
            case MAP_OPEN -> {
                askSouls(pl.level());
                rise += (riseTarget - rise) * 0.25F;
                look = Math.min(1.0F, look + 0.1F);
                if (!(mc.screen instanceof TeleportMapScreen) && !(mc.screen instanceof TeleportSkyScreen)) {
                    send(Teleport.CANCEL);
                    setPhase(Phase.DESCEND); // closed some other way
                }
            }
            case DESCEND -> {
                if (comeDown()) setPhase(Phase.IDLE);
            }
            case CAST -> {
                // a spot was chosen: straight back down into first or third person while the cast plays
                comeDown();
                if (phaseTick > Teleport.SELECT_TICKS + 60) setPhase(Phase.FIZZLE); // no word from the server: let it go
            }
            case WARP_OUT -> {
                comeDown(); // the jump comes soon after the pick, often before the view is all the way down
                if (phaseTick >= Teleport.WARP_TICKS) setPhase(Phase.WAIT);
            }
            case WAIT -> {
                comeDown();
                if (phaseTick > 60) setPhase(Phase.FIZZLE); // no answer: let it go
            }
            case ARRIVE -> {
                comeDown();
                if (phaseTick >= ARRIVE_TICKS) setPhase(Phase.IDLE);
            }
            case FIZZLE -> {
                comeDown();
                if (phaseTick >= 10) {
                    rise = look = 0.0F;
                    panX = panZ = 0.0;
                    setPhase(Phase.IDLE);
                }
            }
        }
        if (hands) {
            if (phase != Phase.FOCUS && phase != Phase.SOULS) Pad.release(KEY_TELEPORT);
            else if (phaseTick % 20 == 0) mc.gui.setOverlayMessage(Component.translatable("message.asterian_astral.tp.aim", Pad.glyph("attack"), Pad.glyph("use")), false);
        }
        // from first person the view stays in your eyes; from third person it swings round to your front, quickly,
        // so it is there while the short cast still plays
        if ((phase == Phase.CAST || phase == Phase.WARP_OUT) && AstralConfig.CAST_CAMERA.get() && !mc.options.getCameraType().isFirstPerson()) {
            cineAge++;
            cine = Math.min(1.0F, cine + (1.0F - cine) * 0.35F + 0.03F);
        } else if (phase == Phase.WAIT || phase == Phase.ARRIVE) {
            cine = cineO = 0.0F; // the cut back hides behind the warp's flash
        } else {
            cine *= 0.6F;
            if (cine < 0.01F) cine = 0.0F;
        }
        shape();
    }

    /** The screen effect and the field of view for the current phase. */
    private static void shape() {
        switch (phase) {
            case FOCUS -> {
                warp = 0.35F * focus;
                fov = 1.0F - 0.12F * focus;
            }
            case SOULS -> {
                warp = 0.12F * focus;
                fov = 1.0F - 0.04F * focus;
            }
            case ASCEND -> {
                float t = Math.min(1.0F, phaseTick / (float) ASCEND_TICKS);
                warp = 0.3F * Mth.sin(t * Mth.PI);
                fov = 1.0F + 0.12F * ease(t);
            }
            case MAP_OPEN -> {
                warp = 0.0F;
                fov = 1.12F;
            }
            case DESCEND -> {
                float t = Math.min(1.0F, phaseTick / (float) DESCEND_TICKS);
                warp = 0.2F * Mth.sin(t * Mth.PI);
                fov = Mth.lerp(ease(t), fovFrom, 1.0F);
            }
            case CAST -> {
                // light gathers at the edges of sight while the body fills with it
                warp += (0.22F - warp) * 0.15F;
                fov += (0.94F - fov) * 0.15F;
            }
            case WARP_OUT -> {
                float t = Math.min(1.0F, phaseTick / (float) Teleport.WARP_TICKS);
                warp = Mth.lerp(t * t, warpFrom, 1.0F);
                fov = Mth.lerp(t * t, fovFrom, 0.55F);
            }
            case WAIT -> {
                warp = 1.0F;
                fov = 0.55F;
            }
            case ARRIVE -> {
                float k = 1.0F - Math.min(1.0F, phaseTick / (float) ARRIVE_TICKS);
                warp = k * k;
                fov = 1.0F + 0.22F * k * k;
            }
            case FIZZLE, IDLE -> {
                warp *= 0.6F;
                if (warp < 0.003F) warp = 0.0F;
                fov += (1.0F - fov) * 0.4F;
                if (Math.abs(fov - 1.0F) < 0.002F) fov = 1.0F;
            }
        }
    }

    /** Brings the view back to the body: height and drift shrink together, the pitch eases back. True once there. */
    private static boolean comeDown() {
        rise = Math.abs(rise) <= 0.6F ? 0.0F : rise * 0.68F;
        panX = Math.abs(panX) <= 0.6 ? 0.0 : panX * 0.68;
        panZ = Math.abs(panZ) <= 0.6 ? 0.0 : panZ * 0.68;
        look = Math.max(0.0F, look - 0.1F);
        return rise == 0.0F && panX == 0.0 && panZ == 0.0 && look == 0.0F;
    }

    // ------------------------------------------------------------------ the sky view's side

    /** Scroll in the sky view: lower or raise the view. */
    static void skyZoom(double amount) {
        riseTarget = Mth.clamp(riseTarget - (float) amount * 8.0F, 20.0F, 160.0F);
    }

    /** Keys held in the sky view: drift over the land, faster the higher you are, never past the teleport's reach. */
    static void skyMove(LocalPlayer pl, double forward, double strafe) {
        if (forward == 0 && strafe == 0) return;
        double speed = 0.5 + rise * 0.025;
        float yaw = pl.getYRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        double rx = -Mth.cos(yaw), rz = -Mth.sin(yaw);
        int r = Teleport.mapRadius();
        panX = Mth.clamp(panX + (fx * forward + rx * strafe) * speed, -r, r);
        panZ = Mth.clamp(panZ + (fz * forward + rz * strafe) * speed, -r, r);
    }

    static void setPickTarget(Vec3 at) {
        pickTarget = at;
    }

    static double lastFov() {
        return lastFov;
    }

    private static float ease(float t) {
        return t * t * (3.0F - 2.0F * t);
    }

    static void reset() {
        phase = Phase.IDLE;
        focus = focusO = warp = warpO = rise = riseO = look = lookO = 0.0F;
        panX = panZ = panXO = panZO = 0.0;
        pickTarget = null;
        cine = cineO = 0.0F;
        fov = fovO = 1.0F;
        souls = List.of();
        chosen = null;
        target = null;
    }

    // ------------------------------------------------------------------ the map's side

    static void mapChosen(Vec3 at) {
        AstralNetwork.sendToServer(new AstralNetwork.TeleportPayload(Teleport.MAP, at.x, at.y, at.z, null));
        setPhase(Phase.CAST);
    }

    static void mapCancelled() {
        if (phase == Phase.MAP_OPEN) {
            send(Teleport.CANCEL);
            setPhase(Phase.DESCEND);
        }
    }

    // ------------------------------------------------------------------ sight

    /** Where you would land, focusing on the crosshair: on top of what you look at, or beside it; null if nothing is in reach. */
    private static Vec3 sightTarget(Minecraft mc, LocalPlayer pl) {
        Level level = pl.level();
        Vec3 eye = pl.getEyePosition();
        Vec3 end = eye.add(pl.getViewVector(1.0F).scale(AstralConfig.TP_SIGHT_RANGE.get() * Skill.growth(ClientTelekinesis.level()) * SkillTree.clientTimes(SkillTree.Star.FARSIGHT, 1.4)));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pl));
        return standOn(level, hit, pl);
    }

    /** Where you would stand for a ray that hit the world: on top of the block, or beside it if it hit a wall; null if nowhere. */
    static Vec3 standOn(Level level, BlockHitResult hit, LocalPlayer pl) {
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        BlockPos stand = hit.getDirection() == Direction.UP ? hit.getBlockPos().above() : hit.getBlockPos().relative(hit.getDirection());
        for (int dy = 0; dy >= -4; dy--) {
            if (standable(level, stand.offset(0, dy, 0))) return Vec3.atBottomCenterOf(stand.offset(0, dy, 0));
        }
        for (int dy = 1; dy <= 2; dy++) {
            if (standable(level, stand.offset(0, dy, 0))) return Vec3.atBottomCenterOf(stand.offset(0, dy, 0));
        }
        return AstralRegistry.phases(pl) ? Vec3.atBottomCenterOf(stand) : null;
    }

    static boolean empty(Level level, BlockPos b) {
        return level.getBlockState(b).getCollisionShape(level, b).isEmpty();
    }

    static boolean standable(Level level, BlockPos b) {
        return empty(level, b) && empty(level, b.above()) && !empty(level, b.below());
    }

    private static void marker(Minecraft mc, Vec3 at) {
        if (mc.level == null) return;
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3 + mc.level.getGameTime() * 0.15;
            GlitterFx.spawn(at.x + Math.cos(a) * 0.45, at.y + 0.05, at.z + Math.sin(a) * 0.45, 0.0, 0.03, 0.0, 0.035F, 18, 0.75F, 0.62F, 1.0F, 0.5F);
        }
    }

    /** A glowing frame where the jump will land. */
    static void renderMarker(PoseStack ps, Camera cam, float pt) {
        Vec3 at = phase == Phase.FOCUS ? target : phase == Phase.MAP_OPEN ? pickTarget : null;
        if (at == null) return;
        Minecraft mc = Minecraft.getInstance();
        float f = phase == Phase.FOCUS ? Mth.lerp(pt, focusO, focus) : 1.0F;
        // from high in the sky a one-block column would vanish: it grows with the distance
        double scale = Math.max(1.0, at.distanceTo(cam.getPosition()) / 30.0);
        ClientFx.marker(ps, cam, at, scale, f, mc.level != null ? mc.level.getGameTime() + pt : 0.0F);
    }

    // ------------------------------------------------------------------ souls

    private static boolean sameWorld(AstralNetwork.Soul s, LocalPlayer pl) {
        return s.dim().equals(pl.level().dimension().location().toString());
    }

    private static Vec3 posOf(AstralNetwork.Soul s, LocalPlayer pl) {
        // close by, the client knows exactly where they are
        var near = pl.level().getPlayerByUUID(s.id());
        return near != null ? near.position() : new Vec3(s.x(), s.y(), s.z());
    }

    /** The soul nearest the crosshair, within a few degrees of it. */
    private static UUID pick(LocalPlayer pl) {
        Vec3 eye = pl.getEyePosition();
        Vec3 look = pl.getViewVector(1.0F);
        UUID best = null;
        double bestAngle = Math.toRadians(9.0);
        for (AstralNetwork.Soul s : souls) {
            if (!sameWorld(s, pl)) continue;
            Vec3 d = posOf(s, pl).add(0, 1.0, 0).subtract(eye).normalize();
            double angle = Math.acos(Mth.clamp(d.dot(look), -1.0, 1.0));
            if (angle < bestAngle) {
                bestAngle = angle;
                best = s.id();
            }
        }
        return best;
    }

    static ResourceLocation skinOf(UUID id) {
        var conn = Minecraft.getInstance().getConnection();
        PlayerInfo info = conn == null ? null : conn.getPlayerInfo(id);
        return info != null ? info.getSkin().texture() : DefaultPlayerSkin.get(id).texture();
    }

    // ------------------------------------------------------------------ hud

    static void renderHud(GuiGraphics g, float pt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer pl = mc.player;
        if (pl == null) return;
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();
        if (phase == Phase.FOCUS) {
            Component line;
            int color;
            if (target == null) {
                line = Component.translatable("hud.asterian_astral.tp.no_target");
                color = 0xFFFFCCB8;
            } else {
                double dist = target.distanceTo(pl.position());
                line = Component.translatable("hud.asterian_astral.tp.target", Math.round(dist), costText(pl, dist));
                color = 0xD9CCFF;
            }
            g.drawString(font, line, (w - font.width(line)) / 2, h / 2 + 12, color, true);
        } else if (phase == Phase.SOULS) {
            drawSouls(g, mc, pl, font, w, h, pt);
        }
    }

    static String costText(LocalPlayer pl, double dist) {
        if (pl.isCreative()) return "0";
        return String.valueOf(Math.round(Teleport.cost(dist) * AstralConfig.TK_COST.get() * SkillTree.clientTimes(SkillTree.Star.STEP, 0.75) * SkillTree.clientTimes(SkillTree.Star.THRIFT, 0.85)));
    }

    private static void drawSouls(GuiGraphics g, Minecraft mc, LocalPlayer pl, Font font, int w, int h, float pt) {
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 f = Vec3.directionFromRotation(cam.getXRot(), cam.getYRot());
        float yaw = cam.getYRot() * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        Vec3 up = right.cross(f);
        double t = Math.tan(Math.toRadians(lastFov) / 2.0);
        double aspect = w / (double) h;
        List<AstralNetwork.Soul> elsewhere = new ArrayList<>();
        if (souls.isEmpty()) {
            Component none = Component.translatable("hud.asterian_astral.tp.no_souls");
            g.drawString(font, none, (w - font.width(none)) / 2, h / 2 + 12, 0xFFB8A8D8, true);
        }
        for (AstralNetwork.Soul s : souls) {
            if (!sameWorld(s, pl)) {
                elsewhere.add(s);
                continue;
            }
            Vec3 pos = posOf(s, pl).add(0, 2.2, 0);
            Vec3 rel = pos.subtract(cam.getPosition());
            double z = rel.dot(f), x = rel.dot(right), y = rel.dot(up);
            double sx, sy;
            boolean edge;
            if (z > 0.1 && Math.abs(x / (z * t * aspect)) <= 0.95 && Math.abs(y / (z * t)) <= 0.9) {
                sx = x / (z * t * aspect);
                sy = y / (z * t);
                edge = false;
            } else {
                // off screen: pinned to the edge, toward them
                double ax = x, ay = y;
                if (z < 0 && Math.abs(ax) < 1.0E-3 && Math.abs(ay) < 1.0E-3) ay = -1;
                double len = Math.max(Math.abs(ax) / 0.92, Math.abs(ay) / 0.85);
                sx = ax / len;
                sy = ay / len;
                edge = true;
            }
            int px = (int) ((sx * 0.5 + 0.5) * w), py = (int) ((0.5 - sy * 0.5) * h);
            boolean sel = s.id().equals(chosen);
            int size = sel ? 16 : edge ? 8 : 12;
            if (sel) g.fill(px - size / 2 - 2, py - size / 2 - 2, px + size / 2 + 2, py + size / 2 + 2, 0xC0B89CFF);
            RenderSystem.enableBlend();
            PlayerFaceRenderer.draw(g, skinOf(s.id()), px - size / 2, py - size / 2, size);
            RenderSystem.disableBlend();
            double dist = pl.position().distanceTo(pos.subtract(0, 2.2, 0));
            String label = s.name() + "  " + Math.round(dist) + " m";
            int lw = font.width(label);
            int ly = py + size / 2 + 3;
            g.drawString(font, label, Mth.clamp(px - lw / 2, 2, w - lw - 2), Mth.clamp(ly, 2, h - 10), sel ? 0xFFFFFFFF : 0xFFCFC4F0, true);
            if (sel) {
                String cost = Component.translatable("hud.asterian_astral.tp.cost", costText(pl, dist)).getString();
                g.drawString(font, cost, Mth.clamp(px - font.width(cost) / 2, 2, w - 2), Mth.clamp(ly + 10, 2, h - 10), 0xFFB8A8FF, true);
            }
        }
        int y = h - 60;
        for (AstralNetwork.Soul s : elsewhere) {
            String dim = s.dim().contains(":") ? s.dim().substring(s.dim().indexOf(':') + 1).replace('_', ' ') : s.dim();
            PlayerFaceRenderer.draw(g, skinOf(s.id()), 6, y, 8);
            g.drawString(font, s.name() + "  (" + dim + ")", 18, y, 0xFF8F86A8, true);
            y -= 11;
        }
    }

    // ------------------------------------------------------------------ what the rest of the client reads

    static void recordFov(double degrees) {
        lastFov = degrees;
    }

    static boolean active() {
        return phase != Phase.IDLE || warp > 0.0F;
    }

    static float warp(float pt) {
        return Mth.lerp(pt, warpO, warp);
    }

    static float fovScale(float pt) {
        return Mth.lerp(pt, fovO, fov);
    }

    /** How far the view has risen above the local player, for the sky map. */
    public static float cameraRise(Entity e, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (e != mc.player) return 0.0F;
        return Mth.lerp(pt, riseO, rise);
    }

    /** Where the camera watches your cast from, blended in from wherever it was; null while it isn't. */
    public static Vec3 cineCamera(Entity e, float pt, Vec3 from) {
        Minecraft mc = Minecraft.getInstance();
        if (e != mc.player || mc.level == null || (cine == 0.0F && cineO == 0.0F)) return null;
        float k = Mth.lerp(pt, cineO, cine);
        if (k <= 0.001F) return null;
        float age = cineAge + pt;
        Vec3 focus = e.getPosition(pt).add(0, 1.05, 0);
        // in front of you and a little to the side, drifting slowly round and in
        double ang = Math.toRadians(cineYaw + 38.0 - age * 0.4);
        double dist = 4.4 - 0.9 * ease(Math.min(1.0F, age / 80.0F));
        Vec3 want = focus.add(-Math.sin(ang) * dist, 0.45, Math.cos(ang) * dist);
        BlockHitResult hit = mc.level.clip(new ClipContext(focus, want, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        if (hit.getType() != HitResult.Type.MISS) want = focus.add(hit.getLocation().subtract(focus).scale(0.85));
        cineFocus = focus;
        return from.lerp(want, ease(k));
    }

    /** How far the view has swung out to watch the cast, eased. */
    public static float cineBlend(float pt) {
        return ease(Mth.lerp(pt, cineO, cine));
    }

    static Vec3 cineFocus() {
        return cineFocus;
    }

    /** Where the view sits relative to the local player: risen for the sky, and drifted over the land in the sky view. */
    public static Vec3 cameraOffset(Entity e, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (e != mc.player || (rise == 0.0F && riseO == 0.0F && panX == 0.0 && panXO == 0.0 && panZ == 0.0 && panZO == 0.0)) return Vec3.ZERO;
        return new Vec3(Mth.lerp(pt, panXO, panX), Mth.lerp(pt, riseO, rise), Mth.lerp(pt, panZO, panZ));
    }

    /** The view has left your head for the sky: no first-person hand. */
    static boolean viewRaised() {
        return Math.max(rise, riseO) > SHOW_SELF_ABOVE || Math.max(cine, cineO) > 0.05F;
    }

    /** The sky view or the cast camera has the view: a front-facing (mirrored) third person would turn it the wrong way. */
    public static boolean ownsView() {
        return look > 0.0F || lookO > 0.0F || cine > 0.0F || cineO > 0.0F;
    }

    /** 0..1: how far the view has turned to look straight down. */
    static float lookDown(float pt) {
        return Mth.lerp(pt, lookO, look);
    }

    static int mode() {
        return mode;
    }

    private ClientTeleport() {}
}
