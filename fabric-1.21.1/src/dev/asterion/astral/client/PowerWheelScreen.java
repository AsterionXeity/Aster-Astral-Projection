package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.Powers;
import dev.asterion.astral.SkillTree;
import dev.asterion.astral.Telekinesis;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.Input;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;

/**
 * The power wheel: hold its key, move the mouse to a power, let go to use it (with sneak held, the power's other use).
 * Let go in the middle and nothing happens. The game goes on behind it, and you can keep walking.
 * On a controller both shoulder buttons hold it open, the looking stick points, and it has the main abilities on it too,
 * which otherwise would each need a button. The sneak button switches to a power's other use.
 */
final class PowerWheelScreen extends Screen {
    /** A power the server is asked for, or else a key of ours that is pressed for you. */
    private record Entry(String key, int action, ItemStack icon, KeyMapping press) {
        Entry(String key, int action, ItemStack icon) {
            this(key, action, icon, null);
        }

        Entry(String key, KeyMapping press, ItemStack icon) {
            this(key, 0, icon, press);
        }
    }

    private static final int STARS = -1, BLOCKS = -2, FLIGHT_FX = -3;
    private static final Entry[] ENTRIES = {
            new Entry("rift", Powers.RIFT, new ItemStack(Items.ENDER_EYE)),
            new Entry("gravity", Powers.GRAVITY, new ItemStack(Items.FEATHER)),
            new Entry("double", Powers.DOUBLE, new ItemStack(Items.ARMOR_STAND)),
            new Entry("mend", Powers.MEND, new ItemStack(Items.GLISTERING_MELON_SLICE)),
            new Entry("stars", STARS, new ItemStack(Items.NETHER_STAR)),
            new Entry("dream", Powers.DREAM, new ItemStack(Items.BLUE_BED)),
            new Entry("possess", Powers.POSSESS, new ItemStack(Items.ENDER_PEARL)),
            new Entry("burst", Telekinesis.CHARGE, new ItemStack(Items.WIND_CHARGE)),
            new Entry("blocks", BLOCKS, new ItemStack(Items.GRASS_BLOCK)),
            new Entry("star", Powers.STAR, new ItemStack(Items.FIRE_CHARGE)),
            new Entry("quasar", Powers.QUASAR, new ItemStack(Items.END_CRYSTAL)),
            new Entry("end", Powers.END, new ItemStack(Items.DRAGON_EGG)),
            new Entry("flightfx", FLIGHT_FX, new ItemStack(Items.PHANTOM_MEMBRANE)),
    };
    /** For a controller: the four main abilities straight up, right, down and left, the rest between them. */
    private static final Entry[] PAD_ENTRIES = {
            new Entry("flight", ClientTelekinesis.KEY_FLIGHT, new ItemStack(Items.ELYTRA)),
            ENTRIES[0],
            ENTRIES[1],
            new Entry("telekinesis", ClientTelekinesis.KEY_TK, new ItemStack(Items.HEART_OF_THE_SEA)),
            ENTRIES[7],
            ENTRIES[2],
            new Entry("teleport", ClientTeleport.KEY_TELEPORT, new ItemStack(Items.CHORUS_FRUIT)),
            ENTRIES[3],
            ENTRIES[4],
            new Entry("project", ClientAstral.KEY_PROJECT, new ItemStack(Items.SOUL_LANTERN)),
            ENTRIES[5],
            ENTRIES[6],
            ENTRIES[9],
            ENTRIES[10],
            ENTRIES[11],
            ENTRIES[12],
    };
    private static final float INNER = 38.0F, OUTER = 88.0F;

    private final boolean fromPad = Pad.active();
    private final Entry[] entries = fromPad ? PAD_ENTRIES : ENTRIES;
    private int picked = -1;
    /** With a controller: switched to the other use of the power that is picked. */
    private boolean other, sneakDown = true;
    private float open;
    private final float[] swell = new float[entries.length];
    private long last = System.nanoTime();

    PowerWheelScreen() {
        super(Component.translatable("screen.asterian_astral.wheel"));
    }

