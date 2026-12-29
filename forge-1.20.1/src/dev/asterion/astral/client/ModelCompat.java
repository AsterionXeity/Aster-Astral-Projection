package dev.asterion.astral.client;

import dev.asterion.astral.AstralProjection;
import java.lang.reflect.Field;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.Player;

/**
 * Customizable Player Models finds a player's model by their profile. Someone in another's body goes by that body's
 * profile, so its model is drawn on them, in the hand of first person too. Reached by name: the mod need not be there.
 */
final class ModelCompat {
    static final boolean HERE = here();
    private static boolean looked, posing;

    private static boolean here() {
        try {
            Class.forName("com.tom.cpm.client.CustomPlayerModelsClient", false, ModelCompat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError none) {
            return false;
        }
    }

    /**
     * A texture that mod draws a body with: its own copy of the skin, or plain white for parts that only have a colour.
     * They count as skin, or whoever wears a custom model would be nothing at all as a spirit or in a dream.
     */
    static boolean isModel(String path) {
        return HERE && (path.startsWith("dynamic/cpm") || path.equals("textures/misc/white.png"));
    }

    private static Object loader;
    private static java.lang.reflect.Method load, definition;
    private static boolean failed;

    /** Whether that mod has a custom model ready to draw for this player. */
    static boolean hasModel(com.mojang.authlib.GameProfile who) {
        if (!HERE || failed) return false;
        try {
            if (loader == null) {
                Class<?> client = Class.forName("com.tom.cpm.client.CustomPlayerModelsClient");
                Object manager = client.getField("manager").get(client.getField("INSTANCE").get(null));
                Field f = Class.forName("com.tom.cpm.shared.model.RenderManager").getDeclaredField("loader");
                f.setAccessible(true);
                Object l = f.get(manager);
                load = l.getClass().getMethod("loadPlayer", Object.class, String.class);
                definition = Class.forName("com.tom.cpm.shared.config.Player").getMethod("getModelDefinition");
                loader = l;
            }
            Object player = load.invoke(loader, who, "player");
            return player != null && definition.invoke(player) != null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            failed = true;
            AstralProjection.LOG.warn("Customizable Player Models has changed: a body left behind will show the plain skin", ex);
            return false;
        }
    }

    static void install() {
        if (looked) return;
        looked = true;
        try {
            Class<?> client = Class.forName("com.tom.cpm.client.CustomPlayerModelsClient");
            Object manager = client.getField("manager").get(client.getField("INSTANCE").get(null));
            Field profile = Class.forName("com.tom.cpm.shared.model.RenderManager").getDeclaredField("getProfile");
            profile.setAccessible(true);
            @SuppressWarnings("unchecked")
            Function<Object, Object> own = (Function<Object, Object>) profile.get(manager);
            Function<Object, Object> worn = p -> {
                PlayerInfo host = p instanceof Player pl ? ClientAstral.hostOf(pl) : null;
                return host != null ? host.getProfile() : own.apply(p);
            };
            profile.set(manager, worn);
        } catch (ClassNotFoundException none) {
            // not installed
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            AstralProjection.LOG.warn("Customizable Player Models has changed: its models will not follow possession", ex);
        }
    }

    /**
     * That mod knows flight by the creative kind and a fall by its length. Sinking gently after telekinetic flight is
     * neither, and of others' telekinetic flight a client is told nothing it understands: both would leave a custom model
     * standing in the air. So it is told that they fly.
     */
    static void installPoses() {
        if (posing || !HERE) return;
        posing = true;
        try {
            Class<?> client = Class.forName("com.tom.cpm.client.CustomPlayerModelsClient"), state = Class.forName("com.tom.cpm.shared.animation.ServerAnimationState");
            Object net = client.getField("netHandler").get(client.getField("INSTANCE").get(null));
            Field update = Class.forName("com.tom.cpm.shared.network.NetHandler").getDeclaredField("animStateUpdate");
            Field flying = state.getField("creativeFlying"), falling = state.getField("falling");
            update.setAccessible(true);
            @SuppressWarnings("unchecked")
            BiConsumer<Object, Object> own = (BiConsumer<Object, Object>) update.get(net);
            BiConsumer<Object, Object> ours = (p, s) -> {
                own.accept(p, s);
                if (!(p instanceof Player pl) || !TkFlight.poseAsFlying(pl)) return;
                try {
                    flying.setBoolean(s, true);
                    falling.setFloat(s, 0.0F);
                } catch (IllegalAccessException never) {
                    // both are public
                }
            };
            update.set(net, ours);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            AstralProjection.LOG.warn("Customizable Player Models has changed: its models will stand while sinking after flight", ex);
        }
    }

    private ModelCompat() {}
}
