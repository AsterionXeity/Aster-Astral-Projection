package dev.asterion.astral.client;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Which texture cuts out a piece of an entity's shape, whatever render type it was drawn with (also through wrappers
 * such as Iris's). Shadows, name tags, enchantment glint and untextured or non-quad drawing are left out. The name and
 * texture are read from the render type's description ("RenderType[name:CompositeState[[texture[Optional[ns:path](blur=..."),
 * the same in every version and needing no access to Minecraft's private render state.
 */
public final class AuraOutline {
    private static final Map<Class<?>, Optional<Method>> UNWRAP = new ConcurrentHashMap<>();
    private static final Pattern TEXTURE = Pattern.compile("texture\\[Optional\\[([a-z0-9_.\\-]+:[a-z0-9_./\\-]+)\\]\\(blur=");
    private static final String[] SKIP = {"shadow", "text", "glint", "line", "leash", "lightning", "debug", "gui", "beam", "crumbling", "water_mask", "outline", "particle"};
    /** Textures that never glow: the rune circle under a vacated body is light on the ground, not part of anyone. */
    private static final String[] SKIP_TEXTURES = {"asterian_astral:textures/entity/astral_circle"};
    private static final Map<RenderType, Optional<ResourceLocation>> TEXTURES = Collections.synchronizedMap(new WeakHashMap<>());

    /** Textures that never take the outline or the astral light (the sigil). */
    static boolean skips(ResourceLocation tex) {
        String s = tex.toString();
        for (String skip : SKIP_TEXTURES) if (s.startsWith(skip)) return true;
        return false;
    }

    /** The texture a solid, textured render type draws with (through wrappers), or null for anything that should not glow. */
    public static ResourceLocation textureOf(RenderType type) {
        return TEXTURES.computeIfAbsent(type, t -> {
            RenderType r = inner(t);
            if (r.isOutline() || !composite(r)) return Optional.empty();
            return Optional.ofNullable(texture(r));
        }).orElse(null);
    }

    private static RenderType inner(RenderType type) {
        RenderType r = type;
        for (int i = 0; i < 4 && !composite(r); i++) {
            RenderType inner = unwrap(r);
            if (inner == null || inner == r) break;
            r = inner;
        }
        return r;
    }

    private static ResourceLocation texture(RenderType r) {
        if (r.mode() != VertexFormat.Mode.QUADS || !r.format().getElements().contains(DefaultVertexFormat.ELEMENT_UV0)) return null;
        String name = nameOf(r);
        for (String s : SKIP) if (name.contains(s)) return null;
        Matcher m = TEXTURE.matcher(r.toString());
        if (!m.find()) return null;
        String path = m.group(1);
        for (String s : SKIP_TEXTURES) if (path.startsWith(s)) return null;
        return ResourceLocation.tryParse(path);
    }

    private static boolean composite(RenderType r) {
        String s = r.toString();
        return s.startsWith("RenderType[") && s.contains(":CompositeState[");
    }

    /** "RenderType[name:CompositeState[...]]" gives the name; names may hold a colon of their own. */
    private static String nameOf(RenderType r) {
        String s = r.toString();
        int start = s.indexOf('[') + 1, end = s.indexOf(":CompositeState[");
        return (end > start ? s.substring(start, end) : s).toLowerCase(Locale.ROOT);
    }

    private static RenderType unwrap(RenderType r) {
        Optional<Method> m = UNWRAP.computeIfAbsent(r.getClass(), c -> {
            try {
                Method found = c.getMethod("unwrap");
                return RenderType.class.isAssignableFrom(found.getReturnType()) ? Optional.of(found) : Optional.empty();
            } catch (NoSuchMethodException e) {
                return Optional.empty();
            }
        });
        if (m.isEmpty()) return null;
        try {
            return (RenderType) m.get().invoke(r);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private AuraOutline() {}
}
