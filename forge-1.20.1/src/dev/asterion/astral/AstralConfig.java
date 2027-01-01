package dev.asterion.astral;

import net.minecraftforge.common.ForgeConfigSpec;

public final class AstralConfig {
    public static final ForgeConfigSpec SERVER_SPEC;
    public static final ForgeConfigSpec CLIENT_SPEC;

    // server (per world, synced)
    public static final ForgeConfigSpec.DoubleValue MAX_RANGE;
    public static final ForgeConfigSpec.IntValue MAX_DURATION;
    public static final ForgeConfigSpec.BooleanValue CREATIVE_UNLIMITED;
    public static final ForgeConfigSpec.IntValue COOLDOWN;
    public static final ForgeConfigSpec.DoubleValue RETURN_DELAY;
    public static final ForgeConfigSpec.DoubleValue REENTRY_WINDOW;
    public static final ForgeConfigSpec.DoubleValue FLY_SPEED;
    public static final ForgeConfigSpec.BooleanValue PHASE;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_GROUND;
    public static final ForgeConfigSpec.BooleanValue DAMAGE_TRANSFERS;
    public static final ForgeConfigSpec.BooleanValue VISIBLE_TO_MORTALS;
    public static final ForgeConfigSpec.BooleanValue TOUCH_RETURN;
    public static final ForgeConfigSpec.BooleanValue ALLOW_PLANE_SHIFT;
    public static final ForgeConfigSpec.BooleanValue TK_ENABLED;
    public static final ForgeConfigSpec.DoubleValue TK_REACH;
    public static final ForgeConfigSpec.IntValue TK_CAPACITY;
    public static final ForgeConfigSpec.DoubleValue TK_MAX_HARDNESS;
    public static final ForgeConfigSpec.DoubleValue TK_THROW_DAMAGE;
    public static final ForgeConfigSpec.BooleanValue TK_AFFECTS_PLAYERS;
    public static final ForgeConfigSpec.BooleanValue TK_FLIGHT;
    public static final ForgeConfigSpec.BooleanValue TK_SHIELD;
    public static final ForgeConfigSpec.DoubleValue TK_FOCUS_REGEN;
    public static final ForgeConfigSpec.DoubleValue TK_COST;
    public static final ForgeConfigSpec.BooleanValue BH_ENABLED;
    public static final ForgeConfigSpec.DoubleValue BH_RADIUS;
    public static final ForgeConfigSpec.DoubleValue BH_SECONDS;
    public static final ForgeConfigSpec.DoubleValue BH_COST;
    public static final ForgeConfigSpec.DoubleValue BH_DAMAGE;
    public static final ForgeConfigSpec.BooleanValue BH_TEAR_BLOCKS;
    public static final ForgeConfigSpec.DoubleValue BH_MAX_HARDNESS;
    public static final ForgeConfigSpec.BooleanValue BH_AFFECTS_PLAYERS;
    public static final ForgeConfigSpec.BooleanValue STAR_ENABLED;
    public static final ForgeConfigSpec.IntValue STAR_COUNT;
    public static final ForgeConfigSpec.DoubleValue STAR_RADIUS;
    public static final ForgeConfigSpec.DoubleValue STAR_DAMAGE;
    public static final ForgeConfigSpec.DoubleValue STAR_FINAL_DAMAGE;
    public static final ForgeConfigSpec.DoubleValue STAR_COST;
    public static final ForgeConfigSpec.BooleanValue MEDITATE;
    public static final ForgeConfigSpec.DoubleValue MEDITATE_REGEN;
    public static final ForgeConfigSpec.DoubleValue MEDITATE_PER_LEVEL;
    public static final ForgeConfigSpec.DoubleValue MEDITATE_XP;
    public static final ForgeConfigSpec.IntValue SKILL_MAX_LEVEL;
    public static final ForgeConfigSpec.DoubleValue SKILL_FOCUS_PER_LEVEL;
    public static final ForgeConfigSpec.DoubleValue SKILL_POWER_PER_LEVEL;
    public static final ForgeConfigSpec.DoubleValue SKILL_GAIN;
    public static final ForgeConfigSpec.DoubleValue GROUP_MEDITATION;
    public static final ForgeConfigSpec.BooleanValue SKILL_TREE;
    public static final ForgeConfigSpec.BooleanValue RIFTS;
    public static final ForgeConfigSpec.IntValue RIFT_LAND;
    public static final ForgeConfigSpec.BooleanValue GRAVITY_SHIFT;
    public static final ForgeConfigSpec.BooleanValue DOUBLES;
    public static final ForgeConfigSpec.BooleanValue MENDING;
    public static final ForgeConfigSpec.BooleanValue POSSESSION;
    public static final ForgeConfigSpec.BooleanValue POSSESSION_ITEMS;
    public static final ForgeConfigSpec.BooleanValue DREAMS;
    public static final ForgeConfigSpec.BooleanValue GREAT_POWERS;
    public static final ForgeConfigSpec.BooleanValue TELEPORT;
    public static final ForgeConfigSpec.DoubleValue TP_SIGHT_RANGE;
    public static final ForgeConfigSpec.IntValue TP_MAP_CHUNKS;
    public static final ForgeConfigSpec.BooleanValue TP_TO_PLAYERS;

