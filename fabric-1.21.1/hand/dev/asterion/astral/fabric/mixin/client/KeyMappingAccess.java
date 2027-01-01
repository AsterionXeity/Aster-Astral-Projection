package dev.asterion.astral.fabric.mixin.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.class)
public interface KeyMappingAccess {
    @Accessor("ALL")
    static Map<String, KeyMapping> asterian_astral$all() {
        throw new AssertionError();
    }

    @Accessor("key")
    InputConstants.Key asterian_astral$key();

    @Accessor("clickCount")
    int asterian_astral$clicks();

    @Accessor("clickCount")
    void asterian_astral$clicks(int to);
}
