package dev.asterion.astral.fabric.neoforge.client.event;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.client.gui.screens.Screen;

public abstract class ScreenEvent extends Event {
    public static final class Opening extends ScreenEvent {
        private final Screen screen;

        public Opening(Screen screen) {
            this.screen = screen;
        }

        public Screen getNewScreen() {
            return screen;
        }
    }
}
