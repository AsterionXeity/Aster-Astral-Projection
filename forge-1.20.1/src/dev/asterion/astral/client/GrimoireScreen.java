package dev.asterion.astral.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.asterion.astral.AstralProjection;
import dev.asterion.astral.Powers;
import dev.asterion.astral.Telekinesis;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/**
 * The grimoire, open: every ability has its sigil on the left page, and the one you point at is written out on the
 * right, with its key. Held open with the power wheel's key, letting go casts what you point at, as the wheel does;
 * let go over nothing and the book stays open to read in, until a click, Esc or the key again. You walk or fly on
 * as the keys say while it is open. (A controller keeps the wheel: its stick points better than it reads.)
 *
 * Turn the page and the leaves are your own, to write in: plain text, a page at a time, kept by {@link GrimoireNotes}.
 * While you are among them the keys write instead of walking.
 */
final class GrimoireScreen extends Screen {
    private static final ResourceLocation TEX = AstralProjection.id("textures/gui/grimoire.png");
    private static final int W = 320, H = 200, COLS = 5, CELL = 26;
    private static final int INK = 0xFF2B2140, HEAD = 0xFF3A2C8C, FAINT = 0xFF75668C;
    private static final int STARS = -1, BLOCKS = -2, FLIGHT_FX = -3;
    /** A page of notes: how wide its writing runs, and how many lines of it there are. */
    private static final int NOTE_W = 118, NOTE_LINES = 14;

    /** What casting it does: presses a key of ours (press), or asks the server (action). shown is the key written under it. */
    private record Entry(String key, ItemStack icon, KeyMapping press, int action, KeyMapping shown, boolean withSneak) {
        static Entry key(String key, Item icon, KeyMapping press) {
            return new Entry(key, new ItemStack(icon), press, 0, press, false);
        }

        static Entry ask(String key, Item icon, int action, KeyMapping shown) {
            return new Entry(key, new ItemStack(icon), null, action, shown, false);
        }
    }

    private static final Entry[] ENTRIES = {
            Entry.key("flight", Items.ELYTRA, ClientTelekinesis.KEY_FLIGHT),
            Entry.ask("flightfx", Items.PHANTOM_MEMBRANE, FLIGHT_FX, TkFlight.KEY_EFFECTS),
            Entry.key("telekinesis", Items.HEART_OF_THE_SEA, ClientTelekinesis.KEY_TK),
            new Entry("burst", new ItemStack(Items.FIRE_CHARGE), null, Telekinesis.CHARGE, ClientTelekinesis.KEY_TK, true),
            Entry.key("shield", Items.SHIELD, ClientTelekinesis.KEY_SHIELD),
            Entry.key("take", Items.HOPPER, ClientTelekinesis.KEY_TAKE),
            Entry.key("teleport", Items.CHORUS_FRUIT, ClientTeleport.KEY_TELEPORT),
            Entry.ask("rift", Items.ENDER_EYE, Powers.RIFT, ClientPowers.KEYS[1]),
            Entry.ask("gravity", Items.FEATHER, Powers.GRAVITY, ClientPowers.KEYS[2]),
            Entry.key("hole", Items.CRYING_OBSIDIAN, ClientHoles.KEY_HOLE),
            Entry.ask("blocks", Items.GRASS_BLOCK, BLOCKS, ClientHoles.KEY_BLOCKS),
            Entry.ask("star", Items.FIRE_CHARGE, Powers.STAR, null),
            Entry.ask("quasar", Items.END_CRYSTAL, Powers.QUASAR, null),
            Entry.ask("end", Items.DRAGON_EGG, Powers.END, null),
            Entry.key("project", Items.SOUL_LANTERN, ClientAstral.KEY_PROJECT),
            Entry.key("plane", Items.ECHO_SHARD, ClientAstral.KEY_PLANE),
            Entry.ask("double", Items.ARMOR_STAND, Powers.DOUBLE, ClientPowers.KEYS[3]),
            Entry.ask("possess", Items.ENDER_PEARL, Powers.POSSESS, ClientPowers.KEYS[5]),
            Entry.ask("dream", Items.BLUE_BED, Powers.DREAM, ClientPowers.KEYS[6]),
            Entry.key("pocket", Items.ENDER_CHEST, ClientAstral.KEY_POCKET),
            Entry.key("esp", Items.SPYGLASS, ClientEsp.KEY_ESP),
            Entry.key("meditate", Items.AMETHYST_CLUSTER, ClientTelekinesis.KEY_MEDITATE),
            Entry.ask("mend", Items.GLISTERING_MELON_SLICE, Powers.MEND, ClientPowers.KEYS[4]),
            Entry.ask("stars", Items.NETHER_STAR, STARS, ClientPowers.KEY_STARS),
    };

