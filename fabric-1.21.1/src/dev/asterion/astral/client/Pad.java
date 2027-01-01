package dev.asterion.astral.client;

import dev.asterion.astral.AstralProjection;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * A controller, by way of Controlify. That mod already gives each of our keys a place among its buttons and presses the
 * key for you; here is the rest: keys that also want Shift or the like, keys held while a screen is open, the sticks,
 * and a cursor in our own screens. Reached by name: the mod need not be there, and without it nothing here says yes.
 */
final class Pad {
    private static final String ROOT = "dev.isxander.controlify.";
    static final boolean HERE = here();
    private static boolean failed;
    private static Method api, mode, isController, current, bindApi, correlation, on, input, getBinding, bound, state, stateNow;
    private static Method instance, mouse, mouseOn, enableMouse, glyph;
    /** Keys pressed for you by the power wheel, and whether for their other use, sneaking. */
    private static final Map<KeyMapping, Boolean> PRESSED = new HashMap<>();
    private static KeyMapping alternate;
    /** A key that has to be held, held for you after picking it on the wheel, and for how many ticks. */
    private static KeyMapping latched;
    private static int latchAge;
    /** The attack and use buttons have been asked something of ours: they do nothing else until they are let go of. */
    private static boolean triggersTaken;
    /** Both shoulder buttons together open the wheel; the slot they changed on the way there is put back. */
    private static boolean shouldersTaken;
    private static int slot;
    /** The looking stick has just pointed at something on the wheel: it turns nothing until it has sprung back. */
    private static boolean lookTaken;

