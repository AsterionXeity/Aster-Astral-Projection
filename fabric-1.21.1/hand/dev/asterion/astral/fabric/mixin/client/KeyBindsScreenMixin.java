package dev.asterion.astral.fabric.mixin.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.asterion.astral.fabric.neoforge.client.settings.AstralKey;
import dev.asterion.astral.fabric.neoforge.client.settings.KeyModifier;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyBindsScreen.class)
public abstract class KeyBindsScreenMixin {
    @Shadow
    public KeyMapping selectedKey;
    @Shadow
    public long lastKeySelection;
    @Shadow
    private KeyBindsList keyBindsList;

    /** The mod's keys take Shift, Ctrl or Alt with them: held first, then the key. */
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void asterian_astral$pick(int code, int scan, int mods, CallbackInfoReturnable<Boolean> cir) {
        if (!(selectedKey instanceof AstralKey k)) return;
        InputConstants.Key key = code == 256 ? InputConstants.UNKNOWN : InputConstants.getKey(code, scan);
        cir.setReturnValue(true);
        if (KeyModifier.isModifier(key)) return;
        k.setKeyModifierAndCode(KeyModifier.now(), key);
        Minecraft.getInstance().options.save();
        selectedKey = null;
        lastKeySelection = Util.getMillis();
        keyBindsList.resetMappingAndUpdateButtons();
    }
}
