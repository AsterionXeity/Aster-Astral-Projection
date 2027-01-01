package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.AstralProjection;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * The grimoire itself: dark leather bound in gold, set with blue stones, two crystal drops hanging from its spine.
 * Its covers swing open about the spine and a leaf turns now and then. One unit of the model is 1/128 of a block (the game counts a model's units as sixteenths, hence the 1/8);
 * the texture sheet is drawn by tools/make_grimoire.py, whose layout these boxes follow.
 */
final class GrimoireModel {
    private static final ResourceLocation TEX = AstralProjection.id("textures/entity/grimoire.png");
    private static final ResourceLocation GLOW = AstralProjection.id("textures/entity/grimoire_glow.png");
    private static final float UNIT = 1.0F / 8.0F;
    /** How far each cover swings from shut, fully open (a shallow V, not quite flat). */
    private static final float SWING = 1.36F;

    private static ModelPart root, front, back, leafA, leafB, dropA, dropB;

    private GrimoireModel() {}

    private static void bake() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition r = mesh.getRoot();
        CubeDeformation proud = new CubeDeformation(0.3F);
        r.addOrReplaceChild("spine", CubeListBuilder.create().texOffs(150, 56).addBox(-23.0F, -27.0F, -6.0F, 3.0F, 54.0F, 12.0F), PartPose.ZERO);
        PartDefinition f = r.addOrReplaceChild("front", CubeListBuilder.create()
                .texOffs(0, 0).addBox(0.0F, -27.0F, -1.0F, 40.0F, 54.0F, 2.0F)
                .texOffs(168, 0).addBox(1.0F, -25.0F, 1.0F, 36.0F, 50.0F, 4.0F)
                .texOffs(232, 56).addBox(0.0F, -27.0F, -1.5F, 9.0F, 9.0F, 3.0F, proud)
                .texOffs(232, 56).addBox(31.0F, -27.0F, -1.5F, 9.0F, 9.0F, 3.0F, proud)
                .texOffs(232, 56).addBox(0.0F, 18.0F, -1.5F, 9.0F, 9.0F, 3.0F, proud)
                .texOffs(232, 56).addBox(31.0F, 18.0F, -1.5F, 9.0F, 9.0F, 3.0F, proud)
                .texOffs(180, 56).addBox(8.0F, -16.0F, -2.4F, 24.0F, 32.0F, 1.0F), PartPose.offset(-20.0F, 0.0F, -5.0F));
        f.addOrReplaceChild("stone", CubeListBuilder.create().texOffs(232, 70).addBox(-4.0F, -4.0F, -1.0F, 8.0F, 8.0F, 2.0F),
                PartPose.offsetAndRotation(20.0F, 0.0F, -2.8F, 0.0F, 0.0F, Mth.PI / 4.0F));
        PartDefinition b = r.addOrReplaceChild("back", CubeListBuilder.create()
                .texOffs(84, 0).addBox(0.0F, -27.0F, -1.0F, 40.0F, 54.0F, 2.0F)
                .texOffs(0, 56).addBox(1.0F, -25.0F, -5.0F, 36.0F, 50.0F, 4.0F)
                .texOffs(232, 56).addBox(0.0F, -27.0F, -1.5F, 9.0F, 9.0F, 3.0F, proud)
                .texOffs(232, 56).addBox(31.0F, -27.0F, -1.5F, 9.0F, 9.0F, 3.0F, proud)
                .texOffs(232, 56).addBox(0.0F, 18.0F, -1.5F, 9.0F, 9.0F, 3.0F, proud)
                .texOffs(232, 56).addBox(31.0F, 18.0F, -1.5F, 9.0F, 9.0F, 3.0F, proud)
                .texOffs(180, 90).addBox(5.0F, -15.0F, 1.4F, 30.0F, 30.0F, 1.0F), PartPose.offset(-20.0F, 0.0F, 5.0F));
        b.addOrReplaceChild("stone", CubeListBuilder.create().texOffs(112, 108).addBox(-2.5F, -2.5F, -1.0F, 5.0F, 5.0F, 2.0F),
                PartPose.offsetAndRotation(20.0F, 0.0F, 2.8F, 0.0F, 0.0F, Mth.PI / 4.0F));
        for (String leaf : new String[] {"leaf_a", "leaf_b"}) {
            r.addOrReplaceChild(leaf, CubeListBuilder.create().texOffs(80, 56).addBox(0.0F, -25.0F, 0.0F, 35.0F, 50.0F, 0.01F), PartPose.offset(-20.0F, 0.0F, 0.0F));
        }
        PartDefinition a = r.addOrReplaceChild("drop_a", CubeListBuilder.create().texOffs(104, 108).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 10.0F, 1.0F),
                PartPose.offset(-21.5F, 27.0F, -2.5F));
        a.addOrReplaceChild("crystal", CubeListBuilder.create().texOffs(84, 108).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, 0.0F, Mth.PI / 4.0F, 0.0F));
        PartDefinition c = r.addOrReplaceChild("drop_b", CubeListBuilder.create().texOffs(104, 108).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offset(-21.5F, 27.0F, 2.5F));
        c.addOrReplaceChild("crystal", CubeListBuilder.create().texOffs(84, 108).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 6.0F, 0.0F, 0.0F, Mth.PI / 4.0F, 0.0F));
        root = LayerDefinition.create(mesh, 256, 128).bakeRoot();
        front = root.getChild("front");
        back = root.getChild("back");
        leafA = root.getChild("leaf_a");
        leafB = root.getChild("leaf_b");
        dropA = root.getChild("drop_a");
        dropB = root.getChild("drop_b");
    }

    /**
     * Draws it standing upright about the origin (y up), its spine to the +x side and its front cover facing -z;
     * opened, its pages face -x.
     */
    static void draw(PoseStack ps, MultiBufferSource buffers, int light, float open, float age) {
        if (root == null) bake();
        float a = open * SWING;
        front.yRot = a;
        back.yRot = -a;
        boolean leaves = open > 0.3F;
        leafA.visible = leaves;
        leafB.visible = leaves;
        if (leaves) {
            // one leaf lies ready on the far side and turns over every few seconds; the other stirs where it lies
            float t = (age * 0.0125F) % 1.0F, turn = Mth.clamp((t - 0.7F) / 0.3F, 0.0F, 1.0F);
            turn = turn * turn * (3.0F - 2.0F * turn);
            float rest = Math.max(0.0F, a - 0.14F);
            leafA.yRot = Mth.lerp(turn, rest, -rest);
            leafB.yRot = -rest + 0.1F + Mth.sin(age * 0.11F) * 0.03F;
        }
        dropA.xRot = Mth.sin(age * 0.09F) * 0.16F;
        dropA.zRot = Mth.cos(age * 0.07F) * 0.12F;
        dropB.xRot = Mth.sin(age * 0.08F + 1.3F) * 0.2F;
        dropB.zRot = Mth.cos(age * 0.06F + 0.7F) * 0.14F;
        ps.pushPose();
        ps.scale(-UNIT, -UNIT, UNIT); // the model's y points down, as all the game's do
        root.render(ps, buffers.getBuffer(RenderType.entityCutoutNoCull(TEX)), light, OverlayTexture.NO_OVERLAY);
        root.render(ps, buffers.getBuffer(RenderType.eyes(GLOW)), 15728640, OverlayTexture.NO_OVERLAY);
        ps.popPose();
    }
}