    private static boolean here() {
        try {
            Class.forName(ROOT + "api.ControlifyApi", false, Pad.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError none) {
            return false;
        }
    }

    private static boolean ready() throws ReflectiveOperationException {
        if (!HERE || failed) return false;
        if (state != null) return true;
        Class<?> apiType = Class.forName(ROOT + "api.ControlifyApi"), entity = Class.forName(ROOT + "controller.ControllerEntity"),
                binds = Class.forName(ROOT + "api.bind.ControlifyBindApi"), component = Class.forName(ROOT + "controller.input.InputComponent"),
                main = Class.forName(ROOT + "Controlify"), handler = Class.forName(ROOT + "virtualmouse.VirtualMouseHandler");
        api = apiType.getMethod("get");
        mode = apiType.getMethod("currentInputMode");
        isController = Class.forName(ROOT + "InputMode").getMethod("isController");
        current = apiType.getMethod("getCurrentController");
        bindApi = binds.getMethod("get");
        correlation = binds.getMethod("getKeyCorrelation", KeyMapping.class);
        on = Class.forName(ROOT + "api.bind.InputBindingSupplier").getMethod("onOrNull", entity);
        input = entity.getMethod("input");
        getBinding = component.getMethod("getBinding", ResourceLocation.class);
        stateNow = component.getMethod("stateNow");
        bound = Class.forName(ROOT + "api.bind.InputBinding").getMethod("boundInput");
        glyph = Class.forName(ROOT + "api.bind.InputBinding").getMethod("inputGlyph");
        instance = main.getMethod("instance");
        mouse = main.getMethod("virtualMouseHandler");
        mouseOn = handler.getMethod("isVirtualMouseEnabled");
        enableMouse = handler.getMethod("enableVirtualMouse");
        // that mod asks before it turns the view: answer with nothing while the stick is still where the wheel left it
        Class<?> events = Class.forName(ROOT + "platform.EventHandler"), callback = Class.forName(ROOT + "platform.EventHandler$Callback");
        Method lookInput = Class.forName(ROOT + "api.ingameinput.LookInputModifier").getMethod("lookInput");
        Object listener = java.lang.reflect.Proxy.newProxyInstance(Pad.class.getClassLoader(), new Class<?>[]{callback}, (self, m, args) -> {
            if (m.getDeclaringClass() == Object.class) {
                return m.getName().equals("equals") ? (Object) (self == args[0]) : m.getName().equals("hashCode") ? (Object) System.identityHashCode(self) : "astral look";
            }
            if (lookTaken) {
                float x = axis("look_right") - axis("look_left"), y = axis("look_down") - axis("look_up");
                if (x * x + y * y < 0.09F) lookTaken = false;
                else ((org.joml.Vector2f) lookInput.invoke(args[0])).set(0.0F, 0.0F);
            }
            return null;
        });
        events.getMethod("register", callback).invoke(Class.forName(ROOT + "api.event.ControlifyEvents").getField("LOOK_INPUT_MODIFIER").get(null), listener);
        state = Class.forName(ROOT + "bindings.input.Input").getMethod("state", Class.forName(ROOT + "controller.input.ControllerStateView"));
        return true;
    }

    private static void gone(Throwable why) {
        failed = true;
        AstralProjection.LOG.warn("Controlify has changed: a controller still flies, but not everything else will answer to it", why);
    }

    /** The controller in use, or null while you play with keys and mouse. */
    private static Object controller() throws ReflectiveOperationException {
        if (!ready()) return null;
        Object a = api.invoke(null);
        if (!(boolean) isController.invoke(mode.invoke(a))) return null;
        return ((Optional<?>) current.invoke(a)).orElse(null);
    }

    static boolean active() {
        try {
            return controller() != null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            gone(ex);
            return false;
        }
    }

    /** How far a button or stick is pressed right now, whatever that mod would let it do at the moment. */
    private static float pressed(Object controller, Object binding) throws ReflectiveOperationException {
        Object part = ((Optional<?>) input.invoke(controller)).orElse(null);
        if (part == null || binding == null) return 0.0F;
        return (float) state.invoke(bound.invoke(binding), stateNow.invoke(part));
    }

    /** Whether the button that stands for this key is held, also while a screen is open. */
    static boolean held(KeyMapping k) {
        try {
            Object c = controller();
            if (c == null) return false;
            for (Object supplier : (List<?>) correlation.invoke(bindApi.invoke(null), k)) {
                if (pressed(c, on.invoke(supplier, c)) > 0.5F) return true;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            gone(ex);
        }
        return false;
    }

    /** Whether a key of ours is held in the game. One that wants Shift as well never counts as down for a button. */
    static boolean down(KeyMapping k) {
        return k.isDown() || k == latched || HERE && Minecraft.getInstance().screen == null && held(k);
    }

    // ------------------------------------------------------------------ what the wheel does for you

    /** Presses a key of ours; with hold, it stays down until release. */
    static void press(KeyMapping k, boolean sneaking, boolean hold) {
        PRESSED.put(k, sneaking);
        latched = hold ? k : null;
        latchAge = 0;
    }

    /** Whether a key was pressed, by you or by the wheel; like asking the key itself, each press is told once. */
    static boolean clicked(KeyMapping k) {
        boolean own = k.consumeClick();
        Boolean sneaking = own ? null : PRESSED.remove(k);
        if (own || sneaking != null) alternate = sneaking != null && sneaking ? k : null;
        return own || sneaking != null;
    }

    /** Whether that last press was for the key's other use. */
    static boolean alternate(KeyMapping k) {
        return k == alternate;
    }

    static boolean latched(KeyMapping k) {
        return k == latched;
    }

    static int latchAge() {
        return latchAge;
    }

    static void release(KeyMapping k) {
        if (k == latched) latched = null;
    }

    static void takeLook() {
        lookTaken = true;
    }

    static void takeTriggers() {
        triggersTaken = true;
    }

    static boolean triggersTaken() {
        return triggersTaken;
    }

    static void tick(Minecraft mc) {
        latchAge++;
        if (triggersTaken && latched == null && !mc.options.keyAttack.isDown() && !mc.options.keyUse.isDown()) triggersTaken = false;
    }

    static void reset() {
        PRESSED.clear();
        latched = alternate = null;
        triggersTaken = shouldersTaken = lookTaken = false;
    }

    /** Whether both shoulder buttons (the ones that change the slot) are down, which keeps the wheel open. */
    static boolean shoulders() {
        return HERE && axis("next_slot") > 0.5F && axis("prev_slot") > 0.5F;
    }

    static boolean shouldersTaken() {
        return shouldersTaken;
    }

    /** Each tick: whether the two have just come together, in the game. */
    static boolean opensWheel(LocalPlayer pl, boolean inGame) {
        if (!HERE || !active()) {
            shouldersTaken = false;
            return false;
        }
        boolean next = axis("next_slot") > 0.5F, prev = axis("prev_slot") > 0.5F;
        if (!next && !prev) {
            shouldersTaken = false;
            slot = pl.getInventory().selected;
            return false;
        }
        if (shouldersTaken || !inGame) {
            if (shouldersTaken) pl.getInventory().selected = slot;
            else slot = pl.getInventory().selected;
            shouldersTaken = true; // pressed for something else, or already used: wait until both are up
            return false;
        }
        if (!next || !prev) return false;
        pl.getInventory().selected = slot;
        return shouldersTaken = true;
    }

    /** How that mod draws the button for one of its bindings, for telling you what to press. */
    static Component glyph(String name) {
        try {
            Object c = controller();
            Object part = c == null ? null : ((Optional<?>) input.invoke(c)).orElse(null);
            Object binding = part == null ? null : getBinding.invoke(part, ResourceLocation.tryParse("controlify:" + name));
            if (binding != null) return (Component) glyph.invoke(binding);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            gone(ex);
        }
        return Component.translatable("key." + name);
    }

    /** One of that mod's own bindings, such as "walk_forward" or "look_left". */
    static float axis(String name) {
        try {
            Object c = controller();
            Object part = c == null ? null : ((Optional<?>) input.invoke(c)).orElse(null);
            return part == null ? 0.0F : pressed(c, getBinding.invoke(part, ResourceLocation.tryParse("controlify:" + name)));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            gone(ex);
            return 0.0F;
        }
    }

    /** In a screen that is all pointing: have the stick move a cursor, as in the inventory. */
    static void cursor() {
        try {
            if (controller() == null) return;
            Object handler = mouse.invoke(instance.invoke(null));
            if (!(boolean) mouseOn.invoke(handler)) enableMouse.invoke(handler);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            gone(ex);
        }
    }

    /** With a controller, a cursor at the screen's edge looks further that way: -1 to 1, right and down positive. */
    static float edgeX() {
        Minecraft mc = Minecraft.getInstance();
        return edge(mc.mouseHandler.xpos() / Math.max(1, mc.getWindow().getScreenWidth()));
    }

    static float edgeY() {
        Minecraft mc = Minecraft.getInstance();
        return edge(mc.mouseHandler.ypos() / Math.max(1, mc.getWindow().getScreenHeight()));
    }

    private static float edge(double at) {
        if (!HERE || !active()) return 0.0F;
        float n = (float) at * 2.0F - 1.0F;
        return Math.signum(n) * Mth.clamp((Math.abs(n) - 0.8F) / 0.18F, 0.0F, 1.0F);
    }
}