    @Override
    public void removed() {
        if (fromPad) Pad.takeLook();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ letting go

    private void release() {
        int i = picked;
        minecraft.setScreen(null);
        if (i < 0 || minecraft.player == null) return;
        Entry e = entries[i];
        if (e.press == ClientTeleport.KEY_TELEPORT) Pad.press(e.press, false, ClientTeleport.aims());
        else if (e.press == ClientAstral.KEY_PROJECT) Pad.press(e.press, sneaking(), ClientAstral.localInfo() == null);
        else if (e.press != null) Pad.press(e.press, sneaking(), false);
        else if (e.action == STARS) minecraft.setScreen(new StarTreeScreen(minecraft.player));
        else if (e.action == BLOCKS) ClientHoles.toggleBlocks();
        else if (e.action == FLIGHT_FX) TkFlight.toggleEffects();
        else ClientPowers.send(e.action, sneaking() ? 1.0F : 0.0F);
    }

    private boolean sneaking() {
        return other || held(Minecraft.getInstance().options.keyShift);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (!ClientPowers.KEY_WHEEL.matches(key, scan)) return super.keyReleased(key, scan, mods);
        release();
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (!ClientPowers.KEY_WHEEL.matchesMouse(button)) return super.mouseReleased(mx, my, button);
        release();
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) release();
        else minecraft.setScreen(null);
        return true;
    }

    @Override
    public void tick() {
        // the key may have come up before the wheel was there to hear it
        if (fromPad && !Pad.active()) {
            minecraft.setScreen(null); // back to keys and mouse in the middle of it: that lets go of nothing
            return;
        }
        boolean sneak = Pad.axis("sneak") > 0.5F;
        if (sneak && !sneakDown && picked >= 0) {
            if (entries[picked].press == ClientTeleport.KEY_TELEPORT) ClientTeleport.nextMode();
            else other = !other;
        }
        sneakDown = sneak;
        if (!held(ClientPowers.KEY_WHEEL) && !Pad.held(ClientPowers.KEY_WHEEL) && !Pad.shoulders()) release();
    }

    /** Whether a key is really down (the game itself lets go of all of them while a screen is open). */
    static boolean held(KeyMapping k) {
        long w = Minecraft.getInstance().getWindow().getWindow();
        InputConstants.Key key = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(k);
        if (key.getValue() < 0) return false;
        if (key.getType() == InputConstants.Type.MOUSE) return org.lwjgl.glfw.GLFW.glfwGetMouseButton(w, key.getValue()) == 1;
        return key.getType() != InputConstants.Type.KEYSYM || InputConstants.isKeyDown(w, key.getValue());
    }

    /** Whether you still go where you ask to: nothing is open, or only the wheel. */
    static boolean moving(Minecraft mc) {
        return mc.screen == null || mc.screen instanceof PowerWheelScreen || GrimoireScreen.walking(mc.screen);
    }

