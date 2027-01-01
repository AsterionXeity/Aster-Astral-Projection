package dev.asterion.astral.fabric.neoforge.client.event;

import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.world.InteractionHand;

public abstract class InputEvent extends Event {
    public static final class MouseScrollingEvent extends InputEvent {
        private final double dy;

        public MouseScrollingEvent(double dy) {
            this.dy = dy;
        }

        public double getScrollDeltaY() {
            return dy;
        }
    }

    public static final class InteractionKeyMappingTriggered extends InputEvent {
        private final int button;
        private boolean swing = true;

        public InteractionKeyMappingTriggered(int button) {
            this.button = button;
        }

        public boolean isAttack() {
            return button == 0;
        }

        public boolean isUseItem() {
            return button == 1;
        }

        public boolean isPickBlock() {
            return button == 2;
        }

        public InteractionHand getHand() {
            return InteractionHand.MAIN_HAND;
        }

        public void setSwingHand(boolean to) {
            swing = to;
        }

        public boolean shouldSwingHand() {
            return swing;
        }
    }
}
