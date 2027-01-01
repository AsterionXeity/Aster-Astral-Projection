package dev.asterion.astral;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The sizes, counts and times of the great effects: numbers without an upper limit, changed with /astral set and kept in
 * config/asterian_astral-sizes.txt. The server's own count; it tells every client (they need them to draw).
 */
public final class Tune {
    /** {@code most} is only what the "max" preset sets, not a limit. */
    public static final class Key {
        public final String name, what;
        public final double normal, most;

        Key(String name, double normal, double most, String what) {
            this.name = name;
            this.normal = normal;
            this.most = most;
            this.what = what;
            KEYS.put(name, this);
        }

        public double get() {
            Double v = VALUES.get(name);
            return v == null ? normal : v;
        }

        public float f() {
            return (float) get();
        }

        public int i() {
            return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, Math.round(get())));
        }

        public boolean on() {
            return get() > 0.5;
        }
    }

    private static final Map<String, Key> KEYS = new LinkedHashMap<>();
    private static final Map<String, Double> VALUES = new ConcurrentHashMap<>();

    public static final Key PARTICLES = new Key("particles", 1_000_000, 8_000_000, "how many specks of light may be alive at once"),
            DENSITY = new Key("particles.density", 1.0, 4.0, "how many specks each effect lets go, times its own count"),
            DEBRIS = new Key("debris", 60_000, 400_000, "how many flying blocks may be in the air at once"),
            DEBRIS_DENSITY = new Key("debris.density", 1.0, 4.0, "how many blocks each blast throws, times its own count"),
            SHAKE = new Key("shake", 1.0, 2.0, "how hard great effects shake the view"),
            FOV = new Key("fov", 1.0, 2.0, "how hard great effects kick the field of view"),
            BLOOM = new Key("bloom", 1.0, 1.6, "how far bright light bleeds"),
            VOLUME = new Key("volume", 1.0, 2.0, "how loud great effects are"),
            DESTROY = new Key("destruction", 1.0, 1.0, "1: great effects destroy the land for good, 0: they leave it alone"),
            BEDROCK = new Key("destruction.bedrock", 0.0, 1.0, "1: bedrock goes too"),
            SCORCH = new Key("destruction.scorch", 1.0, 1.0, "1: what is left standing at the rim is burnt and glowing"),
            UNLOADED = new Key("destruction.unloaded", 1.0, 1.0, "1: reaches land nobody has loaded, loading or making it as it goes"),
            MILLIS = new Key("destruction.millis", 25.0, 45.0, "milliseconds of each server tick given to tearing the land down (a tick has 50)"),
            LOADS = new Key("destruction.loads", 96.0, 400.0, "how many unloaded chunks are fetched at the same time"),
            GROWTH = new Key("skill.growth", 1.0, 2.0, "how much your level adds to the size of great effects"),
            QUASAR_SIZE = new Key("quasar.size", 1.0, 5.0, "size of the quasar, its disc and its jets"),
            QUASAR_SECONDS = new Key("quasar.seconds", 24.0, 60.0, "how long the jets burn"),
            QUASAR_RADIUS = new Key("quasar.radius", 14.0, 70.0, "blocks: how wide a jet bores through the land"),
            QUASAR_BLAST = new Key("quasar.blast", 56.0, 260.0, "blocks: the crater when it goes out"),
            QUASAR_DAMAGE = new Key("quasar.damage", 12.0, 200.0, "hurt each half second in a jet"),
            QUASAR_COST = new Key("quasar.cost", 80.0, 0.0, "telekinetic focus it takes"),
            HOLE_SIZE = new Key("hole.size", 1.0, 6.0, "size of a black hole's horizon"),
            HOLE_RADIUS = new Key("hole.radius", 40.0, 300.0, "blocks: how far a black hole eats the land in the end (0: it only tears single blocks loose, as before)"),
            HOLE_SECONDS = new Key("hole.seconds", 75.0, 240.0, "how long a black hole lasts once it is thrown (fully charged a quarter more, and more again with your level)"),
            HOLE_CHARGE = new Key("hole.charge", 15.0, 15.0, "seconds of holding its key until a black hole is fully charged"),
            HOLE_CHARGED = new Key("hole.charged", 3.0, 4.0, "how many times hole.radius a fully charged black hole eats (let go at once: a fifth of it)"),
            STAR_SIZE = new Key("star.size", 1.0, 6.0, "size of a star pulled from the sky"),
            STAR_BLAST = new Key("star.blast", 34.0, 220.0, "blocks: the crater of a thrown star, fully charged"),
            STAR_DAMAGE = new Key("star.damage", 60.0, 1000.0, "hurt at the heart of its blast, fully charged"),
            STAR_COST = new Key("star.cost", 60.0, 0.0, "telekinetic focus it takes"),
            STRIKE_BLAST = new Key("strike.blast", 5.0, 30.0, "blocks: the crater of each falling star of a constellation (the great one: three times it)"),
            END_RADIUS = new Key("end.radius", 256.0, 4096.0, "blocks: how far the end of the world reaches"),
            END_SPEED = new Key("end.speed", 1.0, 3.0, "how fast the end of the world spreads"),
            END_SIZE = new Key("end.size", 1.0, 3.0, "size of what hangs in the sky at the end of the world"),
            END_DAMAGE = new Key("end.damage", 40.0, 1000.0, "hurt by the front of the end of the world"),
            END_COST = new Key("end.cost", 100.0, 0.0, "telekinetic focus it takes"),
            SHIELD_SIZE = new Key("shield.size", 1.0, 3.0, "size of the shield"),
            THROW_BLAST = new Key("throw.blast", 2.5, 24.0, "blocks: the crater where a block thrown by telekinesis lands (0: none)");

    private Tune() {}

    public static Collection<Key> keys() {
        return KEYS.values();
    }

    public static Key find(String name) {
        return KEYS.get(name.toLowerCase(Locale.ROOT));
    }

    public static Map<String, Double> all() {
        return new LinkedHashMap<>(VALUES);
    }

    public static void set(Key k, double v) {
        if (Double.isNaN(v)) return;
        if (v == k.normal) VALUES.remove(k.name);
        else VALUES.put(k.name, v);
    }

    /** What the server says they are. */
    public static void take(Map<String, Double> values) {
        VALUES.clear();
        VALUES.putAll(values);
    }

    /** "normal", "max", or a number: every size and count so many times its normal self. */
    public static boolean preset(String name) {
        switch (name) {
            case "normal" -> VALUES.clear();
            case "max" -> {
                for (Key k : KEYS.values()) set(k, k.most);
            }
            case "gentle" -> {
                VALUES.clear();
                set(DESTROY, 0.0);
                set(SHAKE, 0.5);
                set(FOV, 0.5);
                set(PARTICLES, 250_000);
                set(DENSITY, 0.4);
                set(DEBRIS_DENSITY, 0.3);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** As people write numbers: 1000000, 1.5, never 1.0E6. */
    public static String show(double v) {
        return v == Math.rint(v) && Math.abs(v) < 1.0E15 ? Long.toString((long) v) : java.math.BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
    }

    private static Path file() {
        return Path.of("config", "asterian_astral-sizes.txt");
    }

    public static void load() {
        VALUES.clear();
        try {
            if (!Files.exists(file())) return;
            for (String l : Files.readAllLines(file())) {
                int at = l.indexOf('=');
                if (at < 0 || l.startsWith("#")) continue;
                Key k = find(l.substring(0, at).trim());
                try {
                    if (k != null) set(k, Double.parseDouble(l.substring(at + 1).trim()));
                } catch (NumberFormatException bad) {
                    AstralProjection.LOG.warn("{}: not a number: {}", file(), l);
                }
            }
        } catch (IOException ex) {
            AstralProjection.LOG.warn("Could not read {}", file(), ex);
        }
    }

    public static void save() {
        List<String> out = new ArrayList<>();
        out.add("# Sizes of the great effects (change them in game with /astral set <name> <number>). No upper limits.");
        for (Key k : KEYS.values()) if (VALUES.containsKey(k.name)) out.add(k.name + " = " + show(k.get()));
        try {
            Files.createDirectories(file().getParent());
            Files.write(file(), out);
        } catch (IOException ex) {
            AstralProjection.LOG.warn("Could not write {}", file(), ex);
        }
    }
}
