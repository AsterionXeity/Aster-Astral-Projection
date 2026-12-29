package dev.asterion.astral.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.asterion.astral.client.ClientAstral;
import dev.asterion.astral.client.HandAura;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the first-person arm wear the power's aura (see {@link HandAura}), and keeps held items out of it, in either view. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(method = "m_109314_", at = @At("HEAD"), remap = false) // renderHandsWithItems
    private void asterian_astral$auraBegin(float pt, PoseStack ps, MultiBufferSource.BufferSource src, LocalPlayer player, int light, CallbackInfo ci) {
        ClientAstral.handsBegin();
        HandAura.begin(pt);
    }

    @Inject(method = "m_109314_", at = @At("TAIL"), remap = false)
    private void asterian_astral$auraEnd(float pt, PoseStack ps, MultiBufferSource.BufferSource src, LocalPlayer player, int light, CallbackInfo ci) {
        ClientAstral.handsEnd();
        HandAura.end(src, pt);
    }

    @Inject(method = "m_269530_", at = @At("HEAD"), remap = false) // renderItem
    private void asterian_astral$heldItemBegin(CallbackInfo ci) {
        HandAura.heldItemBegin();
    }

    @Inject(method = "m_269530_", at = @At("RETURN"), remap = false)
    private void asterian_astral$heldItemEnd(CallbackInfo ci) {
        HandAura.heldItemEnd();
    }

    @ModifyVariable(method = "m_109371_", at = @At("HEAD"), argsOnly = true, remap = false) // renderArmWithItem
    private MultiBufferSource asterian_astral$auraMask(MultiBufferSource src) {
        return HandAura.wrap(src);
    }
}
