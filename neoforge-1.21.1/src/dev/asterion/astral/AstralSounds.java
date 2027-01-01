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
    /** A constellation: the sky opening, a star falling, a star landing, the stars drawing together, the great star landing. */
    public static final SoundEvent STAR_CALL = of("star_call");
    public static final SoundEvent STAR_FALL = of("star_fall");
    public static final SoundEvent STAR_IMPACT = of("star_impact");
    public static final SoundEvent STAR_GATHER = of("star_gather");
    public static final SoundEvent STAR_GREAT = of("star_great");
    /** A black hole falling in on itself and bursting. */
    public static final SoundEvent HOLE_BURST = of("hole_burst");

    /** A quasar: gathering, its jets lighting, burning, falling in on itself; and any great burst. */
    public static final SoundEvent QUASAR_GATHER = of("quasar_gather"), QUASAR_IGNITE = of("quasar_ignite"), QUASAR_BURN = of("quasar_burn"),
            QUASAR_COLLAPSE = of("quasar_collapse"), NOVA = of("nova"), END_OMEN = of("end_omen"), END_WAVE = of("end_wave"),
            /** The draught into a hole (a loop), a piece of the land torn loose, and one going over the edge. */
            HOLE_PULL = of("hole_pull"), HOLE_CHARGE = of("hole_charge"), BLOCK_RIP = of("block_rip"), BLOCK_SWALLOW = of("block_swallow");

    private static SoundEvent of(String name) {
        return SoundEvent.createVariableRangeEvent(AstralProjection.id(name));
    }

    private AstralSounds() {}
}
