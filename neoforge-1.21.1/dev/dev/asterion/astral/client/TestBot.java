package dev.asterion.astral.client;

import com.mojang.authlib.GameProfile;
import dev.asterion.astral.AstralManager;
import dev.asterion.astral.AstralProjection;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** A second player for the test world, with nobody behind it: it goes through the server's own join and leave. */
final class TestBot {
    static ServerPlayer bot;

    static void tick(Minecraft mc) {
        MinecraftServer s = mc.getSingleplayerServer();
        if (s != null && bot != null) s.execute(() -> { if (bot != null) bot.doTick(); });
    }

    static void run(Minecraft mc, String line) {
        MinecraftServer s = mc.getSingleplayerServer();
        UUID me = mc.player.getUUID();
        if (line.startsWith("cpm")) {
            try {
                dress(s, line.endsWith("off"), line.contains(" me") ? me : null);
            } catch (Throwable ex) {
                AstralProjection.LOG.warn("DBG bot cpm failed", ex);
            }
            return;
        }
        s.execute(() -> {
            try {
                act(s, s.getPlayerList().getPlayer(me), line.split(" "));
            } catch (Exception ex) {
                AstralProjection.LOG.warn("DBG bot failed {}", line, ex);
            }
        });
    }

    private static void act(MinecraftServer s, ServerPlayer me, String[] a) throws Exception {
        switch (a[0]) {
            case "add" -> {
                GameProfile gp = new GameProfile(UUID.nameUUIDFromBytes("starling".getBytes()), "Starling");
                CommonListenerCookie c = CommonListenerCookie.createInitial(gp, false);
                ServerPlayer p = new ServerPlayer(s, me.serverLevel(), gp, c.clientInformation());
                Connection con = new Connection(PacketFlow.SERVERBOUND);
                new EmbeddedChannel(con);
                NetworkRegistry.configureMockConnection(con);
                s.getPlayerList().placeNewPlayer(con, p, c);
                bot = p;
                if (p.getHealth() <= 0.0F) p.setHealth(p.getMaxHealth()); // it died last time
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            }
            case "at" -> bot.teleportTo(me.serverLevel(), Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]), Float.parseFloat(a[4]), 0.0F);
            case "kit" -> {
                bot.getInventory().clearContent();
                bot.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
                bot.getInventory().selected = 2;
                bot.getInventory().setItem(2, new ItemStack(Items.DIAMOND_SWORD));
                bot.getInventory().setItem(20, new ItemStack(Items.EMERALD, 17));
            }
            case "project" -> AstralProjection.LOG.info("DBG bot projects {}", AstralManager.tryProject(bot, true));
            case "back" -> AstralManager.returnToBody(bot, AstralManager.Reason.MANUAL);
            case "possess" -> {
                var m = AstralManager.class.getDeclaredMethod("possess", ServerPlayer.class);
                m.setAccessible(true);
                m.invoke(null, bot);
            }
            case "power" -> dev.asterion.astral.Telekinesis.handle(bot, dev.asterion.astral.Telekinesis.MODE, 0.0F); // telekinesis on or off
            case "tk" -> dev.asterion.astral.Telekinesis.handle(bot, Integer.parseInt(a[1]), a.length > 2 ? Float.parseFloat(a[2]) : 0.0F); // any power: 9 is flight
            case "double" -> { // the bot leaves its double where it stands (again: they trade places)
                var m = Class.forName("dev.asterion.astral.Doubles").getDeclaredMethod("cast", ServerPlayer.class, boolean.class);
                m.setAccessible(true);
                m.invoke(null, bot, false);
            }
            case "hurt" -> bot.hurt(bot.damageSources().generic(), 3.0F);
            case "kill" -> bot.kill();
            case "sleep", "mysleep" -> { // needs a bed at x y z and night
                ServerPlayer p = a[0].equals("sleep") ? bot : me;
                p.startSleeping(new net.minecraft.core.BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3])));
                AstralProjection.LOG.info("DBG {} sleeping {}", a[0], p.isSleeping());
            }
            case "wake" -> bot.stopSleepInBed(true, true);
            case "mywake" -> me.stopSleepInBed(true, true);
            case "dream" -> {
                var d = Class.forName("dev.asterion.astral.Dreams");
                var m = d.getDeclaredMethod("enter", ServerPlayer.class);
                m.setAccessible(true);
                m.invoke(null, bot);
                var in = d.getMethod("inside", ServerPlayer.class);
                AstralProjection.LOG.info("DBG bot in dream {} me {}", in.invoke(null, bot), in.invoke(null, me));
            }
            case "cursor" -> me.containerMenu.setCarried(new ItemStack(Items.NETHER_STAR, 3)); // held on my cursor as the trade happens
            case "leave" -> {
                ServerPlayer p = bot;
                bot = null;
                p.disconnect();
                s.getPlayerList().remove(p);
            }
            case "inv" -> {
                say("me", me);
                if (bot != null) say("bot", bot);
            }
            default -> AstralProjection.LOG.info("DBG bot what {}", a[0]);
        }
    }

    private static void say(String who, ServerPlayer p) {
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack st = p.getInventory().getItem(i);
            n += st.getCount();
            if (!st.isEmpty()) b.append(i).append('=').append(st).append(' ');
        }
        CompoundTag t = p.saveWithoutId(new CompoundTag());
        StringBuilder d = new StringBuilder();
        var list = t.getList("Inventory", 10);
        for (int i = 0; i < list.size(); i++) d.append(list.getCompound(i).getString("id").replace("minecraft:", "")).append(' ');
        AstralProjection.LOG.info("DBG inv {} hp={} sel={} total={} | {}| disk sel={} {}", who, p.getHealth(), p.getInventory().selected, n, b, t.getInt("SelectedItemSlot"), d);
    }

    /** A Customizable Player Models model made by that mod's own editor: the skin, and a big green untextured hat. */
    @SuppressWarnings("unchecked")
    private static void dress(MinecraftServer s, boolean off, UUID me) throws Exception {
        String pk = "com.tom.cpm.shared.";
        byte[] data = null;
        if (!off) {
            Class<?> edc = Class.forName(pk + "editor.Editor"), uic = Class.forName("com.tom.cpl.gui.UI"), el = Class.forName(pk + "editor.elements.ModelElement"), vec = Class.forName("com.tom.cpl.math.Vec3f");
            Object ui = java.lang.reflect.Proxy.newProxyInstance(uic.getClassLoader(), new Class<?>[] {uic}, (px, m, x) -> {
                AstralProjection.LOG.info("DBG cpm ui {} {}", m.getName(), x == null ? "" : java.util.Arrays.deepToString(x));
                if (m.getName().equals("onGuiException")) AstralProjection.LOG.warn("DBG cpm", (Throwable) x[1]);
                return m.getReturnType() == String.class ? String.valueOf(x[0]) : null;
            });
            Object ed = edc.getConstructor().newInstance();
            edc.getField("ui").set(ed, ui);
            edc.getMethod("loadDefaultPlayerModel").invoke(ed);
            Object head = ((java.util.List<Object>) edc.getField("elements").get(ed)).get(0), hat = el.getConstructor(edc).newInstance(ed);
            var v = vec.getConstructor(float.class, float.class, float.class);
            el.getField("size").set(hat, v.newInstance(12.0F, 5.0F, 12.0F));
            el.getField("offset").set(hat, v.newInstance(-6.0F, -13.0F, -6.0F));
            el.getField("rgb").setInt(hat, 0x20FF40);
            el.getField("texture").setBoolean(hat, false);
            el.getField("parent").set(hat, head);
            ((java.util.List<Object>) el.getField("children").get(head)).add(hat);
            Object sheet = Class.forName(pk + "model.TextureSheetType").getField("SKIN").get(null), tex = ((java.util.Map<Object, Object>) edc.getField("textures").get(ed)).get(sheet);
            tex.getClass().getMethod("setEdited", boolean.class).invoke(tex, true);
            AstralProjection.LOG.info("DBG cpm export {}", Class.forName(pk + "editor.Exporter").getMethod("exportTempModel", edc, uic).invoke(null, ed, ui));
            java.io.File f = new java.io.File(Minecraft.getInstance().gameDirectory, "player_models/.temp.cpmmodel");
            Class<?> mf = Class.forName(pk + "io.ModelFile");
            data = (byte[]) mf.getMethod("getDataBlock").invoke(mf.getMethod("load", java.io.File.class).invoke(null, f));
        }
        byte[] d = data;
        s.execute(() -> {
            try {
                Object net = Class.forName("com.tom.cpm.common.ServerHandler").getField("netHandler").get(null);
                for (var m : net.getClass().getMethods()) if (m.getName().equals("setSkin") && m.getParameterCount() == 3) m.invoke(net, me == null ? bot : s.getPlayerList().getPlayer(me), d, true);
                AstralProjection.LOG.info("DBG cpm model set, {} bytes", d == null ? 0 : d.length);
            } catch (ReflectiveOperationException ex) {
                AstralProjection.LOG.warn("DBG bot cpm failed", ex);
            }
        });
    }

    /** What the client makes of the two players. */
    static void look(Minecraft mc) {
        for (var p : mc.level.players()) {
            AstralProjection.LOG.info("DBG look {} name='{}' skin={} model={} chest={} hand={} arm={} parts={}", p.getGameProfile().getName(), p.getDisplayName().getString(), p.getSkin().texture(), p.getSkin().model(),
                    p.getItemBySlot(EquipmentSlot.CHEST), p.getMainHandItem(), p.getMainArm(), p.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.HAT));
            try {
                Object man = Class.forName("com.tom.cpm.client.CustomPlayerModelsClient").getField("manager").get(Class.forName("com.tom.cpm.client.CustomPlayerModelsClient").getField("INSTANCE").get(null));
                var f = Class.forName("com.tom.cpm.shared.model.RenderManager").getDeclaredField("getProfile");
                f.setAccessible(true);
                @SuppressWarnings("unchecked") var g = (java.util.function.Function<Object, GameProfile>) f.get(man);
                AstralProjection.LOG.info("DBG cpm {} drawn as {}", p.getGameProfile().getName(), g.apply(p).getName());
            } catch (ReflectiveOperationException none) {
                AstralProjection.LOG.info("DBG no cpm");
            }
        }
    }

    private TestBot() {}
}
