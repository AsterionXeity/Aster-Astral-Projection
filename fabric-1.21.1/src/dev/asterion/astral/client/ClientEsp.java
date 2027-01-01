package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralNetwork;
import dev.asterion.astral.Telekinesis;
import dev.asterion.astral.AstralRegistry;
import dev.asterion.astral.Skill;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Camera;
import dev.asterion.astral.fabric.neoforge.client.settings.AstralKey;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import dev.asterion.astral.fabric.neoforge.client.settings.KeyModifier;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * Extra-sensory perception, in the body: a toggle that lets you sense the beings around you (they glow,
 * coloured like aura sight) and dropped items, each with a faint thread drawn from you to it so it can be found.
 */
public final class ClientEsp {
    public static final AstralKey KEY_ESP = ClientPowers.key("esp", KeyModifier.SHIFT, GLFW.GLFW_KEY_B);
    private static final int MAX_THREADS = 24;

    private static boolean on, told;
    /** Aura sight while projecting: on unless switched off with the same key, remembered until you leave the world. */
    private static boolean aura = true;
    private static float fade, fadeO;
    private static double rangeSq = 24 * 24;
    private static final List<ItemEntity> ITEMS = new ArrayList<>();

    static void tick(Minecraft mc, LocalPlayer pl, boolean projecting) {
        fadeO = fade;
        boolean pressed = false;
        while (Pad.clicked(KEY_ESP)) pressed = true;
        if (pressed) {
            if (!AstralConfig.ESP.get()) {
                mc.gui.setOverlayMessage(Component.translatable("message.asterian_astral.esp.disabled").withStyle(s -> s.withColor(0xFF9FB8)), false);
            } else if (projecting) {
                // out of the body the same skill opens and closes aura sight
                if (!AstralConfig.AURA_SIGHT.get()) {
                    mc.gui.setOverlayMessage(Component.translatable("message.asterian_astral.aura.disabled").withStyle(s -> s.withColor(0xFF9FB8)), false);
                } else {
                    aura = !aura;
                    pl.playSound(aura ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.AMETHYST_CLUSTER_BREAK, 0.6F, aura ? 1.4F : 0.8F);
                    mc.gui.setOverlayMessage(Component.translatable(aura ? "message.asterian_astral.aura.on" : "message.asterian_astral.aura.off").withStyle(s -> s.withColor(0xC9B6FF)), false);
                }
            } else {
                on = !on;
                pl.playSound(on ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.AMETHYST_CLUSTER_BREAK, 0.6F, on ? 1.4F : 0.8F);
                mc.gui.setOverlayMessage(Component.translatable(on ? "message.asterian_astral.esp.on" : "message.asterian_astral.esp.off").withStyle(s -> s.withColor(0xC9B6FF)), false);
            }
        }
        if (!AstralConfig.ESP.get()) on = false;
        boolean active = on && !projecting;
        fade = Mth.clamp(fade + (active ? 0.1F : -0.15F), 0.0F, 1.0F);
        int r = (int) Math.round(AstralConfig.ESP_RANGE.get() * Skill.growth(ClientTelekinesis.level()));
        rangeSq = (double) r * r;
        AstralRegistry.espActive = active;
        if (active != told) {
            // the server passes it on, so everyone sees the same electric outline on you as on a telekinesis user
            told = active;
            AstralNetwork.sendToServer(new AstralNetwork.TkPayload(Telekinesis.ESP, active ? 1.0F : 0.0F));
        }

        ITEMS.clear();
        if (fade > 0.0F) {
            for (ItemEntity it : pl.level().getEntitiesOfClass(ItemEntity.class, new AABB(pl.blockPosition()).inflate(r), it -> it.distanceToSqr(pl) <= rangeSq)) {
                ITEMS.add(it);
            }
            ITEMS.sort(Comparator.comparingDouble(it -> it.distanceToSqr(pl)));
            if (ITEMS.size() > MAX_THREADS) ITEMS.subList(MAX_THREADS, ITEMS.size()).clear();
        }
    }

