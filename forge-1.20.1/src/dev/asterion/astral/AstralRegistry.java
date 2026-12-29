package dev.asterion.astral;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/**
 * Who is projecting, per logical side. Mixins on both sides read this, so it must not touch client classes.
 * The value holds flag bits: {@link #PHASE} (passes through blocks), {@link #PHYSICAL} (lowered to the physical plane)
 * and {@link #ETHERIC} (on the etheric plane between the two).
 */
public final class AstralRegistry {
    public static final int PHASE = 1;
    public static final int PHYSICAL = 2;
    /** Between the two: still phasing and unseen by creatures, but able to use doors, levers, chests and pick things up. */
    public static final int ETHERIC = 4;
    /** Walking about in another's empty body: for every rule here an ordinary player, not a spirit. */
    public static final int POSSESS = 8;

    public static final Map<UUID, Integer> SERVER = new ConcurrentHashMap<>();
    public static final Map<UUID, Integer> CLIENT = new ConcurrentHashMap<>();

    /** Client: players using a telekinetic power right now; they crackle with an electric outline. */
    public static final Set<UUID> CLIENT_POWER = ConcurrentHashMap.newKeySet();
    public static final int POWER_COLOR = 0x9A86FF; // astral blue-violet
    /** Client side: players in the middle of a teleport cast (they glow like telekinesis users). */
    public static final Set<UUID> CLIENT_CASTING = ConcurrentHashMap.newKeySet();
    /** Client: the local spirit is buried in solid rock, so the sky should not show through. */
    public static volatile boolean hideSky;

    /** Client: the local player is projecting with aura sight on. */
    public static volatile boolean auraActive;
    /** Client side: extra-sensory perception is on (in the body). */
    public static volatile boolean espActive;
    /** Client: the local player's spirit is inside the world geometry, so occlusion culling should be relaxed. */
    public static volatile boolean localPhasing;

    private static Integer flags(Entity e) {
        if (!(e instanceof Player)) return null;
        Map<UUID, Integer> m = e.level().isClientSide ? CLIENT : SERVER;
        return m.isEmpty() ? null : m.get(e.getUUID());
    }

    /** Players gliding down after telekinetic flight, each side keeping its own. */
    public static final Set<UUID> CLIENT_GLIDING = ConcurrentHashMap.newKeySet(), SERVER_GLIDING = ConcurrentHashMap.newKeySet();

    /** Held upright whatever the keys: a spirit always, and a glider in the air (sneaking there means sinking, not crouching). */
    public static boolean upright(Entity e) {
        if (isAstral(e)) return true;
        return !e.onGround() && !e.isInWater() && (e.level().isClientSide ? CLIENT_GLIDING : SERVER_GLIDING).contains(e.getUUID());
    }

    public static boolean isAstral(Entity e) {
        Integer f = flags(e);
        return f != null && (f & POSSESS) == 0;
    }

    public static boolean phases(Entity e) {
        Integer f = flags(e);
        return f != null && (f & PHASE) != 0;
    }

    /** Projecting and not lowered to the physical plane: cannot touch or be touched. */
    public static boolean intangible(Entity e) {
        Integer f = flags(e);
        return f != null && (f & PHYSICAL) == 0;
    }

    /** Outline colour to use instead of the entity's own, or -1 to leave it be. Client side only. */
    public static int glowColor(Entity e) {
        if (!e.level().isClientSide) return -1;
        if (e instanceof Player && (CLIENT_POWER.contains(e.getUUID()) || CLIENT_CASTING.contains(e.getUUID()))) return POWER_COLOR;
        if (auraActive) return auraColor(e);
        if (espActive) return e instanceof net.minecraft.world.entity.item.ItemEntity ? 0xFFE39A : auraColor(e);
        return -1;
    }

    public static int auraColor(Entity e) {
        if (e instanceof AstralBodyEntity) return 0x9FE8FF;
        if (e instanceof Player) return POWER_COLOR; // every player wears the astral blue-violet, whatever lit them up
        if (e instanceof Enemy) return 0xFF5A6E;
        if (e instanceof AgeableMob || e instanceof WaterAnimal || e instanceof AbstractGolem) return 0x7CFFA4;
        return 0xC9A8FF;
    }

    private AstralRegistry() {}
}
