package dev.asterion.astral;

/** What the server tells clients of the great effects as they happen: what it was. The rest is place, size and direction. */
public final class Blast {
    /** A quasar's jets light; a jet bites into new land; a great burst; a star strikes; the end's front starts out. */
    public static final int IGNITE = 0, BORE = 1, NOVA = 2, STAR = 3, END = 4, EAT = 5, BURST = 6, PARRY = 7;
    /** A quasar bursting where it hangs (its arrow: to the land below), and its shockwave striking that land. */
    public static final int SKY = 8, SLAM = 9;
    /** Settings of one player's own game, changed by a command. */
    public static final int FLASHING = 20;

    private Blast() {}
}
