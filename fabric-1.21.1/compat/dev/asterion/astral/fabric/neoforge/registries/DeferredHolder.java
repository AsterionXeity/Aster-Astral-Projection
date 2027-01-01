package dev.asterion.astral.fabric.neoforge.registries;

import java.util.function.Supplier;

public final class DeferredHolder<R, T extends R> implements Supplier<T> {
    T value;

    DeferredHolder() {}

    @Override
    public T get() {
        if (value == null) throw new IllegalStateException("Not registered yet");
        return value;
    }
}