    // client
    public static final ForgeConfigSpec.DoubleValue MEDITATION_SECONDS;
    public static final ForgeConfigSpec.BooleanValue SCREEN_EFFECTS;
    public static final ForgeConfigSpec.DoubleValue VOID_OPACITY;
    public static final ForgeConfigSpec.BooleanValue AURA_SIGHT;
    public static final ForgeConfigSpec.IntValue AURA_RANGE;
    public static final ForgeConfigSpec.BooleanValue SILVER_CORD;
    public static final ForgeConfigSpec.BooleanValue ESP;
    public static final ForgeConfigSpec.IntValue ESP_RANGE;
    public static final ForgeConfigSpec.DoubleValue GHOST_OPACITY;
    public static final ForgeConfigSpec.BooleanValue FLIGHT_ANIMATIONS;
    public static final ForgeConfigSpec.BooleanValue CAMERA_SWAY;
    public static final ForgeConfigSpec.DoubleValue POCKET_WALL_OPACITY;
    public static final ForgeConfigSpec.EnumValue<dev.asterion.astral.client.FlightPose.Cruise> CRUISE_POSE;
    public static final ForgeConfigSpec.EnumValue<dev.asterion.astral.client.FlightPose.Boost> BOOST_POSE;
    public static final ForgeConfigSpec.BooleanValue HIDE_HOTBAR;
    public static final ForgeConfigSpec.DoubleValue ORBIT_OPACITY;
    public static final ForgeConfigSpec.BooleanValue SOLID_VIEW;
    public static final ForgeConfigSpec.BooleanValue DANGER_SENSE;
    public static final ForgeConfigSpec.BooleanValue POWER_EFFECTS;
    public static final ForgeConfigSpec.BooleanValue CAST_CAMERA;
    public static final ForgeConfigSpec.BooleanValue RIFT_VIEW, RIFT_VIEW_SHADERS;
    public static final ForgeConfigSpec.BooleanValue HOLE_BLOCKS;
    public static final ForgeConfigSpec.BooleanValue FLIGHT_EFFECTS;
    public static final ForgeConfigSpec.DoubleValue VFX_DENSITY;
    public static final ForgeConfigSpec.DoubleValue SCREEN_SHAKE;
    public static final ForgeConfigSpec.BooleanValue REDUCE_FLASHING;
    public static final ForgeConfigSpec.BooleanValue GRIMOIRE;