    /** Whether ESP picks this entity out with a glow. */
    public static boolean senses(Entity e) {
        if (!AstralRegistry.espActive) return false;
        LocalPlayer pl = Minecraft.getInstance().player;
        if (pl == null || e == pl) return false;
        if (!(e instanceof LivingEntity) && !(e instanceof ItemEntity)) return false;
        return e.distanceToSqr(pl) <= rangeSq;
    }

    /** Whether aura sight is switched on (it only shows while projecting). */
    static boolean auraSight() {
        return aura;
    }

    /** Back in the world with ESP still on from before: the server already knows, so nothing is sent. */
    static void resume() {
        on = told = true;
    }

    static void reset() {
        on = told = false;
        aura = true;
        fade = fadeO = 0.0F;
        ITEMS.clear();
        AstralRegistry.espActive = false;
    }

    /** How far a line runs on past the item it passes through, in blocks. */
    private static final double THROUGH = 0.7;

    /** Lines of violet sparkles from your chest to each item you sense, running through it and fading out behind. */
    static void render(PoseStack ps, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        float f = Mth.lerp(pt, fadeO, fade);
        if (f <= 0.0F || ITEMS.isEmpty() || mc.player == null || mc.level == null) return;
        Vec3 camPos = cam.getPosition();
        boolean firstPerson = !cam.isDetached();
        Vec3 from;
        if (firstPerson) {
            Vec3 look = Vec3.directionFromRotation(cam.getXRot(), cam.getYRot());
            from = camPos.add(look.scale(0.6)).add(0, -0.45, 0);
        } else {
            from = mc.player.getPosition(pt).add(0, mc.player.getBbHeight() * 0.6, 0);
        }
        float time = (mc.level.getGameTime() % 1200L) + pt;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean shader = AstralRenderTypes.threadShader != null; // plain ribbons if it could not load
        VertexConsumer vc = buffers.getBuffer(shader ? AstralRenderTypes.THREAD_THROUGH : AstralRenderTypes.CORD);
        Matrix4f m = ps.last().pose();
        int i = 0;
        for (ItemEntity it : ITEMS) {
            if (it.isRemoved()) continue;
            Vec3 to = it.getPosition(pt).add(0, 0.3, 0); // the middle of the floating item
            double len = from.distanceTo(to);
            if (len < 0.8) continue;
            int n = Mth.clamp((int) (len * 1.5), 8, 48);
            Vec3[] pts = new Vec3[n + 1 + 4];
            double phase = i * 1.7;
            for (int k = 0; k <= n; k++) {
                double t = (double) k / n;
                double sag = Math.sin(t * Math.PI) * Math.min(0.8, len * 0.05);
                double sway = Math.sin(t * Math.PI * 3.0 + time * 0.08 + phase) * 0.04 * Math.sin(t * Math.PI);
                pts[k] = from.lerp(to, t).add(sway, -sag, sway);
            }
            // on through the item, the way the line was going
            Vec3 on = pts[n].subtract(pts[n - 1]).normalize();
            for (int k = 1; k <= 4; k++) pts[n + k] = to.add(on.scale(THROUGH * k / 4));
            float near = 1.0F - (float) Math.min(1.0, len / Math.sqrt(rangeSq)) * 0.6F;
            if (shader) CastThread.draw(vc, m, camPos, pts, 0.06F, time * 0.05 + i * 3.7, 0.62F, 0.32F, 1.0F, 1.1F * f * near, firstPerson ? 0.25F : 0.08F, 4.0F / (n + 4));
            else CordRenderer.strip(vc, m, camPos, pts, 0.012F, 0.62F, 0.32F, 1.0F, 0.45F * f * near, time + i * 13, firstPerson, true);
            i++;
        }
        buffers.endBatch(shader ? AstralRenderTypes.THREAD_THROUGH : AstralRenderTypes.CORD);
    }

    private ClientEsp() {}
}
