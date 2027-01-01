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
@TomlHeaderComment(text = "A copy for the settings screen. What counts is config/asterian_astral-server.toml: change it there, or in the game.")
public class PowerSettings extends Config {
    public PowerSettings() {
        super(AstralProjection.id("abilities"));
    }

    @Translation(prefix = "asterian_astral.settings")
    public Projection projection = new Projection();

    public static class Projection extends ConfigSection {
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedDouble maxRange = FzzySettings.of(AstralConfig.MAX_RANGE);
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedInt maxDurationSeconds = FzzySettings.of(AstralConfig.MAX_DURATION);
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedBoolean creativeUnlimited = FzzySettings.of(AstralConfig.CREATIVE_UNLIMITED);
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedInt cooldownSeconds = FzzySettings.of(AstralConfig.COOLDOWN);
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedDouble returnDelaySeconds = FzzySettings.of(AstralConfig.RETURN_DELAY);
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedDouble reentryWindowSeconds = FzzySettings.of(AstralConfig.REENTRY_WINDOW);
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedDouble flySpeed = FzzySettings.of(AstralConfig.FLY_SPEED);
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedBoolean phaseThroughBlocks = FzzySettings.of(AstralConfig.PHASE);
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedBoolean requireGround = FzzySettings.of(AstralConfig.REQUIRE_GROUND);
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedBoolean bodyDamageTransfers = FzzySettings.of(AstralConfig.DAMAGE_TRANSFERS);
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedBoolean visibleToMortals = FzzySettings.of(AstralConfig.VISIBLE_TO_MORTALS);
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedBoolean touchToReturn = FzzySettings.of(AstralConfig.TOUCH_RETURN);
        @Translation(prefix = "asterian_astral.settings.projection")
        public ValidatedBoolean allowPlaneShift = FzzySettings.of(AstralConfig.ALLOW_PLANE_SHIFT);
    }

    @Translation(prefix = "asterian_astral.settings")
    public Telekinesis telekinesis = new Telekinesis();

    public static class Telekinesis extends ConfigSection {
        @Translation(prefix = "asterian_astral.settings.telekinesis")
        public ValidatedBoolean enabled = FzzySettings.of(AstralConfig.TK_ENABLED);
        @Translation(prefix = "asterian_astral.settings.telekinesis")
        public ValidatedDouble reach = FzzySettings.of(AstralConfig.TK_REACH);
        @Translation(prefix = "asterian_astral.settings.telekinesis")
        public ValidatedInt capacity = FzzySettings.of(AstralConfig.TK_CAPACITY);
        @Translation(prefix = "asterian_astral.settings.telekinesis")
        public ValidatedDouble maxHardness = FzzySettings.of(AstralConfig.TK_MAX_HARDNESS);
        @Translation(prefix = "asterian_astral.settings.telekinesis")
        public ValidatedDouble throwDamage = FzzySettings.of(AstralConfig.TK_THROW_DAMAGE);
        @Translation(prefix = "asterian_astral.settings.telekinesis")
        public ValidatedBoolean affectsPlayers = FzzySettings.of(AstralConfig.TK_AFFECTS_PLAYERS);
        @Translation(prefix = "asterian_astral.settings.telekinesis")
        public ValidatedBoolean flight = FzzySettings.of(AstralConfig.TK_FLIGHT);
        @Translation(prefix = "asterian_astral.settings.telekinesis")
        public ValidatedBoolean shield = FzzySettings.of(AstralConfig.TK_SHIELD);
        @Translation(prefix = "asterian_astral.settings.telekinesis")
        public ValidatedDouble restRegenSeconds = FzzySettings.of(AstralConfig.TK_FOCUS_REGEN);
        @Translation(prefix = "asterian_astral.settings.telekinesis")
        public ValidatedDouble focusCostMultiplier = FzzySettings.of(AstralConfig.TK_COST);
    }

    @Translation(prefix = "asterian_astral.settings")
    public Gravity gravity = new Gravity();

    public static class Gravity extends ConfigSection {
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedBoolean holes = FzzySettings.of(AstralConfig.BH_ENABLED);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedDouble reach = FzzySettings.of(AstralConfig.BH_RADIUS);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedDouble seconds = FzzySettings.of(AstralConfig.BH_SECONDS);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedDouble focusCost = FzzySettings.of(AstralConfig.BH_COST);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedDouble crushDamage = FzzySettings.of(AstralConfig.BH_DAMAGE);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedBoolean tearBlocks = FzzySettings.of(AstralConfig.BH_TEAR_BLOCKS);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedDouble maxHardness = FzzySettings.of(AstralConfig.BH_MAX_HARDNESS);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedBoolean affectsPlayers = FzzySettings.of(AstralConfig.BH_AFFECTS_PLAYERS);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedBoolean starEnabled = FzzySettings.of(AstralConfig.STAR_ENABLED);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedInt starCount = FzzySettings.of(AstralConfig.STAR_COUNT);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedDouble starRadius = FzzySettings.of(AstralConfig.STAR_RADIUS);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedDouble starDamage = FzzySettings.of(AstralConfig.STAR_DAMAGE);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedDouble starFinalDamage = FzzySettings.of(AstralConfig.STAR_FINAL_DAMAGE);
        @Translation(prefix = "asterian_astral.settings.gravity")
        public ValidatedDouble starCost = FzzySettings.of(AstralConfig.STAR_COST);
    }

