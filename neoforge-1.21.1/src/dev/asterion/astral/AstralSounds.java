package dev.asterion.astral;

import net.minecraft.sounds.SoundEvent;

/**
 * The mod's own sounds (tools/make_sounds.py makes them). They are named, not registered: the game sends such a sound by
 * its name, so a client and a server need not agree on a list of them.
 */
public final class AstralSounds {
    /** A quiet loop: a gate standing open, and the pocket realm. */
    public static final SoundEvent HUM = of("astral_hum");
    public static final SoundEvent RIFT_OPEN = of("rift_open");
    public static final SoundEvent RIFT_PASS = of("rift_pass");

    private static SoundEvent of(String name) {
        return SoundEvent.createVariableRangeEvent(AstralProjection.id(name));
    }

    private AstralSounds() {}
}
