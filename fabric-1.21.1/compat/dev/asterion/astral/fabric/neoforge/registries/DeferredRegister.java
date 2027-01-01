package dev.asterion.astral.fabric.neoforge.registries;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

public final class DeferredRegister<R> {
    private final ResourceKey<? extends Registry<R>> where;
    private final String mod;
    private final List<Runnable> waiting = new ArrayList<>();

    private DeferredRegister(ResourceKey<? extends Registry<R>> where, String mod) {
        this.where = where;
        this.mod = mod;
    }

    public static <R> DeferredRegister<R> create(ResourceKey<? extends Registry<R>> where, String mod) {
        return new DeferredRegister<>(where, mod);
    }

    @SuppressWarnings("unchecked")
    public <T extends R> DeferredHolder<R, T> register(String name, Supplier<? extends T> made) {
        DeferredHolder<R, T> h = new DeferredHolder<>();
        waiting.add(() -> h.value = Registry.register((Registry<R>) BuiltInRegistries.REGISTRY.get(where.location()), ResourceLocation.fromNamespaceAndPath(mod, name), (T) made.get()));
        return h;
    }

    /** Puts everything into the game, once, while the mod starts. */
    public void register() {
        waiting.forEach(Runnable::run);
        waiting.clear();
    }
}
