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
import dev.asterion.astral.fabric.api.distmarker.Dist;
import dev.asterion.astral.fabric.bus.api.SubscribeEvent;
import dev.asterion.astral.fabric.fml.common.EventBusSubscriber;
import dev.asterion.astral.fabric.neoforge.client.event.ClientTickEvent;
import dev.asterion.astral.fabric.neoforge.client.event.RenderFrameEvent;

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
    private static final java.util.ArrayDeque<double[]> SWEEPS = new java.util.ArrayDeque<>();
    private static long sweepAt;
    private static int aimLeft;
    private static final StringBuilder AIM = new StringBuilder();
    private static final StringBuilder TRACE = new StringBuilder();

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            // a mod's own notice may come before the title: after a while the world is made from whatever stands there
            boolean title = mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen;
            if (++idle % 200 == 0) AstralProjection.LOG.info("DBG waiting on {} overlay {}", mc.screen == null ? "none" : mc.screen.getClass().getName(), mc.getOverlay() == null ? "none" : mc.getOverlay().getClass().getName());
            if (title || idle > 300 && mc.getOverlay() == null && !(mc.screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen)) freshWorld(mc);
        } else idle = 0;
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
        if (aimLeft > 0) {
            // how far the way you fly is off the way you look, in degrees, tick by tick
            net.minecraft.world.phys.Vec3 way = new net.minecraft.world.phys.Vec3(mc.player.getX() - mc.player.xo, mc.player.getY() - mc.player.yo, mc.player.getZ() - mc.player.zo);
            AIM.append(Math.round(Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, way.normalize().dot(mc.player.getLookAngle()))))))).append('@').append(Math.round(way.length() * 10.0));
            // and how far the streaks are off the way you fly
            if (Mantle.stream != null) AIM.append('/').append(Math.round(Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, way.normalize().dot(Mantle.stream)))))));
            // and the far end of the streaks off the way you look: + when it runs ahead of the turn, - when it trails
            if (Mantle.far != null && Mantle.stream != null) {
                net.minecraft.world.phys.Vec3 look = mc.player.getLookAngle(), out = look.subtract(Mantle.stream);
                double off = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, look.dot(Mantle.far)))));
                AIM.append('/').append(Math.round(Mantle.far.subtract(look).dot(out) < 0.0 ? -off : off));
            }
            AIM.append(' ');
            if (--aimLeft == 0) {
                AstralProjection.LOG.info("DBG aim {}", AIM);
                AIM.setLength(0);
            }
        }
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

    /**
     * On the title screen: makes the new, empty test world named in astral_test_world.txt ("name seed"), so that testing never
     * opens a world somebody plays in. A name that exists already is refused, unless "again" follows it (a test world of ours).
     */
    private static int idle;

    private static void freshWorld(Minecraft mc) {
        Path f = mc.gameDirectory.toPath().resolve("astral_test_world.txt");
        if (!Files.exists(f)) return;
        try {
            String[] v = Files.readString(f).trim().split("\\s+");
            Files.delete(f);
            if (!v[0].startsWith("AstralThrowaway")) {
                AstralProjection.LOG.warn("DBG world {} refused: test worlds are named AstralThrowaway...", v[0]);
                return;
            }
            if (mc.getLevelSource().levelExists(v[0])) {
                if (v.length > 2 && v[2].equals("again")) mc.createWorldOpenFlows().openWorld(v[0], () -> { });
                else AstralProjection.LOG.warn("DBG world {} exists already", v[0]);
                return;
            }
            var settings = new net.minecraft.world.level.LevelSettings(v[0], net.minecraft.world.level.GameType.CREATIVE, false, net.minecraft.world.Difficulty.NORMAL, true,
                    new net.minecraft.world.level.GameRules(), net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(v[0], settings, new net.minecraft.world.level.levelgen.WorldOptions(Long.parseLong(v[1]), true, false),
                    net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions, mc.screen);
            AstralProjection.LOG.info("DBG world {} made", v[0]);
        } catch (Exception ex) {
            AstralProjection.LOG.warn("DBG no test world", ex);
        }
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
                case "sweep" -> {
                    // mouse yaw pitch ms; yaw pitch ms; ... : a hand moving a mouse, frame by frame, quick in the middle of each sweep
                    for (String one : rest.split(";")) {
                        String[] v = one.trim().split(" ");
                        SWEEPS.add(new double[] {Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2]) * 1.0E6, 0.0});
                    }
                }
                case "modmenu" -> {
                    // Fabric: the list of mods, or (with a mod's id) what its settings button opens
                    Class<?> c = Class.forName(rest.isEmpty() ? "com.terraformersmc.modmenu.gui.ModsScreen" : "com.terraformersmc.modmenu.ModMenu");
                    Object o = null;
                    if (rest.isEmpty()) o = c.getConstructors()[0].newInstance(mc.screen);
                    else for (java.lang.reflect.Method m : c.getMethods()) if (m.getName().equals("getConfigScreen")) o = m.invoke(null, rest, mc.screen);
                    AstralProjection.LOG.info("DBG modmenu {} opens {}", rest, o == null ? "nothing" : o.getClass().getName());
                    if (o != null) mc.setScreen((net.minecraft.client.gui.screens.Screen) o);
                }
                case "config" -> AstralProjection.LOG.info("DBG config flightEffects={} shake={} range={}", dev.asterion.astral.AstralConfig.FLIGHT_EFFECTS.get(), dev.asterion.astral.AstralConfig.SCREEN_SHAKE.get(), dev.asterion.astral.AstralConfig.MAX_RANGE.get());
                case "page" -> {
                    // Fabric: a page of the settings screen, such as asterian_astral.visuals (empty: only tells which one is open)
                    if (!rest.isEmpty()) {
                        Class<?> c = Class.forName("me.fzzyhmstrs.fzzy_config.api.ConfigApiJava");
                        for (java.lang.reflect.Method m : c.getMethods()) if (m.getName().equals("openScreen") && m.getParameterCount() == 1) m.invoke(java.lang.reflect.Modifier.isStatic(m.getModifiers()) ? null : c.getField("INSTANCE").get(null), rest);
                    }
                    AstralProjection.LOG.info("DBG page {}", mc.screen == null ? "none" : mc.screen.getTitle().getString());
                }
                case "booms" -> AstralProjection.LOG.info("DBG booms {}", SonicFx.booms);
                case "aim" -> aimLeft = Integer.parseInt(rest);
                case "turn" -> {
                    String[] v = rest.split(" ");
                    turnBy = Float.parseFloat(v[0]);
                    turnLeft = Integer.parseInt(v[1]);
                }
                case "down", "up" -> {
                    KeyMapping k = find(mc, rest);
                    if (k != null) k.setDown(a[0].equals("down"));
                }
                case "holes" -> ClientHoles.ready(rest.equals("on"));
                case "hole" -> {
                    StringBuilder b = new StringBuilder();
                    for (dev.asterion.astral.BlackHoleEntity h : mc.level.getEntitiesOfClass(dev.asterion.astral.BlackHoleEntity.class, mc.player.getBoundingBox().inflate(500.0)))
                        b.append(String.format(java.util.Locale.ROOT, " [#%d phase %d charge %.2f blast %.0f size %.2f at %.0f away, %.1f %.1f %.1f]", h.getId(), h.phase(), h.charge(), h.blast(), h.size(), h.distanceTo(mc.player), h.getX(), h.getY(), h.getZ()));
                    AstralProjection.LOG.info("DBG hole {}: mine={}{} fps {}", rest, ClientHoles.mine() != null, b, mc.getFps());
                }
                case "fly" -> {
                    boolean on = (ClientTelekinesis.localFlags() & dev.asterion.astral.Telekinesis.F_FLIGHT) != 0;
                    if (on != rest.equals("on")) run(mc, "key flight");
                }
                case "calm" -> {
                    // whatever an earlier scene left on: blocks in orbit fall, flight and shield end
                    int f = ClientTelekinesis.localFlags();
                    int[][] on = {{dev.asterion.astral.Telekinesis.F_ACTIVE, dev.asterion.astral.Telekinesis.MODE}, {dev.asterion.astral.Telekinesis.F_SHIELD, dev.asterion.astral.Telekinesis.SHIELD}, {dev.asterion.astral.Telekinesis.F_FLIGHT, dev.asterion.astral.Telekinesis.FLIGHT}};
                    for (int[] o : on) if ((f & o[0]) != 0) run(mc, "tk " + o[1] + " 0");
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
                        Field c = KeyMapping.class.getDeclaredField("field_1661");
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
                    dev.asterion.astral.fabric.neoforge.network.PacketDistributor.sendToServer(new dev.asterion.astral.AstralNetwork.TkPayload(Integer.parseInt(v[0]), Float.parseFloat(v[1])));
                }
                case "bot" -> { }
                case "who" -> { }
                case "defaults" -> {
                    for (KeyMapping k : mc.options.keyMappings) if (k.getName().contains("astral"))
                        AstralProjection.LOG.info("DBG key {} = {}", net.minecraft.network.chat.Component.translatable(k.getName()).getString(), k.getDefaultKey().getName());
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
                        Field c = KeyMapping.class.getDeclaredField("field_1661");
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
                case "tap" -> {
                    // dx dy: points and clicks in one go, for screens that look at what the pointer is on (a hand on the real mouse cannot get between)
                    String[] v = rest.split(" ");
                    double x = mc.getWindow().getGuiScaledWidth() / 2.0 + Double.parseDouble(v[0]), y = mc.getWindow().getGuiScaledHeight() / 2.0 + Double.parseDouble(v[1]);
                    net.minecraft.client.gui.screens.Screen at = mc.screen;
                    if (at != null) {
                        at.mouseMoved(x, y);
                        net.minecraft.client.gui.GuiGraphics g = new net.minecraft.client.gui.GuiGraphics(mc, mc.renderBuffers().bufferSource());
                        at.render(g, (int) x, (int) y, 0f);
                        g.flush();
                        boolean hit = at.mouseClicked(x, y, 0);
                        at.mouseReleased(x, y, 0);
                        AstralProjection.LOG.info("DBG tap {} {}", rest, hit);
                    }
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
                    String[] names = {"field_1795", "field_1794"};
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
                    if (k instanceof dev.asterion.astral.fabric.neoforge.client.settings.AstralKey ak) ak.setKeyModifierAndCode(dev.asterion.astral.fabric.neoforge.client.settings.KeyModifier.SHIFT, ak.getKey());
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
                case "sounds" -> {
                    // what is sounding this moment, of the mod's own
                    java.lang.reflect.Field e = net.minecraft.client.sounds.SoundManager.class.getDeclaredField("field_5590"), m = net.minecraft.client.sounds.SoundEngine.class.getDeclaredField("field_18950");
                    e.setAccessible(true);
                    m.setAccessible(true);
                    java.util.TreeMap<String, String> on = new java.util.TreeMap<>();
                    for (Object o : ((java.util.Map<?, ?>) m.get(e.get(mc.getSoundManager()))).keySet()) {
                        net.minecraft.client.resources.sounds.SoundInstance i = (net.minecraft.client.resources.sounds.SoundInstance) o;
                        if (i.getLocation().getNamespace().equals("asterian_astral")) on.merge(i.getLocation().getPath(), String.format("%.2f@%.2f", i.getVolume(), i.getPitch()), (one, two) -> one + " " + two);
                    }
                    AstralProjection.LOG.info("DBG sounds {} | {}", on, mc.getSoundManager().getDebugString());
                }
                case "core" -> {
                    // the state of the effect core
                    StringBuilder b = new StringBuilder();
                    for (Class<?> c : new Class<?>[] {Lumen.class, Motes.class, Rubble.class, Spectacle.class}) {
                        b.append(c.getSimpleName()).append(": ");
                        for (Field f : c.getDeclaredFields()) {
                            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || java.lang.reflect.Modifier.isFinal(f.getModifiers()) && !java.util.Collection.class.isAssignableFrom(f.getType()) && !java.util.Map.class.isAssignableFrom(f.getType())) continue;
                            f.setAccessible(true);
                            Object o = f.get(null);
                            if (o instanceof java.util.Collection<?> l) o = l.size();
                            if (o instanceof java.util.Map<?, ?> l) o = l.keySet();
                            if (o instanceof Number || o instanceof Boolean || o instanceof java.util.Set<?> || o == null) b.append(f.getName()).append('=').append(o).append(' ');
                        }
                    }
                    b.append("alive ").append(Motes.alive()).append(' ').append(Rubble.alive()).append(" works ").append(Lumen.works()).append(" gl ").append(org.lwjgl.opengl.GL11.glGetError());
                    AstralProjection.LOG.info("DBG core {}", b);
                    try {
                        Field ki = Lumen.class.getDeclaredField("keep"), iv = Lumen.class.getDeclaredField("INVERSE"), pv = Lumen.class.getDeclaredField("PROJ_VIEW"), ey = Lumen.class.getDeclaredField("eye"), pr = Lumen.class.getDeclaredField("PROJ");
                        for (Field f : new Field[] {ki, iv, pv, ey, pr}) f.setAccessible(true);
                        com.mojang.blaze3d.pipeline.RenderTarget k = (com.mojang.blaze3d.pipeline.RenderTarget) ki.get(null);
                        org.joml.Matrix4f inv = (org.joml.Matrix4f) iv.get(null), fw = (org.joml.Matrix4f) pv.get(null);
                        net.minecraft.world.phys.Vec3 eye = (net.minecraft.world.phys.Vec3) ey.get(null);
                        k.bindWrite(false);
                        for (int[] at : new int[][] {{50, 50}, {50, 25}, {25, 35}, {75, 35}, {50, 5}}) {
                            float[] d = new float[1];
                            org.lwjgl.opengl.GL11.glReadPixels(k.width * at[0] / 100, k.height * at[1] / 100, 1, 1, org.lwjgl.opengl.GL11.GL_DEPTH_COMPONENT, org.lwjgl.opengl.GL11.GL_FLOAT, d);
                            org.joml.Vector4f v = inv.transform(new org.joml.Vector4f(at[0] / 50.0F - 1.0F, at[1] / 50.0F - 1.0F, d[0] * 2.0F - 1.0F, 1.0F)), w = inv.transform(new org.joml.Vector4f(at[0] / 50.0F - 1.0F, at[1] / 50.0F - 1.0F, 1.0F, 1.0F));
                            net.minecraft.world.phys.Vec3 far = new net.minecraft.world.phys.Vec3(w.x / w.w, w.y / w.w, w.z / w.w).normalize();
                            net.minecraft.world.phys.HitResult h = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(far.scale(200.0)), net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.ANY, mc.player));
                            AstralProjection.LOG.info("DBG depth {} raw {} seen {} true {} dir {}", at, d[0], Math.sqrt(v.x * v.x + v.y * v.y + v.z * v.z) / Math.abs(v.w), h.getLocation().distanceTo(eye), far);
                        }
                        // what the picture of your own arm holds: 1 where there is no arm
                        Field hf = Lumen.class.getDeclaredField("hand");
                        hf.setAccessible(true);
                        com.mojang.blaze3d.pipeline.RenderTarget hand = (com.mojang.blaze3d.pipeline.RenderTarget) hf.get(null);
                        if (hand != null) {
                            hand.bindWrite(false);
                            StringBuilder arm = new StringBuilder();
                            for (int[] at : new int[][] {{50, 50}, {50, 25}, {25, 35}, {75, 35}, {50, 5}, {80, 15}, {85, 5}}) {
                                float[] d = new float[1];
                                org.lwjgl.opengl.GL11.glReadPixels(hand.width * at[0] / 100, hand.height * at[1] / 100, 1, 1, org.lwjgl.opengl.GL11.GL_DEPTH_COMPONENT, org.lwjgl.opengl.GL11.GL_FLOAT, d);
                                arm.append(at[0]).append(',').append(at[1]).append('=').append(d[0]).append(' ');
                            }
                            AstralProjection.LOG.info("DBG arm {}", arm);
                        }
                        net.minecraft.world.phys.Vec3 me = mc.player.position().add(0, 0.9, 0).subtract(eye);
                        org.joml.Vector4f o = fw.transform(new org.joml.Vector4f((float) me.x, (float) me.y, (float) me.z, 1.0F));
                        AstralProjection.LOG.info("DBG me at screen {} {} w {} rel {} look {} proj {}", o.x / o.w, o.y / o.w, o.w, me, mc.gameRenderer.getMainCamera().getLookVector(), pr.get(null));
                        mc.getMainRenderTarget().bindWrite(false);
                    } catch (ReflectiveOperationException ex) {
                        AstralProjection.LOG.info("DBG depth failed {}", ex.toString());
                    }
                }
                case "pocket" -> {
                    // what the pocket holds, by the server and as it is shown to you
                    var sp = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    java.lang.reflect.Method all = dev.asterion.astral.Pocket.class.getDeclaredMethod("entries", net.minecraft.world.entity.player.Player.class);
                    all.setAccessible(true);
                    StringBuilder b = new StringBuilder();
                    for (Object o : (net.minecraft.nbt.ListTag) all.invoke(null, sp)) {
                        var t = (net.minecraft.nbt.CompoundTag) o;
                        b.append(dev.asterion.astral.Pocket.loadStack(sp.registryAccess(), t.getCompound("Item")).getItem()).append(" x").append(t.getInt("Count")).append(", ");
                    }
                    Field f = ClientPocket.class.getDeclaredField("ENTRIES");
                    f.setAccessible(true);
                    AstralProjection.LOG.info("DBG pocket {}: inside={} shown={} kept: {}", rest, ClientPocket.inside(), ((java.util.Map<?, ?>) f.get(null)).size(), b);
                }
                case "rejoin" -> {
                    // leaves the world as the menu does; the title screen then opens it again, and the scene goes on
                    String name = mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).normalize().getFileName().toString();
                    if (!name.startsWith("AstralThrowaway")) {
                        AstralProjection.LOG.warn("DBG not leaving {}", name);
                        break;
                    }
                    Files.writeString(mc.gameDirectory.toPath().resolve("astral_test_world.txt"), name + " 0 again");
                    wait = 60;
                    AstralProjection.LOG.info("DBG rejoin {}", rest);
                    mc.tell(() -> {
                        mc.level.disconnect();
                        mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.translatable("menu.savingLevel")));
                        mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
                    });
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
                        if (!f.getName().equals("field_4013")) continue;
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

    /** A sweep of the hand: starts and stops softly. */
    private static double hand(double t) {
        return t * t * t * (10.0 + t * (6.0 * t - 15.0));
    }

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Post e) {
        long now = System.nanoTime();
        double gone = now - sweepAt;
        sweepAt = now;
        double[] w = SWEEPS.peek();
        if (w != null && Minecraft.getInstance().player != null) {
            double was = w[3];
            w[3] = Math.min(1.0, was + gone / w[2]);
            double k = hand(w[3]) - hand(was);
            // as MouseHandler does it, in the same units, with a hand's unevenness
            Minecraft.getInstance().player.turn(w[0] * k / 0.15, (w[1] * k + Math.sin(now * 2.3E-8) * 0.04) / 0.15);
            if (w[3] >= 1.0) SWEEPS.poll();
        }
        if (shot == null) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget t = mc.getMainRenderTarget();
        String n = shot;
        shot = null;
        Screenshot.grab(mc.gameDirectory, "zz_" + n + ".png", t, c -> AstralProjection.LOG.info("DBG shot {}", n));
    }

    private TestDriver() {}
}
