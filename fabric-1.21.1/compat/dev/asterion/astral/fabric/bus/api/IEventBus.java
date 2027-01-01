package dev.asterion.astral.fabric.bus.api;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Hands events to the static methods marked with {@link SubscribeEvent}, the most important first; a cancelled event goes no further. */
public final class IEventBus {
    private record Listener(EventPriority priority, Consumer<Event> run) {}

    private final Map<Class<?>, Listener[]> listeners = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    public void register(Class<?> of) {
        MethodHandles.Lookup look = MethodHandles.lookup();
        for (Method m : of.getDeclaredMethods()) {
            SubscribeEvent mark = m.getAnnotation(SubscribeEvent.class);
            if (mark == null || !Modifier.isStatic(m.getModifiers()) || !Modifier.isPublic(m.getModifiers()) || m.getParameterCount() != 1) continue;
            Class<?> type = m.getParameterTypes()[0];
            try {
                m.setAccessible(true);
                MethodHandle h = look.unreflect(m);
                MethodHandle call = h.asType(MethodType.methodType(void.class, Event.class));
                Consumer<Event> run = e -> {
                    try {
                        call.invokeExact(e);
                    } catch (RuntimeException | Error ex) {
                        throw ex;
                    } catch (Throwable ex) {
                        throw new RuntimeException(ex);
                    }
                };
                add(type, new Listener(mark.priority(), run));
            } catch (Throwable ex) {
                throw new IllegalStateException("Cannot listen with " + m, ex);
            }
        }
    }

    private synchronized void add(Class<?> type, Listener l) {
        List<Listener> all = new ArrayList<>(List.of(listeners.getOrDefault(type, new Listener[0])));
        all.add(l);
        all.sort(Comparator.comparing(Listener::priority));
        listeners.put(type, all.toArray(new Listener[0]));
    }

    public <T extends Event> T post(T event) {
        Listener[] all = listeners.get(event.getClass());
        if (all != null) {
            for (Listener l : all) {
                if (event.isCanceled()) break;
                l.run.accept(event);
            }
        }
        return event;
    }
}
