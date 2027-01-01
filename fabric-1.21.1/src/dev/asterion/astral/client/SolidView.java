package dev.asterion.astral.client;

import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import dev.asterion.astral.fabric.neoforge.client.event.ViewportEvent;

/**
 * When a phasing spirit pushes its head into solid ground, the view closes in: thick dark fog a few blocks out,
 * no sky, and the stone itself faintly over the screen, so rock reads as rock instead of a window onto the whole world.
 */
final class SolidView {
    private static float embed, embedO;
    private static BlockState inside = Blocks.STONE.defaultBlockState();

    static void tick(Minecraft mc, LocalPlayer pl) {
        embedO = embed;
        float target = 0.0F;
        if (pl != null && mc.level != null && ClientAstral.isLocalAstral() && AstralConfig.SOLID_VIEW.get() && mc.options.getCameraType().isFirstPerson()) {
            BlockPos at = BlockPos.containing(pl.getEyePosition());
            BlockState st = mc.level.getBlockState(at);
            if (st.isSolidRender(mc.level, at)) {
                inside = st;
                int solid = 0;
                for (Direction d : Direction.values()) {
                    BlockPos n = at.relative(d);
                    if (mc.level.getBlockState(n).isSolidRender(mc.level, n)) solid++;
                }
                target = 0.6F + 0.15F * solid / 6.0F; // 60% at the surface, 75% deep inside
            }
        }
        embed += (target - embed) * (target > embed ? 0.35F : 0.25F);
        if (embed < 0.002F) embed = 0.0F;
        AstralRegistry.hideSky = embed > 0.3F;
    }

    static float amount(float pt) {
        return Mth.lerp(pt, embedO, embed);
    }

    static BlockState inside() {
        return inside;
    }

    static void reset() {
        embed = embedO = 0.0F;
        AstralRegistry.hideSky = false;
    }

    static void onFog(ViewportEvent.RenderFog e) {
        float k = amount((float) e.getPartialTick());
        if (k <= 0.0F) return;
        float far = e.getFarPlaneDistance();
        // closes in geometrically: about 17 blocks of view at 60%, 10 at 75%
        if (far > 3.5F) e.setFarPlaneDistance(far * (float) Math.pow(3.5F / far, k));
        e.setNearPlaneDistance(Mth.lerp(k, e.getNearPlaneDistance(), 0.0F));
        e.setCanceled(true);
    }

    static void onFogColor(ViewportEvent.ComputeFogColor e) {
        float k = amount((float) e.getPartialTick());
        if (k <= 0.0F) return;
        e.setRed(Mth.lerp(k, e.getRed(), 0.045F));
        e.setGreen(Mth.lerp(k, e.getGreen(), 0.03F));
        e.setBlue(Mth.lerp(k, e.getBlue(), 0.085F));
    }

    private SolidView() {}
}
