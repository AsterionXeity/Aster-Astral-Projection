package dev.asterion.astral.fabric.neoforge.client.gui;

import net.minecraft.resources.ResourceLocation;

public final class VanillaGuiLayers {
    public static final ResourceLocation CROSSHAIR = of("crosshair"), HOTBAR = of("hotbar"), PLAYER_HEALTH = of("player_health"), ARMOR_LEVEL = of("armor_level"),
            FOOD_LEVEL = of("food_level"), AIR_LEVEL = of("air_level"), VEHICLE_HEALTH = of("vehicle_health"), EXPERIENCE_BAR = of("experience_bar"),
            EXPERIENCE_LEVEL = of("experience_level"), SELECTED_ITEM_NAME = of("selected_item_name"), JUMP_METER = of("jump_meter"), EFFECTS = of("effects"),
            BOSS_OVERLAY = of("boss_overlay"), SCOREBOARD_SIDEBAR = of("scoreboard_sidebar"), OVERLAY_MESSAGE = of("overlay_message"), TITLE = of("title"),
            CHAT = of("chat"), TAB_LIST = of("tab_list"), CAMERA_OVERLAYS = of("camera_overlays"), SLEEP_OVERLAY = of("sleep_overlay");

    private static ResourceLocation of(String name) {
        return ResourceLocation.withDefaultNamespace(name);
    }

    private VanillaGuiLayers() {}
}
