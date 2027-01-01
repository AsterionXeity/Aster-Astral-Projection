package dev.asterion.astral.fabric.fzzy;

import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.fabric.neoforge.common.ModConfigSpec;
import java.lang.reflect.Field;
import java.util.function.BooleanSupplier;
import me.fzzyhmstrs.fzzy_config.api.ConfigApiJava;
import me.fzzyhmstrs.fzzy_config.api.RegisterType;
import me.fzzyhmstrs.fzzy_config.config.Config;
import me.fzzyhmstrs.fzzy_config.config.ConfigSection;
import me.fzzyhmstrs.fzzy_config.validation.ValidatedField;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedDouble;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedNumber.WidgetType;

/**
 * The settings screen on Fabric, by Fzzy Config, which also gives Mod Menu its settings button. Only loaded when Fzzy Config
 * is there. The mod's own two files stay what counts: the screen starts from them, and what it changes goes back into them.
 */
public final class FzzySettings {
    /** Whether the powers' settings are ours to change for good: no one else's server is joined. */
    static BooleanSupplier own = () -> false;
    private static boolean busy;

    public static void common() {
        show(new PowerSettings(), PowerSettings::new, RegisterType.BOTH, AstralConfig.SERVER_SPEC);
    }

    public static void client(BooleanSupplier ours) {
        own = ours;
        show(new VisualSettings(), VisualSettings::new, RegisterType.CLIENT, AstralConfig.CLIENT_SPEC);
    }

    private static <T extends Config> void show(T c, java.util.function.Supplier<T> fresh, RegisterType type, ModConfigSpec spec) {
        pull(c, spec);
        c.getDir().mkdirs(); // Fzzy watches the folder for changes, so it has to be there
        ConfigApiJava.registerConfig(c, fresh, type);
        spec.changed = () -> pull(c, spec);
    }

    private interface Pair {
        void of(ValidatedField<Object> field, ModConfigSpec.ConfigValue<Object> value);
    }

    @SuppressWarnings("unchecked")
    private static void each(Object from, String group, ModConfigSpec spec, Pair to) {
        try {
            for (Field f : from.getClass().getFields()) {
                Object o = f.get(from);
                if (o instanceof ConfigSection s) each(s, f.getName() + ".", spec, to);
                else if (o instanceof ValidatedField<?> v) to.of((ValidatedField<Object>) v, (ModConfigSpec.ConfigValue<Object>) spec.values().get(group + f.getName()));
            }
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** A choice goes by another class on the screen, where its names can be read: the same one, as the other side knows it. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object like(Object from, Object there) {
        return from instanceof Enum<?> e && there instanceof Enum<?> t ? Enum.valueOf((Class) t.getDeclaringClass(), e.name()) : from;
    }

    /** From the files to the screen. */
    private static void pull(Config c, ModConfigSpec spec) {
        if (busy) return;
        each(c, "client.", spec, (f, v) -> {
            Object to = like(v.mine(), f.get());
            if (!f.get().equals(to)) f.accept(to);
        });
    }

    /** From the screen to the files. */
    static void push(Config c, ModConfigSpec spec) {
        busy = true;
        try {
            each(c, "client.", spec, (f, v) -> v.set(like(f.get(), v.mine())));
            spec.save();
        } finally {
            busy = false;
        }
    }

    // ------------------------------------------------------------------ kinds of settings

    static ValidatedBoolean of(ModConfigSpec.BooleanValue v) {
        return new ValidatedBoolean(v.getDefault());
    }

    static ValidatedInt of(ModConfigSpec.IntValue v) {
        return new ValidatedInt(v.getDefault(), v.max, v.min, v.max - (long) v.min > 500 ? WidgetType.TEXTBOX : WidgetType.SLIDER);
    }

    static ValidatedDouble of(ModConfigSpec.DoubleValue v) {
        return new ValidatedDouble(v.getDefault(), v.max, v.min, v.max - v.min > 500.0 ? WidgetType.TEXTBOX : WidgetType.SLIDER);
    }

    private FzzySettings() {}
}
