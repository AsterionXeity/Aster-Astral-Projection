package dev.asterion.astral.fabric.neoforge.client.event;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.player.Player;

public abstract class RenderPlayerEvent extends Event {
    private final Player player;
    private final PlayerRenderer renderer;
    private final float pt;
    private final PoseStack pose;
    private final MultiBufferSource buffers;
    private final int light;

    protected RenderPlayerEvent(Player player, PlayerRenderer renderer, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        this.player = player;
        this.renderer = renderer;
        this.pt = pt;
        this.pose = pose;
        this.buffers = buffers;
        this.light = light;
    }

    public Player getEntity() {
        return player;
    }

    public PlayerRenderer getRenderer() {
        return renderer;
    }

    public float getPartialTick() {
        return pt;
    }

    public PoseStack getPoseStack() {
        return pose;
    }

    public MultiBufferSource getMultiBufferSource() {
        return buffers;
    }

    public int getPackedLight() {
        return light;
    }

    public static final class Pre extends RenderPlayerEvent {
        public Pre(Player player, PlayerRenderer renderer, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
            super(player, renderer, pt, pose, buffers, light);
        }
    }

    public static final class Post extends RenderPlayerEvent {
        public Post(Player player, PlayerRenderer renderer, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
            super(player, renderer, pt, pose, buffers, light);
        }
    }
}
