package dev.asterion.astral.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.AstralBodyEntity;
import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralDoubleEntity;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;

/**
 * The double: its maker to the life, armour, held things and player animations too (through a client-side player
 * proxy drawn by PlayerRenderer), under a slow pulse of blue-violet light.
 */
public class AstralDoubleRenderer extends LivingEntityRenderer<AstralDoubleEntity, PlayerModel<AstralDoubleEntity>> {
    private static final Map<AstralBodyEntity, MirrorPlayer> PROXIES = new WeakHashMap<>();

    private final PlayerModel<AstralDoubleEntity> wide, slim;
    private boolean glowing;

    public AstralDoubleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.4F);
        wide = model;
        slim = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                ctx.getModelManager()));
        addLayer(new ItemInHandLayer<>(this, ctx.getItemInHandRenderer()));
    }

    /** True for the client-side player stand-in used to draw a double with player animations. */
    public static boolean isDouble(Object entity) {
        return entity instanceof MirrorPlayer;
    }

    /** True when the double is floating in mid-air and should wear the idle flight hover pose. */
    public static boolean isHovering(Object entity) {
        return entity instanceof MirrorPlayer m && m.hovering;
    }

    /** True for the stand-in of a body left behind, which sits in meditation. */
    public static boolean isSeated(Object entity) {
        return entity instanceof MirrorPlayer m && m.seated;
    }

    /** The sitting pose for such a body; how high it floats is up to {@link #drawSeated}. */
    public static void poseSeated(PlayerModel<?> model, float age) {
        MeditatingModel.sitPose(model, age);
    }

    /**
     * Draws a body left behind through its owner's stand-in, which is what a custom player model can be put on.
     * False when its owner wears none: the body's own renderer does it then.
     */
    static boolean drawSeated(EntityRenderDispatcher renderers, AstralBodyEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        if (!ModelCompat.HERE) return false;
        MirrorPlayer proxy = proxyFor(e);
        if (proxy == null || !ModelCompat.hasModel(proxy.getGameProfile()) || !(renderers.getRenderer(proxy) instanceof PlayerRenderer pr)) return false;
        sync(proxy, e);
        ps.pushPose();
        ps.translate(0.0F, AstralBodyRenderer.hover(e, pt) - 0.75F, 0.0F);
        pr.render(proxy, yaw, pt, ps, GhostBuffers.noText(buffers), light);
        ps.popPose();
        return true;
    }

    /** Idle hover pose for an airborne double. */
    public static void poseHover(PlayerModel<?> model, Player p, float age) {
        FlightPose.apply(model, p, age, p.yBodyRot, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
    }

    private static MirrorPlayer proxyFor(AstralBodyEntity e) {
        if (!(e.level() instanceof ClientLevel cl)) return null;
        UUID owner = e.getOwnerId().orElse(null);
        MirrorPlayer p = PROXIES.get(e);
        if (p != null && p.clientLevel == cl && Objects.equals(p.ownerId, owner)) return p;
        Minecraft mc = Minecraft.getInstance();
        PlayerInfo info = owner != null && mc.getConnection() != null ? mc.getConnection().getPlayerInfo(owner) : null;
        GameProfile profile = info != null ? info.getProfile() : new GameProfile(owner != null ? owner : e.getUUID(), "");
        p = new MirrorPlayer(cl, profile, owner);
        PROXIES.put(e, p);
        return p;
    }

    private static void sync(MirrorPlayer p, AstralBodyEntity e) {
        p.setId(-Math.abs(e.getId()) - 1000);
        p.tickCount = e.tickCount;
        p.setPosRaw(e.getX(), e.getY(), e.getZ());
        p.xo = e.xo;
        p.yo = e.yo;
        p.zo = e.zo;
        p.xCloak = p.xCloakO = e.getX();
        p.yCloak = p.yCloakO = e.getY();
        p.zCloak = p.zCloakO = e.getZ();
        p.setYRot(e.getYRot());
        p.yRotO = e.yRotO;
        p.setXRot(e.getXRot());
        p.xRotO = e.xRotO;
        p.yBodyRot = e.yBodyRot;
        p.yBodyRotO = e.yBodyRotO;
        p.yHeadRot = e.yHeadRot;
        p.yHeadRotO = e.yHeadRotO;
        p.hurtTime = e.hurtTime;
        p.hurtDuration = e.hurtDuration;
        p.deathTime = e.deathTime;
        p.getInventory().selected = 0;
        p.getInventory().items.set(0, e.getMainHandItem());
        p.getInventory().offhand.set(0, e.getOffhandItem());
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
                p.getInventory().armor.set(slot.getIndex(), e.getItemBySlot(slot));
            }
        }
        p.seated = !(e instanceof AstralDoubleEntity);
        boolean hover = !p.seated && !e.onGround() && e.level().noCollision(e, e.getBoundingBox().move(0.0, -0.15, 0.0));
        p.hovering = hover && AstralConfig.FLIGHT_ANIMATIONS.get();
        p.getAbilities().flying = hover;
        p.setOnGround(!hover);
    }

    @Override
    public void render(AstralDoubleEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        MirrorPlayer proxy = proxyFor(e);
        if (proxy != null && entityRenderDispatcher.getRenderer(proxy) instanceof PlayerRenderer pr) {
            sync(proxy, e);
            pr.render(proxy, yaw, pt, ps, GhostBuffers.noText(buffers), light);
            if (shouldShowName(e)) renderNameTag(e, e.getDisplayName(), ps, buffers, light, pt);
            float k = 0.42F + 0.1F * Mth.sin((e.tickCount + pt) * 0.09F);
            pr.render(proxy, yaw, pt, ps, GhostBuffers.itemWash(buffers, 0.45F, 0.42F, 1.0F, k), LightTexture.FULL_BRIGHT);
            return;
        }
        model = AstralBodyRenderer.slimSkin(e) ? slim : wide;
        model.rightArmPose = e.getMainHandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        model.leftArmPose = e.getOffhandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        super.render(e, yaw, pt, ps, buffers, light);
        float k = 0.42F + 0.1F * Mth.sin((e.tickCount + pt) * 0.09F);
        glowing = true; // once more in light alone: no second name tag
        try {
            super.render(e, yaw, pt, ps, GhostBuffers.itemWash(buffers, 0.45F, 0.42F, 1.0F, k), LightTexture.FULL_BRIGHT);
        } finally {
            glowing = false;
        }
    }

    @Override
    protected void scale(AstralDoubleEntity e, PoseStack ps, float pt) {
        ps.scale(0.9375F, 0.9375F, 0.9375F); // as players are
    }

    @Override
    public ResourceLocation getTextureLocation(AstralDoubleEntity e) {
        return AstralBodyRenderer.skinTexture(e);
    }

    @Override
    protected boolean shouldShowName(AstralDoubleEntity e) {
        return !glowing && e.hasCustomName() && e == entityRenderDispatcher.crosshairPickEntity;
    }

    private static final class MirrorPlayer extends RemotePlayer {
        final UUID ownerId;
        boolean hovering, seated;
        private PlayerInfo cachedInfo;

        MirrorPlayer(ClientLevel level, GameProfile profile, UUID ownerId) {
            super(level, profile);
            this.ownerId = ownerId;
            setSilent(true);
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }

        @Override
        protected PlayerInfo getPlayerInfo() {
            if (cachedInfo == null && ownerId != null) {
                var conn = Minecraft.getInstance().getConnection();
                if (conn != null) cachedInfo = conn.getPlayerInfo(ownerId);
            }
            return cachedInfo;
        }

        @Override
        public boolean isModelPartShown(PlayerModelPart part) {
            Player owner = ownerId == null ? null : level().getPlayerByUUID(ownerId);
            return owner == null || owner.isModelPartShown(part);
        }
    }
}