    @Translation(prefix = "asterian_astral.settings")
    public Skill skill = new Skill();

    public static class Skill extends ConfigSection {
        @Translation(prefix = "asterian_astral.settings.skill")
        public ValidatedBoolean meditation = FzzySettings.of(AstralConfig.MEDITATE);
        @Translation(prefix = "asterian_astral.settings.skill")
        public ValidatedDouble meditationSeconds = FzzySettings.of(AstralConfig.MEDITATE_REGEN);
        @Translation(prefix = "asterian_astral.settings.skill")
        public ValidatedDouble meditationSpeedPerLevel = FzzySettings.of(AstralConfig.MEDITATE_PER_LEVEL);
        @Translation(prefix = "asterian_astral.settings.skill")
        public ValidatedDouble meditationSkillPerSecond = FzzySettings.of(AstralConfig.MEDITATE_XP);
        @Translation(prefix = "asterian_astral.settings.skill")
        public ValidatedInt maxLevel = FzzySettings.of(AstralConfig.SKILL_MAX_LEVEL);
        @Translation(prefix = "asterian_astral.settings.skill")
        public ValidatedDouble focusPerLevel = FzzySettings.of(AstralConfig.SKILL_FOCUS_PER_LEVEL);
        @Translation(prefix = "asterian_astral.settings.skill")
        public ValidatedDouble powerPerLevel = FzzySettings.of(AstralConfig.SKILL_POWER_PER_LEVEL);
        @Translation(prefix = "asterian_astral.settings.skill")
        public ValidatedDouble gainMultiplier = FzzySettings.of(AstralConfig.SKILL_GAIN);
        @Translation(prefix = "asterian_astral.settings.skill")
        public ValidatedDouble groupMeditationBonus = FzzySettings.of(AstralConfig.GROUP_MEDITATION);
        @Translation(prefix = "asterian_astral.settings.skill")
        public ValidatedBoolean constellationTree = FzzySettings.of(AstralConfig.SKILL_TREE);
    }

    @Translation(prefix = "asterian_astral.settings")
    public Powers powers = new Powers();

    public static class Powers extends ConfigSection {
        @Translation(prefix = "asterian_astral.settings.powers")
        public ValidatedBoolean riftGates = FzzySettings.of(AstralConfig.RIFTS);
        @Translation(prefix = "asterian_astral.settings.powers")
        public ValidatedInt riftViewChunks = FzzySettings.of(AstralConfig.RIFT_LAND);
        @Translation(prefix = "asterian_astral.settings.powers")
        public ValidatedBoolean gravityShift = FzzySettings.of(AstralConfig.GRAVITY_SHIFT);
        @Translation(prefix = "asterian_astral.settings.powers")
        public ValidatedBoolean astralDouble = FzzySettings.of(AstralConfig.DOUBLES);
        @Translation(prefix = "asterian_astral.settings.powers")
        public ValidatedBoolean starMending = FzzySettings.of(AstralConfig.MENDING);
        @Translation(prefix = "asterian_astral.settings.powers")
        public ValidatedBoolean possession = FzzySettings.of(AstralConfig.POSSESSION);
        @Translation(prefix = "asterian_astral.settings.powers")
        public ValidatedBoolean possessionItems = FzzySettings.of(AstralConfig.POSSESSION_ITEMS);
        @Translation(prefix = "asterian_astral.settings.powers")
        public ValidatedBoolean greatPowers = FzzySettings.of(AstralConfig.GREAT_POWERS);
        @Translation(prefix = "asterian_astral.settings.powers")
        public ValidatedBoolean dreamWalking = FzzySettings.of(AstralConfig.DREAMS);
    }

    @Translation(prefix = "asterian_astral.settings")
    public Teleport teleport = new Teleport();

    public static class Teleport extends ConfigSection {
        @Translation(prefix = "asterian_astral.settings.teleport")
        public ValidatedBoolean enabled = FzzySettings.of(AstralConfig.TELEPORT);
        @Translation(prefix = "asterian_astral.settings.teleport")
        public ValidatedDouble sightRange = FzzySettings.of(AstralConfig.TP_SIGHT_RANGE);
        @Translation(prefix = "asterian_astral.settings.teleport")
        public ValidatedInt mapChunks = FzzySettings.of(AstralConfig.TP_MAP_CHUNKS);
        @Translation(prefix = "asterian_astral.settings.teleport")
        public ValidatedBoolean toPlayers = FzzySettings.of(AstralConfig.TP_TO_PLAYERS);
    }

    @Override
    public int defaultPermLevel() {
        return 2;
    }

    /** From the title screen, or in a world of your own. On someone else's server these are not yours to keep. */
    @Override
    public void onUpdateClient() {
        if (FzzySettings.own.getAsBoolean()) FzzySettings.push(this, AstralConfig.SERVER_SPEC);
    }

    @Override
    public void onUpdateServer(net.minecraft.server.level.ServerPlayer by) {
        FzzySettings.push(this, AstralConfig.SERVER_SPEC);
        dev.asterion.astral.fabric.ServerHooks.tellAll(by.server);
    }
}
