package dev.asterion.astral.fabric.fzzy;

import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralProjection;
import me.fzzyhmstrs.fzzy_config.annotations.TomlHeaderComment;
import me.fzzyhmstrs.fzzy_config.annotations.Translation;
import me.fzzyhmstrs.fzzy_config.config.Config;
import me.fzzyhmstrs.fzzy_config.config.ConfigSection;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedDouble;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;

/** Made by tools/fabric_settings.py from AstralConfig: do not change it here. */
@TomlHeaderComment(text = "A copy for the settings screen. What counts is config/asterian_astral-client.toml: change it there, or in the game.")
public class VisualSettings extends Config {
    public VisualSettings() {
        super(AstralProjection.id("visuals"));
    }

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedDouble meditationSeconds = FzzySettings.of(AstralConfig.MEDITATION_SECONDS);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean screenEffects = FzzySettings.of(AstralConfig.SCREEN_EFFECTS);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedDouble voidOpacity = FzzySettings.of(AstralConfig.VOID_OPACITY);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean auraSight = FzzySettings.of(AstralConfig.AURA_SIGHT);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedInt auraRange = FzzySettings.of(AstralConfig.AURA_RANGE);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean esp = FzzySettings.of(AstralConfig.ESP);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedInt espRange = FzzySettings.of(AstralConfig.ESP_RANGE);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean silverCord = FzzySettings.of(AstralConfig.SILVER_CORD);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedDouble ghostOpacity = FzzySettings.of(AstralConfig.GHOST_OPACITY);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean flightAnimations = FzzySettings.of(AstralConfig.FLIGHT_ANIMATIONS);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedEnum<CruisePose> cruisePose = new ValidatedEnum<>(CruisePose.valueOf(AstralConfig.CRUISE_POSE.getDefault().name()));

    /** Cruise of FlightPose, with names to read. */
    public enum CruisePose implements me.fzzyhmstrs.fzzy_config.util.EnumTranslatable {
        FLOWING, ARMS_DOWN, ARMS_OUT, ARMS_FORWARD;

        @Override
        public String prefix() {
            return "asterian_astral.settings.client.cruisePose";
        }
    }

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedEnum<BoostPose> boostPose = new ValidatedEnum<>(BoostPose.valueOf(AstralConfig.BOOST_POSE.getDefault().name()));

    /** Boost of FlightPose, with names to read. */
    public enum BoostPose implements me.fzzyhmstrs.fzzy_config.util.EnumTranslatable {
        ONE_FIST, BOTH_FISTS, ARMS_BACK;

        @Override
        public String prefix() {
            return "asterian_astral.settings.client.boostPose";
        }
    }

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedDouble pocketWallOpacity = FzzySettings.of(AstralConfig.POCKET_WALL_OPACITY);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean cameraSway = FzzySettings.of(AstralConfig.CAMERA_SWAY);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean hideHotbar = FzzySettings.of(AstralConfig.HIDE_HOTBAR);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedDouble orbitOpacity = FzzySettings.of(AstralConfig.ORBIT_OPACITY);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean solidView = FzzySettings.of(AstralConfig.SOLID_VIEW);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean dangerSense = FzzySettings.of(AstralConfig.DANGER_SENSE);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean powerEffects = FzzySettings.of(AstralConfig.POWER_EFFECTS);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean castCamera = FzzySettings.of(AstralConfig.CAST_CAMERA);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean riftView = FzzySettings.of(AstralConfig.RIFT_VIEW);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean riftViewShaders = FzzySettings.of(AstralConfig.RIFT_VIEW_SHADERS);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean blackHoleTakesBlocks = FzzySettings.of(AstralConfig.HOLE_BLOCKS);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean flightEffects = FzzySettings.of(AstralConfig.FLIGHT_EFFECTS);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedDouble vfxDensity = FzzySettings.of(AstralConfig.VFX_DENSITY);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedDouble screenShake = FzzySettings.of(AstralConfig.SCREEN_SHAKE);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean reduceFlashing = FzzySettings.of(AstralConfig.REDUCE_FLASHING);

    @Translation(prefix = "asterian_astral.settings.client")
    public ValidatedBoolean grimoire = FzzySettings.of(AstralConfig.GRIMOIRE);

    @Override
    public void onUpdateClient() {
        FzzySettings.push(this, AstralConfig.CLIENT_SPEC);
    }
}
