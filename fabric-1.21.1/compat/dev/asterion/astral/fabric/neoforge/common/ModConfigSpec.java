package dev.asterion.astral.fabric.neoforge.common;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;

/** Settings in a file of the config folder, written with what each means. A server's are told to those who join it. */
public final class ModConfigSpec {
    private final Map<String, ConfigValue<?>> values;
    private Path file;
    /** Called whenever settings of our own have changed: the settings screen, if there is one, follows. */
    public Runnable changed = () -> {};

    private ModConfigSpec(Map<String, ConfigValue<?>> values) {
        this.values = values;
    }

    /** Every setting by its place in the file, in order. */
    public Map<String, ConfigValue<?>> values() {
        return values;
    }

    // ------------------------------------------------------------------ the file

    public void open(String name) {
        file = FabricLoader.getInstance().getConfigDir().resolve(name);
        if (Files.exists(file)) {
            try {
                String in = "";
                for (String l : Files.readAllLines(file)) {
                    l = l.trim();
                    if (l.isEmpty() || l.startsWith("#")) continue;
                    if (l.startsWith("[") && l.endsWith("]")) {
                        in = l.substring(1, l.length() - 1).trim() + ".";
                        continue;
                    }
                    int i = l.indexOf('=');
                    ConfigValue<?> v = i < 0 ? null : values.get(in + l.substring(0, i).trim());
                    if (v != null) v.read(l.substring(i + 1).trim(), false);
                }
            } catch (IOException ex) {
                dev.asterion.astral.AstralProjection.LOG.warn("Could not read {}", file, ex);
            }
        }
        save();
    }

    public void save() {
        changed.run();
        if (file == null) return;
        StringBuilder s = new StringBuilder();
        String in = null;
        for (Map.Entry<String, ConfigValue<?>> e : values.entrySet()) {
            int dot = e.getKey().lastIndexOf('.');
            String group = e.getKey().substring(0, Math.max(0, dot));
            if (!group.equals(in)) {
                if (in != null) s.append('\n');
                s.append('[').append(group).append("]\n");
                in = group;
            }
            ConfigValue<?> v = e.getValue();
            for (String c : v.comment) s.append("\t# ").append(c).append('\n');
            s.append('\t').append(e.getKey().substring(dot + 1)).append(" = ").append(v.written()).append('\n');
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, s);
        } catch (IOException ex) {
            dev.asterion.astral.AstralProjection.LOG.warn("Could not write {}", file, ex);
        }
    }

    // ------------------------------------------------------------------ told to others

    public Map<String, String> told() {
        Map<String, String> all = new LinkedHashMap<>();
        values.forEach((k, v) -> all.put(k, v.own()));
        return all;
    }

    public void hear(Map<String, String> from) {
        from.forEach((k, t) -> {
            ConfigValue<?> v = values.get(k);
            if (v != null) v.read(t, true);
        });
    }

    public void forgetHeard() {
        values.values().forEach(v -> v.heard = null);
        changed.run();
    }

    // ------------------------------------------------------------------ settings

    public abstract static class ConfigValue<T> implements Supplier<T> {
        final T first;
        final List<String> comment = new ArrayList<>();
        final String translation;
        volatile T is, heard;
        ModConfigSpec spec;

        ConfigValue(T first, List<String> comment, String translation) {
            this.first = this.is = first;
            this.comment.addAll(comment);
            this.translation = translation;
        }

        @Override
        public T get() {
            T h = heard;
            return h != null ? h : is;
        }

        /** What is set here, whatever a server says. */
        public T mine() {
            return is;
        }

        public T getDefault() {
            return first;
        }

        public String translation() {
            return translation;
        }

        public void set(T to) {
            is = fit(to);
        }

        public void save() {
            spec.save();
        }

        T fit(T to) {
            return to;
        }

        abstract T parse(String s);

        String own() {
            return String.valueOf(is);
        }

        String written() {
            return own();
        }

        void read(String s, boolean from) {
            try {
                T v = fit(parse(s.replace("\"", "")));
                if (from) heard = v;
                else is = v;
            } catch (RuntimeException ignored) {
                // not a value: what there was stays
            }
        }
    }

    public static final class BooleanValue extends ConfigValue<Boolean> {
        BooleanValue(boolean first, List<String> comment, String translation) {
            super(first, comment, translation);
        }

        @Override
        Boolean parse(String s) {
            return Boolean.parseBoolean(s);
        }

        public boolean getAsBoolean() {
            return get();
        }
    }

    public static final class IntValue extends ConfigValue<Integer> {
        public final int min, max;

        IntValue(int first, int min, int max, List<String> comment, String translation) {
            super(first, comment, translation);
            this.min = min;
            this.max = max;
            this.comment.add("Range: " + min + " ~ " + max);
        }

        @Override
        Integer fit(Integer to) {
            return Math.max(min, Math.min(max, to));
        }

        @Override
        Integer parse(String s) {
            return (int) Double.parseDouble(s);
        }
    }

    public static final class DoubleValue extends ConfigValue<Double> {
        public final double min, max;

        DoubleValue(double first, double min, double max, List<String> comment, String translation) {
            super(first, comment, translation);
            this.min = min;
            this.max = max;
            this.comment.add("Range: " + min + " ~ " + max);
        }

        @Override
        Double fit(Double to) {
            return Double.isNaN(to) ? first : Math.max(min, Math.min(max, to));
        }

        @Override
        Double parse(String s) {
            return Double.parseDouble(s);
        }
    }

    public static final class EnumValue<E extends Enum<E>> extends ConfigValue<E> {
        EnumValue(E first, List<String> comment, String translation) {
            super(first, comment, translation);
            this.comment.add("Allowed: " + String.join(", ", java.util.Arrays.stream(first.getDeclaringClass().getEnumConstants()).map(Enum::name).toList()));
        }

        @Override
        E parse(String s) {
            return Enum.valueOf(first.getDeclaringClass(), s.trim().toUpperCase(Locale.ROOT));
        }

        @Override
        String written() {
            return '"' + own() + '"';
        }
    }

    public static final class Builder {
        private final Map<String, ConfigValue<?>> values = new LinkedHashMap<>();
        private final List<String> path = new ArrayList<>(), comment = new ArrayList<>();
        private String translation = "";

        public Builder push(String to) {
            path.add(to);
            comment.clear();
            return this;
        }

        public Builder pop() {
            path.remove(path.size() - 1);
            return this;
        }

        public Builder comment(String... lines) {
            comment.addAll(List.of(lines));
            return this;
        }

        public Builder translation(String key) {
            translation = key;
            return this;
        }

        private <V extends ConfigValue<?>> V add(String name, V v) {
            values.put(String.join(".", path) + "." + name, v);
            comment.clear();
            return v;
        }

        public BooleanValue define(String name, boolean first) {
            return add(name, new BooleanValue(first, comment, translation));
        }

        public IntValue defineInRange(String name, int first, int min, int max) {
            return add(name, new IntValue(first, min, max, comment, translation));
        }

        public DoubleValue defineInRange(String name, double first, double min, double max) {
            return add(name, new DoubleValue(first, min, max, comment, translation));
        }

        public <E extends Enum<E>> EnumValue<E> defineEnum(String name, E first) {
            return add(name, new EnumValue<>(first, comment, translation));
        }

        public ModConfigSpec build() {
            ModConfigSpec s = new ModConfigSpec(values);
            values.values().forEach(v -> v.spec = s);
            return s;
        }
    }
}
