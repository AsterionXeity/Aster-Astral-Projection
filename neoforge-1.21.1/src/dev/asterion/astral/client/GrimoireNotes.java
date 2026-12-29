package dev.asterion.astral.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.asterion.astral.AstralProjection;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * What you have written in your grimoire: plain pages of text, kept on this computer in
 * config/asterian_astral-grimoire.json, the same in every world and on every server.
 */
final class GrimoireNotes {
    static final int MAX_PAGES = 40;
    private static List<String> pages;
    private static boolean dirty;

    private GrimoireNotes() {}

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("asterian_astral-grimoire.json");
    }

    private static void load() {
        if (pages != null) return;
        pages = new ArrayList<>();
        Path f = file();
        if (!Files.isRegularFile(f)) return;
        try {
            JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement e : o.getAsJsonArray("pages")) {
                if (pages.size() < MAX_PAGES) pages.add(e.getAsString());
            }
        } catch (IOException | RuntimeException ex) {
            // unreadable: left where it is under another name, and the book starts empty
            AstralProjection.LOG.warn("Could not read the grimoire's notes", ex);
            try {
                Files.move(f, f.resolveSibling("asterian_astral-grimoire.broken.json"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
            }
            pages.clear();
        }
    }

    static String get(int page) {
        load();
        return page < pages.size() ? pages.get(page) : "";
    }

    static void set(int page, String text) {
        load();
        if (page < 0 || page >= MAX_PAGES) return;
        while (pages.size() <= page) pages.add("");
        if (!pages.get(page).equals(text)) {
            pages.set(page, text);
            dirty = true;
        }
    }

    /** How many pages there are up to the last one with anything on it. */
    static int written() {
        load();
        int n = pages.size();
        while (n > 0 && pages.get(n - 1).isEmpty()) n--;
        return n;
    }

    static void save() {
        if (!dirty || pages == null) return;
        while (!pages.isEmpty() && pages.get(pages.size() - 1).isEmpty()) pages.remove(pages.size() - 1);
        JsonArray a = new JsonArray();
        for (String p : pages) a.add(p);
        JsonObject o = new JsonObject();
        o.add("pages", a);
        Path f = file(), tmp = f.resolveSibling("asterian_astral-grimoire.json.tmp");
        try {
            Files.createDirectories(f.getParent());
            Files.writeString(tmp, o.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (IOException ex) {
            AstralProjection.LOG.warn("Could not save the grimoire's notes", ex);
        }
    }
}
