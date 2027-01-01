package dev.asterion.astral.fabric.mixin.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.asterion.astral.fabric.neoforge.client.settings.AstralKey;
import dev.asterion.astral.fabric.neoforge.client.settings.KeyModifier;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void asterian_astral$click(InputConstants.Key key, CallbackInfo ci) {
        List<KeyMapping> all = asterian_astral$answering(key);
        if (all == null) return;
        for (KeyMapping k : all) ((KeyMappingAccess) k).asterian_astral$clicks(((KeyMappingAccess) k).asterian_astral$clicks() + 1);
        ci.cancel();
    }

    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private static void asterian_astral$set(InputConstants.Key key, boolean down, CallbackInfo ci) {
        List<KeyMapping> all = asterian_astral$answering(key);
        if (all == null) return;
        if (!down) for (KeyMapping k : KeyMappingAccess.asterian_astral$all().values()) if (((KeyMappingAccess) k).asterian_astral$key().equals(key)) k.setDown(false);
        if (down) for (KeyMapping k : all) k.setDown(true);
        ci.cancel();
    }

    /** All that answer a key, or null where none of the mod's is on it: then the game sees to it as ever. */
    @Unique
    private static List<KeyMapping> asterian_astral$answering(InputConstants.Key key) {
        boolean ours = false;
        for (AstralKey k : AstralKey.ALL) ours |= k.getKey().equals(key);
        if (!ours || key.equals(InputConstants.UNKNOWN)) return null;
        List<AstralKey> mine = AstralKey.answering(key);
        List<KeyMapping> all = new ArrayList<>(mine);
        if (mine.isEmpty() || mine.get(0).getKeyModifier() == KeyModifier.NONE) {
            for (KeyMapping k : KeyMappingAccess.asterian_astral$all().values()) if (!(k instanceof AstralKey) && ((KeyMappingAccess) k).asterian_astral$key().equals(key)) all.add(k);
        }
        return all;
    }
}
