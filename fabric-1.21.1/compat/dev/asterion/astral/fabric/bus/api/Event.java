package dev.asterion.astral.fabric.bus.api;

/** Something that happened in the game. This folder stands in for the parts of NeoForge the mod is written against. */
public abstract class Event {
    private boolean canceled;

    public final boolean isCanceled() {
        return canceled;
    }

    public final void setCanceled(boolean to) {
        canceled = to;
    }
}
