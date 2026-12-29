package dev.asterion.astral.client;

import dev.asterion.astral.AstralProjection;
import dev.isxander.controlify.Controlify;
import dev.isxander.controlify.InputMode;
import dev.isxander.controlify.api.bind.ControlifyBindApi;
import dev.isxander.controlify.controller.ControllerEntity;
import dev.isxander.controlify.controller.impl.ControllerStateImpl;
import dev.isxander.controlify.controller.input.GamepadInputs;
import dev.isxander.controlify.driver.Driver;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Plays a controller through Controlify, in place of what the one plugged in says (one has to be). */
final class TestPad {
    private static final Map<ResourceLocation, Float> AXES = new HashMap<>();
    private static final Map<ResourceLocation, Boolean> BUTTONS = new HashMap<>();
    private static Driver real;

    private static ResourceLocation id(String kind, String name) {
        return ResourceLocation.fromNamespaceAndPath("controlify", kind + "/" + name);
    }

    static void run(Minecraft mc, String line) throws ReflectiveOperationException {
        String[] a = line.split(" ");
        ControllerEntity c = Controlify.instance().getCurrentController().orElse(null);
        if (c == null) {
            AstralProjection.LOG.info("DBG pad: none plugged in");
            return;
        }
        Field f = ControllerEntity.class.getDeclaredField("driver");
        f.setAccessible(true);
        switch (a[0]) {
            case "on" -> {
                if (real == null) {
                    real = (Driver) f.get(c);
                    f.set(c, new Driver() {
                        @Override
                        public void update(ControllerEntity e, boolean away) {
                            ControllerStateImpl s = new ControllerStateImpl();
                            AXES.forEach(s::setAxis);
                            BUTTONS.forEach(s::setButton);
                            e.input().orElseThrow().pushState(s);
                        }
                    });
                }
                Controlify.instance().config().getSettings().globalSettings().outOfFocusInput = true;
                Controlify.instance().setInputMode(InputMode.CONTROLLER);
            }
            case "off" -> {
                AXES.clear();
                BUTTONS.clear();
                if (real != null) f.set(c, real);
                real = null;
                Controlify.instance().setInputMode(InputMode.KEYBOARD_MOUSE);
            }
            case "axis" -> AXES.put(id("axis", a[1]), Float.parseFloat(a[2]));
            case "button" -> BUTTONS.put(id("button", a[1]), a[2].equals("down"));
            case "bind" -> {
                KeyMapping k = TestDriver.find(mc, a[1]);
                var all = ControlifyBindApi.get().getKeyCorrelation(k);
                for (var s : all) s.on(c).setBoundInput(GamepadInputs.getBind(id("button", a[2])));
                AstralProjection.LOG.info("DBG pad bound {} to {} ({} found)", k.getName(), a[2], all.size());
            }
            default -> {
                Vec3 v = mc.player.getDeltaMovement();
                float yaw = mc.player.getYRot() * ((float) Math.PI / 180.0F);
                double ahead = -Math.sin(yaw) * v.x + Math.cos(yaw) * v.z, left = Math.cos(yaw) * v.x + Math.sin(yaw) * v.z;
                AstralProjection.LOG.info("DBG pad {}: mode={} active={} flags={} charging={} slot={} ahead={} left={} up={} yaw={} mouse={},{} screen={} eye={} inside={} at={} tree={}", line,
                        Controlify.instance().currentInputMode(), Pad.active(), ClientTelekinesis.localFlags(), ClientAstral.isCharging(), mc.player.getInventory().selected,
                        r(ahead), r(left), r(v.y), r(mc.gameRenderer.getMainCamera().getYRot()), (int) mc.mouseHandler.xpos(), (int) mc.mouseHandler.ypos(), mc.screen == null ? "-" : mc.screen.getClass().getSimpleName(), peek(ClientPocket.class, null, "cam"), ClientPocket.inside(),
                        mc.player.blockPosition().toShortString(), mc.screen instanceof StarTreeScreen ? peek(StarTreeScreen.class, mc.screen, "yaw") : "-");
            }
        }
    }

    private static Object peek(Class<?> c, Object o, String name) throws ReflectiveOperationException {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    private static String r(double v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v);
    }
}
