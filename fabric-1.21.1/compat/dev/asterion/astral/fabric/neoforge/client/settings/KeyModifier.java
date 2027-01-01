package dev.asterion.astral.fabric.neoforge.client.settings;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public enum KeyModifier {
    SHIFT, CONTROL, ALT, NONE;

    /** Whether it is held right now; none always is. */
    public boolean held() {
        return switch (this) {
            case SHIFT -> Screen.hasShiftDown();
            case CONTROL -> Screen.hasControlDown();
            case ALT -> Screen.hasAltDown();
            case NONE -> true;
        };
    }

    public static KeyModifier now() {
        return Screen.hasControlDown() ? CONTROL : Screen.hasShiftDown() ? SHIFT : Screen.hasAltDown() ? ALT : NONE;
    }

    public static boolean isModifier(InputConstants.Key key) {
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() >= 340 && key.getValue() <= 347;
    }

    public Component with(Component key) {
        return this == NONE ? key : Component.literal(switch (this) {
            case SHIFT -> "Shift + ";
            case CONTROL -> "Ctrl + ";
            default -> "Alt + ";
        }).append(key);
    }
}