    static {
        ForgeConfigSpec.Builder s = new ForgeConfigSpec.Builder();
        s.push("projection");
        MAX_RANGE = s.comment("How far (in blocks) your spirit can drift from your body. Past this the silver cord snaps and pulls you back.")
                .translation(key("maxRange")).defineInRange("maxRange", 100.0, 8.0, 1024.0);
        MAX_DURATION = s.comment("Longest a projection can last, in seconds. 0 = no limit.")
                .translation(key("maxDurationSeconds")).defineInRange("maxDurationSeconds", 300, 0, 86400);
        CREATIVE_UNLIMITED = s.comment("Whether players in creative mode project without a time limit or a tether range.")
                .translation(key("creativeUnlimited")).define("creativeUnlimited", true);
        COOLDOWN = s.comment("Seconds before you can project again after returning.")
                .translation(key("cooldownSeconds")).defineInRange("cooldownSeconds", 10, 0, 3600);
        RETURN_DELAY = s.comment("Seconds after leaving your body before you can choose to return (by key or by touching your body). Forced returns are never delayed.")
                .translation(key("returnDelaySeconds")).defineInRange("returnDelaySeconds", 1.5, 0.0, 30.0);
        REENTRY_WINDOW = s.comment("Seconds after returning to your body during which pressing the Astral key projects you again at once (no meditation, no cooldown). 0 = off.")
                .translation(key("reentryWindowSeconds")).defineInRange("reentryWindowSeconds", 2.0, 0.0, 30.0);
        FLY_SPEED = s.comment("Flying speed of the spirit (0.08 = as fast as telekinetic flight).")
                .translation(key("flySpeed")).defineInRange("flySpeed", 0.08, 0.01, 0.5);
        PHASE = s.comment("Whether the spirit passes through blocks.")
                .translation(key("phaseThroughBlocks")).define("phaseThroughBlocks", true);
        REQUIRE_GROUND = s.comment("Whether you must be standing on something to project (creative fliers are exempt).")
                .translation(key("requireGround")).define("requireGround", true);
        DAMAGE_TRANSFERS = s.comment("Whether damage to your body pulls you back and hurts you. If false you are only pulled back.")
                .translation(key("bodyDamageTransfers")).define("bodyDamageTransfers", true);
        VISIBLE_TO_MORTALS = s.comment("Whether players who are not projecting can see spirits and their cords.")
                .translation(key("visibleToMortals")).define("visibleToMortals", true);
        TOUCH_RETURN = s.comment("Whether flying back into your body returns you to it.")
                .translation(key("touchToReturn")).define("touchToReturn", true);
        ALLOW_PLANE_SHIFT = s.comment("Whether a spirit may lower itself to the etheric plane (use doors, chests and items while phasing) and the physical plane (break, place and fight, no phasing). It cannot be hurt on any plane.")
                .translation(key("allowPlaneShift")).define("allowPlaneShift", true);
        s.pop();
        s.push("telekinesis");
        TK_ENABLED = s.comment("Whether players can use telekinesis at all.")
                .translation(key("tkEnabled")).define("enabled", true);
        TK_REACH = s.comment("How far (in blocks) telekinesis reaches.")
                .translation(key("tkReach")).defineInRange("reach", 24.0, 4.0, 64.0);
        TK_CAPACITY = s.comment("Most blocks that can orbit one player at once.")
                .translation(key("tkCapacity")).defineInRange("capacity", 16, 1, 32);
        TK_MAX_HARDNESS = s.comment("Hardest block telekinesis can tear loose (dirt 0.5, stone 1.5, obsidian 50). Unbreakable blocks and blocks that hold things (chests, furnaces) never move.")
                .translation(key("tkMaxHardness")).defineInRange("maxHardness", 50.0, 0.0, 100.0);
        TK_THROW_DAMAGE = s.comment("Damage of a thrown block, before a little is added for harder blocks.")
                .translation(key("tkThrowDamage")).defineInRange("throwDamage", 6.0, 0.0, 100.0);
        TK_AFFECTS_PLAYERS = s.comment("Whether telekinesis can grab and pull other players (only when PvP is on).")
                .translation(key("tkAffectsPlayers")).define("affectsPlayers", true);
        TK_FLIGHT = s.comment("Whether players can fly with telekinesis (free and unlimited, toggled with its key).")
                .translation(key("tkFlight")).define("flight", true);
        TK_SHIELD = s.comment("Whether players can raise a telekinetic shield.")
                .translation(key("tkShield")).define("shield", true);
        TK_FOCUS_REGEN = s.comment("Seconds for focus to trickle back from empty on its own, without meditating. 0 = only meditation restores focus.")
                .translation(key("tkFocusRegen")).defineInRange("restRegenSeconds", 120.0, 0.0, 3600.0);
        TK_COST = s.comment("Scales the focus everything costs. 0 = free.")
                .translation(key("tkCost")).defineInRange("focusCostMultiplier", 1.0, 0.0, 10.0);
        s.pop();
        s.push("gravity");
        BH_ENABLED = s.comment("Whether players can open black holes, in the body and as a spirit.")
                .translation(key("bhEnabled")).define("holes", true);
        BH_RADIUS = s.comment("How far (in blocks) a hole reaches out.")
                .translation(key("bhRadius")).defineInRange("reach", 16.0, 4.0, 48.0);
        BH_SECONDS = s.comment("How long a hole lasts, in seconds (press its key again to collapse it early).")
                .translation(key("bhSeconds")).defineInRange("seconds", 12.0, 3.0, 60.0);
        BH_COST = s.comment("Focus a hole costs to open (out of 100, before the focus cost multiplier).")
                .translation(key("bhCost")).defineInRange("focusCost", 60.0, 0.0, 100.0);
        BH_DAMAGE = s.comment("Damage each half second to a creature caught in a black hole's heart (four times that when it collapses).")
                .translation(key("bhDamage")).defineInRange("crushDamage", 2.0, 0.0, 100.0);
        BH_TEAR_BLOCKS = s.comment("Whether a black hole tears up the ground around it (respecting claims and spawn protection).")
                .translation(key("bhTearBlocks")).define("tearBlocks", true);
        BH_MAX_HARDNESS = s.comment("The hardest block a black hole can tear loose (stone is 1.5, obsidian 50).")
                .translation(key("bhMaxHardness")).defineInRange("maxHardness", 3.0, 0.0, 100.0);
        BH_AFFECTS_PLAYERS = s.comment("Whether holes pull and crush other players (only when PvP is on).")
                .translation(key("bhAffectsPlayers")).define("affectsPlayers", true);
        STAR_ENABLED = s.comment("Whether players can call a constellation down (the black hole key, sneaking): stars form in the sky and fall on their enemies.")
                .translation(key("starEnabled")).define("starEnabled", true);
        STAR_COUNT = s.comment("How many stars a constellation sends down before its last, great one.")
                .translation(key("starCount")).defineInRange("starCount", 14, 3, 32);
        STAR_RADIUS = s.comment("How far (in blocks) from where it is called a constellation finds enemies.")
                .translation(key("starRadius")).defineInRange("starRadius", 12.0, 4.0, 32.0);
        STAR_DAMAGE = s.comment("Damage of each falling star to the enemies where it lands (before skill).")
                .translation(key("starDamage")).defineInRange("starDamage", 7.0, 0.0, 200.0);
        STAR_FINAL_DAMAGE = s.comment("Damage of the last, great star to every enemy under the constellation (before skill).")
                .translation(key("starFinalDamage")).defineInRange("starFinalDamage", 16.0, 0.0, 400.0);
        STAR_COST = s.comment("Focus a constellation costs to call (out of 100, before the focus cost multiplier).")
                .translation(key("starCost")).defineInRange("starCost", 45.0, 0.0, 100.0);
        s.pop();
        s.push("skill");
        MEDITATE = s.comment("Whether players can sit down and meditate (in the body) to gather focus.")
                .translation(key("meditate")).define("meditation", true);
        MEDITATE_REGEN = s.comment("Seconds of meditation to fill your focus from empty at level 1, whatever its size.")
                .translation(key("meditateRegen")).defineInRange("meditationSeconds", 10.0, 1.0, 600.0);
        MEDITATE_PER_LEVEL = s.comment("How much faster each level makes focus gather while meditating (0.02 = 2% faster per level, twice as fast around level 50). 0 = the same at every level.")
                .translation(key("meditatePerLevel")).defineInRange("meditationSpeedPerLevel", 0.02, 0.0, 0.5);
        MEDITATE_XP = s.comment("Skill gained each second of meditation (one point of spent focus is one). It doubles over the first two minutes of a sitting.")
                .translation(key("meditateXp")).defineInRange("meditationSkillPerSecond", 3.0, 0.0, 100.0);
        SKILL_MAX_LEVEL = s.comment("The highest astral skill level.")
                .translation(key("skillMaxLevel")).defineInRange("maxLevel", 50, 1, 200);
        SKILL_FOCUS_PER_LEVEL = s.comment("Focus added to the pool (100 at level 1) by each level.")
                .translation(key("skillFocusPerLevel")).defineInRange("focusPerLevel", 10.0, 0.0, 100.0);
        SKILL_POWER_PER_LEVEL = s.comment("How much stronger each level makes the powers (0.02 = 2% more damage and shielding, 1% more reach and time).")
                .translation(key("skillPowerPerLevel")).defineInRange("powerPerLevel", 0.02, 0.0, 0.5);
        SKILL_GAIN = s.comment("Scales how fast skill is gained (it comes from the focus you spend).")
                .translation(key("skillGain")).defineInRange("gainMultiplier", 1.0, 0.01, 100.0);
        GROUP_MEDITATION = s.comment("How much faster focus and skill come for each other player meditating within 8 blocks of you, up to five (0.25 = 25% faster each). 0 = off.")
                .translation(key("groupMeditation")).defineInRange("groupMeditationBonus", 0.25, 0.0, 2.0);
        SKILL_TREE = s.comment("Whether levels can be spent on the stars of the constellation tree. Off: lit stars do nothing, but are kept.")
                .translation(key("skillTree")).define("constellationTree", true);
        s.pop();
        s.push("powers");
        RIFTS = s.comment("Whether players can open pairs of rift gates (they carry players, creatures, items, arrows and thrown blocks, between dimensions too).")
                .translation(key("rifts")).define("riftGates", true);
        RIFT_LAND = s.comment("How many chunks around the far gate the server sends to players who look through a rift, when that gate is out of their sight (it needs Sodium or Embeddium on their side). More is a wider view, but more to send and keep loaded. 0 = far gates show deep space.")
                .translation(key("riftLand")).defineInRange("riftViewChunks", 8, 0, 16);
        GRAVITY_SHIFT = s.comment("Whether players can turn gravity in an area up, down or sideways. Other players are only moved if holes may move them (gravity, affectsPlayers).")
                .translation(key("gravityShift")).define("gravityShift", true);
        DOUBLES = s.comment("Whether players can leave an astral double that draws creatures away, and trade places with it.")
                .translation(key("doubles")).define("astralDouble", true);
        MENDING = s.comment("Whether players can heal themselves, friends and pets with focus.")
                .translation(key("mending")).define("starMending", true);
        POSSESSION = s.comment("Whether a projecting player can slip into the empty body of another projecting player and walk about in it. The owner can always come back and drive them out; harm to the body is the owner's.")
                .translation(key("possession")).define("possession", true);
        POSSESSION_ITEMS = s.comment("Whether the two trade inventories (hotbar, backpack, armour and offhand) for as long as it lasts. Astral pockets are never traded. Off: everyone keeps their own things.")
                .translation(key("possessionItems")).define("possessionItems", true);
        GREAT_POWERS = s.comment("Whether players can call down the quasar, pull stars from the sky and end the world. How large they are and whether they destroy anything: /astral settings.")
                .translation(key("greatPowers")).define("greatPowers", true);
        DREAMS = s.comment("Whether a projecting player can enter the dream of a sleeping player near them. The night is not skipped while a dreamer has a visitor.")
                .translation(key("dreams")).define("dreamWalking", true);
        s.pop();
        s.push("teleport");
        TELEPORT = s.comment("Whether players can teleport (in the body and as a spirit). It costs focus by distance; free in creative.")
                .translation(key("teleport")).define("enabled", true);
        TP_SIGHT_RANGE = s.comment("How far (in blocks) you can teleport to a point you focus on.")
                .translation(key("tpSightRange")).defineInRange("sightRange", 96.0, 8.0, 512.0);
        TP_MAP_CHUNKS = s.comment("How many chunks out from you the sky map reaches.")
                .translation(key("tpMapChunks")).defineInRange("mapChunks", 12, 2, 32);
        TP_TO_PLAYERS = s.comment("Whether you can sense other players (head and distance) and teleport straight to them.")
                .translation(key("tpToPlayers")).define("toPlayers", true);
        s.pop();
        SERVER_SPEC = s.build();

        ForgeConfigSpec.Builder c = new ForgeConfigSpec.Builder();
        c.push("client");
        MEDITATION_SECONDS = c.comment("How long to hold the Astral key, standing still, before you leave your body.")
                .translation(key("meditationSeconds")).defineInRange("meditationSeconds", 1.5, 0.0, 10.0);
        SCREEN_EFFECTS = c.comment("Astral screen effects: rift transitions, starry void at the edges, desaturated world and glowing lights.")
                .translation(key("screenEffects")).define("screenEffects", true);
        VOID_OPACITY = c.comment("How solid the starry void is during transitions and at the screen edges (0 = invisible, 1 = opaque).")
                .translation(key("voidOpacity")).defineInRange("voidOpacity", 0.5, 0.0, 1.0);
        AURA_SIGHT = c.comment("Outline nearby creatures while projecting.")
                .translation(key("auraSight")).define("auraSight", true);
        AURA_RANGE = c.comment("Range of aura sight in blocks.")
                .translation(key("auraRange")).defineInRange("auraRange", 32, 4, 128);
        ESP = c.comment("Extra Sensory Perception: in the body, a toggle key senses nearby beings (they glow) and dropped items (faint threads lead to them).")
                .translation(key("esp")).define("esp", true);
        ESP_RANGE = c.comment("Range of extra-sensory perception in blocks.")
                .translation(key("espRange")).defineInRange("espRange", 24, 4, 96);
        SILVER_CORD = c.comment("Draw the silver cord between spirits and their bodies.")
                .translation(key("silverCord")).define("silverCord", true);
        GHOST_OPACITY = c.comment("Opacity of spirits on the physical plane, seen by players who are not projecting.")
                .translation(key("ghostOpacity")).defineInRange("ghostOpacity", 0.45, 0.05, 1.0);
        FLIGHT_ANIMATIONS = c.comment("Animate spirits with their own floating and flying poses.")
                .translation(key("flightAnimations")).define("flightAnimations", true);
        CRUISE_POSE = c.comment("Posture while flying normally or hovering: FLOWING (the Asterian Flight creative-flight motion), ARMS_DOWN, ARMS_OUT or ARMS_FORWARD. The body tips only a little forward.")
                .translation(key("cruisePose")).defineEnum("cruisePose", dev.asterion.astral.client.FlightPose.Cruise.FLOWING);
        BOOST_POSE = c.comment("Posture while boosting (sprinting in flight), lying level: ONE_FIST (the leading fist ahead), BOTH_FISTS or ARMS_BACK.")
                .translation(key("boostPose")).defineEnum("boostPose", dev.asterion.astral.client.FlightPose.Boost.ONE_FIST);
        POCKET_WALL_OPACITY = c.comment("Opacity of the red wall that shows where your astral pocket ends (0 hides it, 0.2 is a faint veil).")
                .translation(key("pocketWallOpacity")).defineInRange("pocketWallOpacity", 0.2, 0.0, 1.0);
        CAMERA_SWAY = c.comment("Let the camera pan and bank slightly as your spirit flies up, down and sideways (scaled by the Screen Effects slider).")
                .translation(key("cameraSway")).define("cameraSway", true);
        HIDE_HOTBAR = c.comment("Hide the hotbar and experience bar while projecting (the tether bar takes their place).")
                .translation(key("hideHotbar")).define("hideHotbar", true);
        ORBIT_OPACITY = c.comment("Opacity of the blocks orbiting you, as you see them in first person (in third person, and to everyone else, they are solid).")
                .translation(key("orbitOpacity")).defineInRange("orbitOpacity", 0.3, 0.0, 1.0);
        SOLID_VIEW = c.comment("While your spirit is inside solid blocks, close the view in to a few blocks of dark stone instead of seeing through the whole world.")
                .translation(key("solidView")).define("solidView", true);
        DANGER_SENSE = c.comment("While projecting, the screen edges pulse red toward hostile creatures within 10 blocks, and throb when something threatens your body.")
                .translation(key("dangerSense")).define("dangerSense", true);
        POWER_EFFECTS = c.comment("Crackling rift at the screen edges while you use telekinesis.")
                .translation(key("powerEffects")).define("powerEffects", true);
        CAST_CAMERA = c.comment("While you cast a teleport, swing the view out in front of you to watch it, then cut back as you vanish.")
                .translation(key("castCamera")).define("castCamera", true);
        RIFT_VIEW = c.comment("See the place beyond a joined rift gate through it, live. Each gate in view draws the world once more, up to two at a time.")
                .translation(key("riftView")).define("riftView", true);
        RIFT_VIEW_SHADERS = c.comment("Do so with a shader pack too. The pack then also runs once more for the gate, which is heavy.")
                .translation(key("riftViewShaders")).define("riftViewShaders", true);
        HOLE_BLOCKS = c.comment("Whether your own black holes suck in blocks. Off: they still draw in creatures and loose items, but leave every block where it is. The power wheel and a key change it too.")
                .translation(key("holeBlocks")).define("blackHoleTakesBlocks", true);
        FLIGHT_EFFECTS = c.comment("The light, streaks, trails, screen effects and shock waves of flight, yours and others'. The power wheel, the grimoire and a key change it too.")
                .translation(key("flightEffects")).define("flightEffects", true);
        VFX_DENSITY = c.comment("How thick the mod's sparks and glitter fly: 1 is all of them, less spares a slow computer, more is for showing off.")
                .translation(key("vfxDensity")).defineInRange("vfxDensity", 1.0, 0.1, 4.0);
        SCREEN_SHAKE = c.comment("How hard great effects shake your view (0 = never).")
                .translation(key("screenShake")).defineInRange("screenShake", 1.0, 0.0, 2.0);
        REDUCE_FLASHING = c.comment("Bright flashes over the whole screen become weak, slow glows. Also: /astral flashing reduce.")
                .translation(key("reduceFlashing")).define("reduceFlashing", false);
        GRIMOIRE = c.comment("The power wheel's key opens your grimoire: a book that floats over your hand, with every ability and what it does written in it. Off: the key opens the plain wheel and no book appears. (A controller always gets the wheel, with the book floating open beside it.)")
                .translation(key("grimoire")).define("grimoire", true);
        c.pop();
        CLIENT_SPEC = c.build();
    }

    private static String key(String k) {
        return "asterian_astral.configuration." + k;
    }

    private AstralConfig() {}
}
