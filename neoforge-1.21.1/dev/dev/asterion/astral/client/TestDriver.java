package dev.asterion.astral.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.asterion.astral.AstralProjection;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Drives the test instance from a file, for testing (tools/TESTING.md). Only "build.sh test" builds it in; no other jar has it. */
@EventBusSubscriber(modid = "asterian_astral", value = Dist.CLIENT)
public final class TestDriver {
    private static final ArrayDeque<String> Q = new ArrayDeque<>();
    private static int wait, holdLeft;
    private static KeyMapping held;
    private static String shot;
    private static long frames, t0;
    private static int traceLeft, turnLeft, dropLeft;
    private static String dropName = "", dropLast = "";
    private static float turnBy;
    private static final StringBuilder TRACE = new StringBuilder();

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        try {
            Path f = mc.gameDirectory.toPath().resolve("astral_test.txt");
            if (Files.exists(f)) {
                Q.addAll(Files.readAllLines(f));
                Files.delete(f);
            }
        } catch (Exception ex) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        TestBot.tick(mc);
        if (turnLeft > 0) {
            turnLeft--;
            mc.player.setYRot(mc.player.getYRot() + turnBy);
        }
        if (traceLeft > 0) {
            float[] v = TkFlight.probe(mc.player, 1.0F);
            if (v != null) TRACE.append(String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f,%.3f%n", v[0], v[1], v[2], v[3]));
            if (--traceLeft == 0) {
                try {
                    Files.writeString(mc.gameDirectory.toPath().resolve("astral_trace.csv"), TRACE.toString());
                } catch (java.io.IOException ex) {
                    AstralProjection.LOG.warn("DBG no trace", ex);
                }
                AstralProjection.LOG.info("DBG traced");
            }
        }
        if (dropLeft > 0) {
            dropLeft--;
            var pl = mc.player;
            var sp = mc.getSingleplayerServer() == null ? null : mc.getSingleplayerServer().getPlayerList().getPlayer(pl.getUUID());
            boolean cf = (ClientTelekinesis.localFlags() & dev.asterion.astral.Telekinesis.F_GLIDE) != 0, sf = sp != null && dev.asterion.astral.Telekinesis.isGliding(sp);
            String now = String.format("client glide=%s flag=%s ground=%s flying=%s | server glide=%s ground=%s flying=%s pose=%s", TkFlight.isGliding(pl), cf, pl.onGround(), pl.getAbilities().flying, sf,
                    sp != null && sp.onGround(), sp != null && sp.getAbilities().flying, cpmPose(pl));
            // a line whenever something changes, and every ten ticks
            if (!now.equals(dropLast) || dropLeft % 10 == 0)
                AstralProjection.LOG.info("DBG drop {} t-{} y={} vy={} fall={}/{} {}", dropName, dropLeft, String.format(java.util.Locale.ROOT, "%.2f", pl.getY()), String.format(java.util.Locale.ROOT, "%.3f", pl.getDeltaMovement().y),
                        String.format(java.util.Locale.ROOT, "%.1f", pl.fallDistance), String.format(java.util.Locale.ROOT, "%.1f", sp == null ? 0.0F : sp.fallDistance), now);
            dropLast = now;
        }
        if (held != null && --holdLeft <= 0) {
            held.setDown(false);
            held = null;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        while (!Q.isEmpty() && wait == 0) run(mc, Q.poll().trim());
    }

    /** The pose Customizable Player Models last gave this player, or "-". */
    static String cpmPose(net.minecraft.world.entity.player.Player p) {
        try {
            Class<?> client = Class.forName("com.tom.cpm.client.CustomPlayerModelsClient");
            Object manager = client.getField("manager").get(client.getField("INSTANCE").get(null));
            Field f = Class.forName("com.tom.cpm.shared.model.RenderManager").getDeclaredField("loader");
            f.setAccessible(true);
            Object loader = f.get(manager), who = loader.getClass().getMethod("loadPlayer", Object.class, String.class).invoke(loader, p.getGameProfile(), "player");
            if (who == null) return "none";
            Object state = Class.forName("com.tom.cpm.shared.config.Player").getField("persistentState").get(who);
            Object pose = state.getClass().getField("currentPose").get(state), was = state.getClass().getField("localState").get(state);
            return pose + (was.getClass().getField("creativeFlying").getBoolean(was) ? "+flies" : "");
        } catch (ReflectiveOperationException | LinkageError none) {
            return "-";
        }
    }

    private static void run(Minecraft mc, String line) {
        if (line.isEmpty()) return;
        String[] a = line.split(" ", 2);
        String rest = a.length > 1 ? a[1] : "";
        try {
            switch (a[0]) {
                case "wait" -> wait = Integer.parseInt(rest);
                case "trace" -> {
                    TRACE.setLength(0);
                    traceLeft = Integer.parseInt(rest);
                }
                case "turn" -> {
                    String[] v = rest.split(" ");
                    turnBy = Float.parseFloat(v[0]);
                    turnLeft = Integer.parseInt(v[1]);
                }
                case "down", "up" -> {
                    KeyMapping k = find(mc, rest);
                    if (k != null) k.setDown(a[0].equals("down"));
                }
                case "fly" -> {
                    boolean on = (ClientTelekinesis.localFlags() & dev.asterion.astral.Telekinesis.F_FLIGHT) != 0;
                    if (on != rest.equals("on")) run(mc, "key flight");
                }
                case "respawn" -> {
                    mc.player.respawn();
                    mc.setScreen(null);
                }
                case "pad" -> TestPad.run(mc, rest);
                case "say" -> AstralProjection.LOG.info("DBG == {}", rest);
                case "close" -> mc.setScreen(null);
                case "cam" -> {
                    CameraType was = mc.options.getCameraType();
                    mc.options.setCameraType(CameraType.values()[Integer.parseInt(rest)]);
                    if (was.isFirstPerson() != mc.options.getCameraType().isFirstPerson())
                        mc.gameRenderer.checkEntityPostEffect(mc.options.getCameraType().isFirstPerson() ? mc.getCameraEntity() : null);
                }
                case "look" -> {
                    String[] v = rest.split(" ");
                    mc.player.setYRot(Float.parseFloat(v[0]));
                    mc.player.setXRot(Float.parseFloat(v[1]));
                }
                case "cmd" -> mc.player.connection.sendCommand(rest);
                case "key" -> {
                    KeyMapping k = find(mc, rest);
                    if (k != null) {
                        k.setDown(true);
                        Field c = KeyMapping.class.getDeclaredField("clickCount");
                        c.setAccessible(true);
                        c.setInt(k, 1);
                        held = k;
                        holdLeft = 2;
                        wait = 3;
                    }
                }
                case "hold" -> {
                    String[] v = rest.split(" ");
                    KeyMapping k = find(mc, v[0]);
                    if (k != null) {
                        k.setDown(true);
                        held = k;
                        holdLeft = Integer.parseInt(v[1]);
                        wait = holdLeft + 1;
                    }
                }
                case "tk" -> {
                    String[] v = rest.split(" ");
                    net.neoforged.neoforge.network.PacketDistributor.sendToServer(new dev.asterion.astral.AstralNetwork.TkPayload(Integer.parseInt(v[0]), Float.parseFloat(v[1])));
                }
                case "bot" -> TestBot.run(mc, rest);
                case "who" -> TestBot.look(mc);
                case "defaults" -> {
                    for (KeyMapping k : mc.options.keyMappings) if (k.getName().contains("astral"))
                        AstralProjection.LOG.info("DBG key {} = {} {}", net.minecraft.network.chat.Component.translatable(k.getName()).getString(), k.getDefaultKeyModifier(), k.getDefaultKey().getName());
                }
                case "count" -> {
                    // x0 y0 z0 x1 y1 z1 text: blocks standing in that box, what is about it, and the hole setting as saved
                    String[] v = rest.split(" ", 7);
                    int[] b = new int[6];
                    for (int i = 0; i < 6; i++) b[i] = Integer.parseInt(v[i]);
                    var lv = mc.getSingleplayerServer().getLevel(mc.level.dimension());
                    int blocks = 0;
                    for (var pos : net.minecraft.core.BlockPos.betweenClosed(b[0], b[1], b[2], b[3], b[4], b[5])) if (!lv.getBlockState(pos).isAir()) blocks++;
                    java.util.Map<String, Integer> about = new java.util.TreeMap<>();
                    for (var en : lv.getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(b[0], b[1], b[2], b[3], b[4], b[5]).inflate(12.0)))
                        about.merge(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(en.getType()).getPath(), 1, Integer::sum);
                    String saved = "?";
                    for (String l : java.nio.file.Files.readAllLines(mc.gameDirectory.toPath().resolve("config/asterian_astral-client.toml"))) if (l.contains("blackHoleTakesBlocks")) saved = l.trim();
                    AstralProjection.LOG.info("DBG count {}: blocks={} {} [{}]", v[6], blocks, about, saved);
                }
                case "focus" -> {
                    // fills the focus pool, however much it was
                    Field f = dev.asterion.astral.Telekinesis.class.getDeclaredField("STATES");
                    f.setAccessible(true);
                    Object st = ((java.util.Map<?, ?>) f.get(null)).get(mc.player.getUUID());
                    Field v = st.getClass().getDeclaredField("focus");
                    v.setAccessible(true);
                    v.setFloat(st, 100.0F);
                }
                case "grim" -> {
                    // "grim" opens the grimoire as if the key were held, "grim off" closes it; "grim shut" / "grim open" / "grim gone" / "grim free"
                    // set the floating book whatever you do
                    KeyMapping k = ClientPowers.KEY_WHEEL;
                    switch (rest) {
                        case "off" -> {
                            mc.setScreen(null);
                            k.setKey(k.getDefaultKey());
                        }
                        case "release" -> k.setKey(k.getDefaultKey());
                        case "shut" -> GrimoireLayer.forced = 1;
                        case "open" -> GrimoireLayer.forced = 2;
                        case "gone" -> GrimoireLayer.forced = 0;
                        case "free" -> GrimoireLayer.forced = -1;
                        default -> {
                            k.setKey(com.mojang.blaze3d.platform.InputConstants.Type.SCANCODE.getOrCreate(41));
                            mc.setScreen(new GrimoireScreen());
                        }
                    }
                }
                case "flags" -> AstralProjection.LOG.info("DBG flags {}: {} screen={} others={}", rest, ClientTelekinesis.localFlags(), mc.screen == null ? "none" : mc.screen.getClass().getSimpleName(),
                        mc.level.players().stream().filter(o -> o != mc.player).map(o -> o.getName().getString() + "=" + ClientTelekinesis.flags(o.getUUID())).toList());
                case "pos" -> AstralProjection.LOG.info("DBG pos {}: {} {} {}", rest, String.format(java.util.Locale.ROOT, "%.2f", mc.player.getX()), String.format(java.util.Locale.ROOT, "%.2f", mc.player.getY()), String.format(java.util.Locale.ROOT, "%.2f", mc.player.getZ()));
                case "cast" -> {
                    // what picking a sigil in the grimoire does: the key is pressed and held for you (keys on Shift included)
                    KeyMapping k = find(mc, rest);
                    if (k != null) Pad.press(k, false, true);
                }
                case "astral" -> AstralProjection.LOG.info("DBG astral {}: out={} pocket={} charging={}", rest, ClientAstral.isLocalAstral(), ClientPocket.inside(), ClientAstral.isCharging());
                case "clickdown" -> {
                    // a press that stays down until "up": for keys that begin on the press and act on letting go
                    KeyMapping k = find(mc, rest);
                    if (k != null) {
                        k.setDown(true);
                        Field c = KeyMapping.class.getDeclaredField("clickCount");
                        c.setAccessible(true);
                        c.setInt(k, 1);
                    }
                }
                case "rec" -> TestFilm.rec(mc, rest);
                case "chat" -> mc.gui.getChat().clearMessages(false);
                case "view" -> TestFilm.view(mc, rest);
                case "hud" -> mc.options.hideGui = rest.equals("off");
                case "click" -> {
                    // dx dy [button]: a click on the open screen, so far from its middle
                    String[] v = rest.split(" ");
                    double x = mc.getWindow().getGuiScaledWidth() / 2.0 + Double.parseDouble(v[0]), y = mc.getWindow().getGuiScaledHeight() / 2.0 + Double.parseDouble(v[1]);
                    if (mc.screen != null) mc.screen.mouseClicked(x, y, v.length > 2 ? Integer.parseInt(v[2]) : 0);
                }
                case "type" -> {
                    // types the rest of the line into the open screen; "press <GLFW key code>" presses one key there
                    if (mc.screen != null) for (char c : rest.toCharArray()) mc.screen.charTyped(c, 0);
                }
                case "press" -> {
                    if (mc.screen != null) mc.screen.keyPressed(Integer.parseInt(rest), 0, 0);
                }
                case "mouse" -> {
                    // the pointer, so far from the middle of the screen
                    String[] v = rest.split(" ");
                    double gs = mc.getWindow().getGuiScale();
                    double[] at = {(mc.getWindow().getGuiScaledWidth() / 2.0 + Double.parseDouble(v[0])) * gs, (mc.getWindow().getGuiScaledHeight() / 2.0 + Double.parseDouble(v[1])) * gs};
                    String[] names = {"xpos", "ypos"};
                    for (int i = 0; i < 2; i++) {
                        Field f = net.minecraft.client.MouseHandler.class.getDeclaredField(names[i]);
                        f.setAccessible(true);
                        f.setDouble(mc.mouseHandler, at[i]);
                    }
                }
                case "pick" -> {
                    // lets go of the open wheel over what the pointer is on
                    if (mc.screen instanceof PowerWheelScreen w) w.mouseClicked(0, 0, 0);
                    if (mc.screen instanceof GrimoireScreen w) w.mouseClicked(-1000, -1000, 0);
                    ClientPowers.KEY_WHEEL.setKey(ClientPowers.KEY_WHEEL.getDefaultKey());
                }
                case "wheel" -> {
                    // keeps the wheel open for a picture (a scan code counts as held); "wheel off" gives the key back
                    KeyMapping k = ClientPowers.KEY_WHEEL;
                    if (rest.equals("off")) {
                        mc.setScreen(null);
                        k.setKey(k.getDefaultKey());
                    } else {
                        k.setKey(com.mojang.blaze3d.platform.InputConstants.Type.SCANCODE.getOrCreate(41));
                        mc.setScreen(new PowerWheelScreen());
                    }
                }
                case "shifted" -> {
                    // for this session only: puts a key on Shift
                    KeyMapping k = find(mc, rest);
                    if (k != null) k.setKeyModifierAndCode(net.neoforged.neoforge.client.settings.KeyModifier.SHIFT, k.getKey());
                }
                case "keys" -> {
                    StringBuilder b = new StringBuilder();
                    for (KeyMapping k : mc.options.keyMappings) if (k.getName().contains("astral")) b.append(k.getName()).append('=').append(k.saveString()).append("  ");
                    AstralProjection.LOG.info("DBG {}", b);
                }
                case "shot" -> {
                    shot = rest;
                    wait = 3;
                }
                case "uni" -> {
                    for (int p = 1; p < 6000; p++) {
                        if (!org.lwjgl.opengl.GL20.glIsProgram(p)) continue;
                        int far = org.lwjgl.opengl.GL20.glGetUniformLocation(p, "far"), pi = org.lwjgl.opengl.GL20.glGetUniformLocation(p, "iris_ProjMatInverse");
                        int gpi = org.lwjgl.opengl.GL20.glGetUniformLocation(p, "gbufferProjectionInverse"), off = org.lwjgl.opengl.GL20.glGetUniformLocation(p, "u_RegionOffset");
                        if (off < 0 || far < 0) continue;
                        float[] m = new float[16], n = new float[16];
                        if (gpi >= 0) org.lwjgl.opengl.GL20.glGetUniformfv(p, gpi, m);
                        if (pi >= 0) org.lwjgl.opengl.GL20.glGetUniformfv(p, pi, n);
                        AstralProjection.LOG.info("DBG prog {} far={} gpi={} pi={}", p, org.lwjgl.opengl.GL20.glGetUniformf(p, far), java.util.Arrays.toString(m), java.util.Arrays.toString(n));
                    }
                }
                case "snd" -> AstralProjection.LOG.info("DBG snd {} flying={} mayfly={} flags={}", AstralHum.playing(mc), mc.player.getAbilities().flying, mc.player.getAbilities().mayfly, ClientTelekinesis.localFlags());
                case "land" -> {
                    // what is held of the land beyond far rifts, and how clearly each gate near you shows its far side
                    Field l = FarLand.class.getDeclaredField("LAND");
                    l.setAccessible(true);
                    StringBuilder b = new StringBuilder();
                    for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering())
                        if (e instanceof dev.asterion.astral.RiftEntity r) b.append(String.format(java.util.Locale.ROOT, " gate at %.0f shown=%.2f far=%s", r.getX(), RiftView.shown(r), r.farMiddle()));
                    AstralProjection.LOG.info("DBG land {}: held={} fps={} me={}{}", rest, ((java.util.Map<?, ?>) l.get(null)).size(), mc.getFps(), mc.player.blockPosition().toShortString(), b);
                }
                case "drop" -> {
                    String[] v = rest.split(" ");
                    dropLeft = Integer.parseInt(v[0]);
                    dropName = v[1];
                }
                case "poses" -> {
                    for (var p : mc.level.players()) AstralProjection.LOG.info("DBG pose {} {}: {} flags={} ground={}", rest, p.getGameProfile().getName(), cpmPose(p), ClientTelekinesis.flags(p.getUUID()), p.onGround());
                }
                case "fps" -> AstralProjection.LOG.info("DBG fps {}", mc.getFps());
                case "log" -> {
                    PostChain ch = mc.gameRenderer.currentEffect();
                    StringBuilder b = new StringBuilder();
                    for (Field f : AstralFx.class.getDeclaredFields()) {
                        if (f.getType() != float.class && f.getType() != boolean.class) continue;
                        f.setAccessible(true);
                        b.append(f.getName()).append('=').append(f.get(null)).append(' ');
                    }
                    String act = "";
                    for (Field f : GameRenderer.class.getDeclaredFields()) {
                        if (!f.getName().equals("effectActive")) continue;
                        f.setAccessible(true);
                        act = "active=" + f.get(mc.gameRenderer);
                    }
                    AstralProjection.LOG.info("DBG cam={} chain={} {} me={} pos={} | {}", mc.options.getCameraType(), ch == null ? null : ch.getName(), act, ClientAstral.localInfo(), mc.player.position(), b);
                }
                default -> AstralProjection.LOG.info("DBG unknown {}", line);
            }
        } catch (Exception ex) {
            AstralProjection.LOG.warn("DBG failed {}", line, ex);
        }
    }

    static KeyMapping find(Minecraft mc, String part) {
        for (KeyMapping k : mc.options.keyMappings) if (k.getName().endsWith(part)) return k;
        AstralProjection.LOG.info("DBG no key {}", part);
        return null;
    }

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Post e) {
        if (shot == null) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget t = mc.getMainRenderTarget();
        String n = shot;
        shot = null;
        Screenshot.grab(mc.gameDirectory, "zz_" + n + ".png", t, c -> AstralProjection.LOG.info("DBG shot {}", n));
    }

    private TestDriver() {}
}
