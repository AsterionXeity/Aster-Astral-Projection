package dev.asterion.astral.fabric.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EffectInstance.class)
public abstract class EffectInstanceMixin {
    /** The game only looks for screen shaders among its own: a name with a namespace in front is looked for there. */
    @WrapOperation(method = {"<init>", "getOrCreate"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/resources/ResourceLocation;withDefaultNamespace(Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;"))
    private static ResourceLocation asterian_astral$place(String path, Operation<ResourceLocation> then) {
        int from = path.lastIndexOf('/', Math.max(0, path.indexOf("asterian_astral:"))) + 1, colon = path.indexOf(':');
        if (!path.contains("asterian_astral:")) return then.call(path);
        return ResourceLocation.fromNamespaceAndPath(path.substring(from, colon), path.substring(0, from) + path.substring(colon + 1));
    }
}