    private int picked = -1, age;
    /** Let go of over nothing: it stays open to read in. */
    private boolean pinned;
    private float open;
    private long last = System.nanoTime();
    /** Which pair of pages lies open: 0 the arts, from 1 on your own notes. */
    private int spread;
    /** The page of notes being written on, or -1. */
    private int writing = -1;
    private TextFieldHelper pen;
    private boolean overNext, overBack;

    private record Line(int start, int end) { }

    GrimoireScreen() {
        super(Component.translatable("screen.asterian_astral.grimoire"));
    }

    @Override
    protected void init() {
        if (age == 0 && minecraft.player != null) minecraft.player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.9F, 0.85F);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ casting

    private static boolean sneaking() {
        return Screen.hasShiftDown();
    }

    private void cast(int i) {
        Minecraft mc = minecraft;
        boolean sneak = sneaking();
        mc.setScreen(null);
        if (mc.player == null) return;
        mc.player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.7F, 1.3F);
        Entry e = ENTRIES[i];
        if (e.press == ClientTeleport.KEY_TELEPORT) Pad.press(e.press, false, ClientTeleport.aims());
        else if (e.press == ClientAstral.KEY_PROJECT) Pad.press(e.press, sneak, ClientAstral.localInfo() == null);
        else if (e.press != null) Pad.press(e.press, sneak, false);
        else if (e.action == STARS) mc.setScreen(new StarTreeScreen(mc.player));
        else if (e.action == BLOCKS) ClientHoles.toggleBlocks();
        else if (e.action == FLIGHT_FX) TkFlight.toggleEffects();
        else ClientPowers.send(e.action, sneak ? 1.0F : 0.0F);
    }

    /** Whether you still go where the keys say with this open: not while its pages are for writing on. */
    static boolean walking(Screen s) {
        return s instanceof GrimoireScreen g && g.spread == 0;
    }

    @Override
    public void removed() {
        GrimoireNotes.save();
    }

    // ------------------------------------------------------------------ notes

    private int lastSpread() {
        // one pair of empty pages past the last written one, while there is room
        return Math.min(GrimoireNotes.MAX_PAGES / 2, (GrimoireNotes.written() + 1) / 2 + 1);
    }

    private void turn(int by) {
        int to = Math.max(0, Math.min(lastSpread(), spread + by));
        if (to == spread) return;
        GrimoireNotes.save();
        spread = to;
        pinned = true;
        writing = -1;
        pen = null;
        picked = -1;
        if (minecraft.player != null) minecraft.player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.9F, 1.0F + (by > 0 ? 0.1F : -0.1F));
    }

    private void write(int page) {
        if (writing == page && pen != null) return;
        writing = page;
        pen = new TextFieldHelper(() -> GrimoireNotes.get(page), s -> GrimoireNotes.set(page, s), TextFieldHelper.createClipboardGetter(minecraft),
                TextFieldHelper.createClipboardSetter(minecraft), s -> s.length() <= 700 && layout(s).size() <= NOTE_LINES);
        pen.setCursorToEnd();
    }

    /** Where each line of a page begins and ends in its text, wrapped to the page. */
    private List<Line> layout(String text) {
        List<Line> out = new ArrayList<>();
        font.getSplitter().splitLines(text, NOTE_W, Style.EMPTY, true, (style, from, to) -> out.add(new Line(from, to)));
        if (out.isEmpty() || text.endsWith("\n") && out.get(out.size() - 1).start < text.length()) out.add(new Line(text.length(), text.length()));
        return out;
    }

    private static int lineOf(List<Line> lines, int at) {
        for (int i = lines.size() - 1; i > 0; i--) if (lines.get(i).start <= at) return i;
        return 0;
    }

    private static String shown(String text, Line l) {
        String s = text.substring(l.start, l.end);
        return s.endsWith("\n") ? s.substring(0, s.length() - 1) : s;
    }

    /** Up or down a line, keeping as near as can be to where the cursor stands across the page. */
    private void moveLine(int by, boolean select) {
        String text = GrimoireNotes.get(writing);
        List<Line> lines = layout(text);
        int at = pen.getCursorPos(), line = lineOf(lines, at), to = line + by;
        if (to < 0 || to >= lines.size()) return;
        int x = font.width(text.substring(lines.get(line).start, Math.min(at, text.length())).replace("\n", ""));
        pen.setCursorPos(lines.get(to).start + font.plainSubstrByWidth(shown(text, lines.get(to)), x).length(), select);
    }

    /** Which way the page turns from a click there, on the words in its lower corners: -1 back, 1 on, 0 neither. */
    private int turnAt(double mx, double my) {
        int left = (width - W) / 2, top = (height - H) / 2;
        if (open < 1.0F || my < top + 176 || my >= top + 190) return 0;
        if (spread > 0 && mx >= left + 22 && mx < left + 70) return -1;
        return spread < lastSpread() && mx >= left + 250 && mx < left + 298 ? 1 : 0;
    }

    private int noteX(int side) {
        return (width - W) / 2 + (side == 0 ? 26 : 175);
    }

    private int noteY() {
        return (height - H) / 2 + 45;
    }

    /** The page of notes under the pointer, or -1. */
    private int pageAt(double mx, double my) {
        if (spread == 0 || my < noteY() - 4 || my >= noteY() + NOTE_LINES * 9 + 2) return -1;
        for (int side = 0; side < 2; side++) {
            if (mx >= noteX(side) - 4 && mx < noteX(side) + NOTE_W + 4) return (spread - 1) * 2 + side;
        }
        return -1;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (pen == null) return super.charTyped(c, mods);
        pen.charTyped(c);
        return true;
    }

    /** The key came up: cast what is pointed at, or stay open to be read. */
    private void letGo() {
        if (pinned) return;
        if (picked >= 0) cast(picked);
        else pinned = true;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (!ClientPowers.KEY_WHEEL.matches(key, scan)) return super.keyReleased(key, scan, mods);
        letGo();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_PAGE_DOWN || key == GLFW.GLFW_KEY_PAGE_UP) {
            turn(key == GLFW.GLFW_KEY_PAGE_DOWN ? 1 : -1);
            return true;
        }
        if (pen != null && key != GLFW.GLFW_KEY_ESCAPE) {
            // writing: every key is the pen's, so that none of them closes the book or walks you off
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) pen.insertText("\n");
            else if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) moveLine(key == GLFW.GLFW_KEY_UP ? -1 : 1, Screen.hasShiftDown());
            else if (key == GLFW.GLFW_KEY_TAB) write(writing ^ 1);
            else pen.keyPressed(key);
            return true;
        }
        if (pinned && ClientPowers.KEY_WHEEL.matches(key, scan)) {
            minecraft.setScreen(null);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (!ClientPowers.KEY_WHEEL.matchesMouse(button)) return super.mouseReleased(mx, my, button);
        letGo();
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 1 && picked >= 0 && ENTRIES[picked].press == ClientTeleport.KEY_TELEPORT) {
            ClientTeleport.nextMode();
            return true;
        }
        if (button != 0) return super.mouseClicked(mx, my, button);
        int turn = turnAt(mx, my);
        if (turn != 0) {
            turn(turn);
            return true;
        }
        int page = pageAt(mx, my);
        if (page >= 0) {
            write(page);
            String text = GrimoireNotes.get(page);
            List<Line> lines = layout(text);
            Line l = lines.get(Math.max(0, Math.min(lines.size() - 1, (int) Math.floor((my - noteY()) / 9.0))));
            pen.setCursorPos(l.start + font.plainSubstrByWidth(shown(text, l), (int) Math.max(0.0, mx - noteX(page & 1))).length(), Screen.hasShiftDown());
            return true;
        }
        writing = -1;
        pen = null;
        if (picked >= 0) cast(picked);
        else if (!inside(mx, my)) minecraft.setScreen(null);
        return true;
    }

    private boolean inside(double mx, double my) {
        int left = (width - W) / 2, top = (height - H) / 2;
        return mx >= left && mx < left + W && my >= top && my < top + H;
    }

    @Override
    public void tick() {
        age++;
        // the key may have come up before the book was there to hear it
        if (!pinned && age > 1 && !PowerWheelScreen.held(ClientPowers.KEY_WHEEL)) letGo();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - last) / 1.0E9F);
        last = now;
        open = Math.min(1.0F, open + dt * 7.0F);
        float k = open * open * (3.0F - 2.0F * open);
        int left = (width - W) / 2, top = (height - H) / 2;

        // it comes up from below your hands, growing
        g.pose().pushPose();
        g.pose().translate(width / 2.0F, height / 2.0F + (1.0F - k) * 40.0F, 0.0F);
        g.pose().scale(0.55F + 0.45F * k, 0.55F + 0.45F * k, 1.0F);
        g.pose().translate(-width / 2.0F, -height / 2.0F, 0.0F);
        RenderSystem.enableBlend();
        g.blit(TEX, left, top, 0.0F, 0.0F, W, H, 512, 256);

        // the corners of the pages turn them
        int turn = turnAt(mx, my);
        overBack = turn < 0;
        overNext = turn > 0;
        if (spread > 0) {
            Component back = Component.translatable(spread == 1 ? "grimoire.asterian_astral.to_arts" : "grimoire.asterian_astral.back");
            g.drawString(font, back, left + 26, top + 179, overBack ? HEAD : FAINT, false);
        }
        if (spread < lastSpread()) {
            Component next = Component.translatable(spread == 0 ? "grimoire.asterian_astral.to_notes" : "grimoire.asterian_astral.next");
            g.drawString(font, next, left + 294 - font.width(next), top + 179, overNext ? HEAD : FAINT, false);
        }
        if (spread > 0) {
            notes(g, left, top);
            g.pose().popPose();
            return;
        }

        int x0 = left + 23, y0 = top + 44;
        picked = -1;
        if (open >= 1.0F && !overNext) {
            int col = Math.floorDiv(mx - x0 + 1, CELL), row = Math.floorDiv(my - y0 + 1, CELL);
            if (col >= 0 && col < COLS && row >= 0 && row * COLS + col < ENTRIES.length) picked = row * COLS + col;
        }
        centred(g, title, left + 87, top + 24, HEAD);
        for (int i = 0; i < ENTRIES.length; i++) {
            int x = x0 + (i % COLS) * CELL, y = y0 + (i / COLS) * CELL;
            RenderSystem.enableBlend();
            g.blit(TEX, x, y, 330.0F, i == picked ? 30.0F : 0.0F, 24, 24, 512, 256);
            g.renderItem(ENTRIES[i].icon, x + 4, y + 4);
        }

        int rx = left + 173, mid = left + 234, wide = 122;
        if (picked < 0) {
            centred(g, Component.translatable("grimoire.asterian_astral.contents"), mid, top + 24, HEAD);
            int y = lines(g, Component.translatable("grimoire.asterian_astral.intro"), rx, top + 46, wide, INK);
            // under the sigils, where the words that turn the page do not reach
            g.drawString(font, Component.translatable("grimoire.asterian_astral.level", ClientTelekinesis.level()), left + 26, top + 179, FAINT, false);
        } else {
            Entry e = ENTRIES[picked];
            Component name = Component.translatable("wheel.asterian_astral." + e.key);
            centred(g, name, mid, top + 24, HEAD);
            int y = lines(g, Component.translatable("grimoire.asterian_astral." + e.key), rx, top + 46, wide, INK) + 5;
            if (e.press == ClientTeleport.KEY_TELEPORT) {
                y = lines(g, Component.translatable("grimoire.asterian_astral.way." + ClientTeleport.modeKey()), rx, y, wide, HEAD) + 5;
            } else if (e.action == BLOCKS || e.action == FLIGHT_FX) {
                y = lines(g, Component.translatable("grimoire.asterian_astral.now", e.action == BLOCKS ? ClientHoles.blocksName() : TkFlight.effectsName()), rx, y, wide, HEAD) + 5;
            }
            y = Math.max(y, top + 164);
            boolean set = e.shown != null && !e.shown.isUnbound();
            Component key = !set ? Component.translatable("grimoire.asterian_astral.nokey")
                    : Component.translatable(e.withSneak ? "grimoire.asterian_astral.key_sneak" : "grimoire.asterian_astral.key", e.shown.getTranslatedKeyMessage());
            lines(g, key, rx, y, wide, FAINT);
        }
        g.pose().popPose();
    }

    /** Your own pages: what is written on them, the pen's cursor, and what is selected. */
    private void notes(GuiGraphics g, int left, int top) {
        for (int side = 0; side < 2; side++) {
            int page = (spread - 1) * 2 + side, x = noteX(side), y = noteY();
            centred(g, Component.translatable("grimoire.asterian_astral.notes", page + 1), left + (side == 0 ? 87 : 234), top + 24, HEAD);
            String text = GrimoireNotes.get(page);
            boolean mine = page == writing && pen != null;
            if (text.isEmpty() && !mine) {
                g.drawString(font, Component.translatable("grimoire.asterian_astral.blank"), x, y, FAINT, false);
                continue;
            }
            List<Line> lines = layout(text);
            int at = mine ? Math.min(pen.getCursorPos(), text.length()) : -1, sel = mine ? Math.min(pen.getSelectionPos(), text.length()) : -1;
            int from = Math.min(at, sel), to = Math.max(at, sel);
            for (int i = 0; i < lines.size(); i++) {
                Line l = lines.get(i);
                String s = shown(text, l);
                int ly = y + i * 9;
                if (mine && from != to && to > l.start && from < l.start + s.length() + 1) {
                    int a = Math.max(from, l.start) - l.start, b = Math.min(to, l.start + s.length()) - l.start;
                    g.fill(x + font.width(s.substring(0, Math.min(a, s.length()))), ly - 1, x + font.width(s.substring(0, Math.max(0, b))) + (to > l.start + s.length() ? 3 : 0), ly + 8, 0x554C3FD0);
                }
                g.drawString(font, s, x, ly, INK, false);
            }
            if (mine && age / 6 % 2 == 0) {
                int line = lineOf(lines, at);
                int cx = x + font.width(text.substring(lines.get(line).start, at).replace("\n", ""));
                g.fill(cx, y + line * 9 - 1, cx + 1, y + line * 9 + 8, INK);
            }
        }
    }

    private void centred(GuiGraphics g, Component text, int x, int y, int color) {
        g.drawString(font, text, x - font.width(text) / 2, y, color, false);
    }

    /** Writes it out down the page; returns where the next line would go. */
    private int lines(GuiGraphics g, Component text, int x, int y, int wide, int color) {
        for (FormattedCharSequence line : font.split(text, wide)) {
            g.drawString(font, line, x, y, color, false);
            y += 9;
        }
        return y;
    }
}