    /** While the wheel is open, walk or fly on as the keys say. */
    static void steer(Input in) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof PowerWheelScreen) && !GrimoireScreen.walking(mc.screen)) return;
        if (Pad.active()) {
            in.forwardImpulse = Pad.axis("walk_forward") - Pad.axis("walk_backward");
            in.leftImpulse = Pad.axis("strafe_left") - Pad.axis("strafe_right");
            in.jumping = Pad.axis("jump") > 0.5F;
            return;
        }
        Options o = mc.options;
        in.up = held(o.keyUp);
        in.down = held(o.keyDown);
        in.left = held(o.keyLeft);
        in.right = held(o.keyRight);
        in.jumping = held(o.keyJump);
        in.shiftKeyDown = held(o.keyShift);
        float slow = in.shiftKeyDown ? 0.3F : 1.0F;
        in.forwardImpulse = in.up == in.down ? 0.0F : in.up ? slow : -slow;
        in.leftImpulse = in.left == in.right ? 0.0F : in.left ? slow : -slow;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - last) / 1.0E9F);
        last = now;
        open = Math.min(1.0F, open + dt * 9.0F);
        float cx = width / 2.0F, cy = height / 2.0F, k = open * open * (3 - 2 * open);
        float dx = mx - cx, dy = my - cy;
        int n = entries.length;
        float step = Mth.TWO_PI / n;
        // the first power sits straight up; the rest follow clockwise
        boolean pad = Pad.active();
        int before = picked;
        float reach = 18.0F;
        if (pad) {
            // the looking stick points; letting it spring back keeps what it pointed at
            dx = Pad.axis("look_right") - Pad.axis("look_left");
            dy = Pad.axis("look_down") - Pad.axis("look_up");
            reach = 0.5F;
        }
        boolean rest = dx * dx + dy * dy < reach * reach;
        if (!rest || !pad) picked = rest ? -1 : Math.floorMod(Math.round((float) Mth.atan2(dx, -dy) / step), n);
        if (picked != before) other = false;

        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        for (int i = 0; i < n; i++) {
            swell[i] = Mth.clamp(swell[i] + (i == picked ? dt : -dt) * 8.0F, 0.0F, 1.0F);
            float s = swell[i], a0 = (i - 0.5F) * step + 0.025F, a1 = (i + 0.5F) * step - 0.025F;
            float r0 = INNER * k, r1 = (OUTER + 7.0F * s) * k;
            int in = mix(0xB0100A28, 0xD0302068, s), out = mix(0x90181040, 0xD05A3FC8, s);
            arc(vc, m, cx, cy, a0, a1, r0, r1, in, out);
            arc(vc, m, cx, cy, a0, a1, r1, r1 + 1.5F, mix(0x808C7CE0, 0xFFD8CCFF, s), mix(0x808C7CE0, 0xFFD8CCFF, s));
        }
        g.flush();
        for (int i = 0; i < n; i++) {
            float a = i * step, r = ((INNER + OUTER) / 2.0F + 4.0F * swell[i]) * k;
            int x = Math.round(cx + Mth.sin(a) * r), y = Math.round(cy - Mth.cos(a) * r);
            g.renderItem(entries[i].icon, x - 8, y - 8);
        }
        if (open < 0.6F) return;

        // what is picked, under the wheel; how to use it, in the middle
        int points = SkillTree.points(SkillTree.clientLit, ClientTelekinesis.level());
        if (picked < 0) {
            centred(g, Component.translatable("wheel.asterian_astral.none"), Math.round(cy) - 4, 0xFFA898C8);
            return;
        }
        String key = "wheel.asterian_astral." + entries[picked].key;
        int y = Math.round(cy + OUTER) + 16;
        Component name = Component.translatable(key);
        centred(g, other ? Component.translatable("wheel.asterian_astral.other", name) : name, y, 0xFFE8E0FF);
        y += 12;
        Component desc = entries[picked].press == ClientTeleport.KEY_TELEPORT ? Component.translatable(key + ".desc", ClientTeleport.modeName(), Pad.glyph("sneak"))
                : entries[picked].action == STARS ? Component.translatable(key + ".desc", points)
                : entries[picked].action == BLOCKS ? Component.translatable(key + ".desc", ClientHoles.blocksName())
                : entries[picked].action == FLIGHT_FX ? Component.translatable(key + ".desc", TkFlight.effectsName()) : Component.translatable(key + ".desc");
        for (FormattedCharSequence line : font.split(desc, Math.min(300, width - 20))) {
            int w = font.width(line);
            g.fill((width - w) / 2 - 3, y - 1, (width + w) / 2 + 3, y + 9, 0x90100820);
            g.drawString(font, line, (width - w) / 2, y, 0xFFC4B4E8, true);
            y += 10;
        }
    }

    private void centred(GuiGraphics g, Component text, int y, int color) {
        g.drawString(font, text, (width - font.width(text)) / 2, y, color, true);
    }

    private static int mix(int a, int b, float t) {
        int c = 0;
        for (int s = 0; s < 32; s += 8) c |= Math.round(Mth.lerp(t, a >>> s & 255, b >>> s & 255)) << s;
        return c;
    }

    /** A slice of a ring, angles clockwise from straight up. */
    private static void arc(VertexConsumer vc, Matrix4f m, float cx, float cy, float a0, float a1, float r0, float r1, int in, int out) {
        int seg = 14;
        for (int i = 0; i < seg; i++) {
            float p0 = Mth.lerp(i / (float) seg, a0, a1), p1 = Mth.lerp((i + 1) / (float) seg, a0, a1);
            v(vc, m, cx + Mth.sin(p0) * r1, cy - Mth.cos(p0) * r1, out);
            v(vc, m, cx + Mth.sin(p0) * r0, cy - Mth.cos(p0) * r0, in);
            v(vc, m, cx + Mth.sin(p1) * r0, cy - Mth.cos(p1) * r0, in);
            v(vc, m, cx + Mth.sin(p1) * r1, cy - Mth.cos(p1) * r1, out);
        }
    }

    private static void v(VertexConsumer vc, Matrix4f m, float x, float y, int c) {
        float a = (c >>> 24) / 255.0F, r = (c >> 16 & 255) / 255.0F, g = (c >> 8 & 255) / 255.0F, b = (c & 255) / 255.0F;
        float z = 0.0F;
        vc.addVertex(m, x, y, z).setColor(r, g, b, a);
    }
}
