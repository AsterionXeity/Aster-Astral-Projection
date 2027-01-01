package dev.asterion.astral.fabric.neoforge.client.settings;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * A key that can want Shift, Ctrl or Alt held with it, which the game's own cannot. Several may share one key: the one
 * whose modifier is held is pressed, and the game's own mapping of that key only when none is.
 */
public final class AstralKey extends KeyMapping {
    public static final List<AstralKey> ALL = new ArrayList<>();
    private final KeyModifier first;
    private KeyModifier modifier;

    public AstralKey(String name, KeyConflictContext where, KeyModifier modifier, InputConstants.Type type, int code, String category) {
        super(name, type, code, category);
        this.first = this.modifier = modifier;
        ALL.add(this);
    }

    public AstralKey(String name, KeyConflictContext where, InputConstants.Type type, int code, String category) {
        this(name, where, KeyModifier.NONE, type, code, category);
    }

    public KeyModifier getKeyModifier() {
        return modifier;
    }

    public InputConstants.Key getKey() {
        return KeyBindingHelper.getBoundKeyOf(this);
    }

    public void setKeyModifierAndCode(KeyModifier with, InputConstants.Key key) {
        setKey(key);
        modifier = key.equals(InputConstants.UNKNOWN) ? KeyModifier.NONE : with;
        save();
    }

    public void setToDefault() {
        setKeyModifierAndCode(first, getDefaultKey());
    }

    /** The reset buttons of the key screen come through here. */
    @Override
    public void setKey(InputConstants.Key key) {
        super.setKey(key);
        if (key.equals(getDefaultKey()) && modifier != first) {
            modifier = first;
            save();
        }
    }

    @Override
    public boolean isDefault() {
        return super.isDefault() && modifier == first;
    }

    @Override
    public boolean isDown() {
        return super.isDown() && Minecraft.getInstance().screen == null && modifier.held();
    }

    @Override
    public boolean same(KeyMapping other) {
        return super.same(other) && (other instanceof AstralKey k ? k.modifier : KeyModifier.NONE) == modifier;
    }

    @Override
    public Component getTranslatedKeyMessage() {
        return modifier == null ? super.getTranslatedKeyMessage() : modifier.with(super.getTranslatedKeyMessage());
    }

    // ------------------------------------------------------------------ pressed

    /** Those on a key that are to answer it now: with the held modifier if any want it, else those that want none. */
    public static List<AstralKey> answering(InputConstants.Key key) {
        List<AstralKey> plain = new ArrayList<>(2), with = new ArrayList<>(2);
        for (AstralKey k : ALL) {
            if (!k.getKey().equals(key)) continue;
            if (k.modifier == KeyModifier.NONE) plain.add(k);
            else if (k.modifier.held()) with.add(k);
        }
        return with.isEmpty() ? plain : with;
    }

    // ------------------------------------------------------------------ kept

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("asterian_astral-keys.txt");
    }

    /** The game keeps the keys itself; what is held with them is kept here. */
    private static void save() {
        TreeMap<String, String> all = new TreeMap<>();
        for (AstralKey k : ALL) if (k.modifier != k.first) all.put(k.getName(), k.modifier.name());
        StringBuilder s = new StringBuilder();
        all.forEach((n, m) -> s.append(n).append('=').append(m).append('\n'));
        try {
            Files.writeString(file(), s);
        } catch (IOException ex) {
            dev.asterion.astral.AstralProjection.LOG.warn("Could not keep the key modifiers", ex);
        }
    }

    public static void load() {
        try {
            if (!Files.exists(file())) return;
            for (String l : Files.readAllLines(file())) {
                int i = l.indexOf('=');
                if (i > 0) for (AstralKey k : ALL) if (k.getName().equals(l.substring(0, i))) k.modifier = KeyModifier.valueOf(l.substring(i + 1).trim());
            }
        } catch (IOException | IllegalArgumentException ex) {
            dev.asterion.astral.AstralProjection.LOG.warn("Could not read the key modifiers", ex);
        }
    }
}
