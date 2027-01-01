package dev.asterion.astral.client;

import dev.asterion.astral.AstralSounds;
import dev.asterion.astral.RiftEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The hum of the astral: from every open rift gate, and all around you in the pocket realm. */
final class AstralHum extends AbstractTickableSoundInstance {
    private static final float GATE = 0.6F, REALM = 0.45F;
    private static final Map<Integer, AstralHum> GATES = new HashMap<>();
    private static AstralHum realm;

    /** The gate it comes from, or null for the pocket realm. */
    private final RiftEntity gate;

    private AstralHum(RiftEntity gate) {
        super(AstralSounds.HUM, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
        this.gate = gate;
        looping = true;
        delay = 0;
        volume = 0.0F;
        if (gate == null) {
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            pitch = 0.75F; // the realm hums a fourth lower than its gates
        } else {
            // the two gates of a pair are a fifth apart, so together they make a chord
            pitch = (gate.getId() & 1) == 0 ? 1.0F : 1.5F;
            place();
        }
    }

    private void place() {
        Vec3 at = gate.middle();
        x = at.x;
        y = at.y;
        z = at.z;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (gate == null) {
            volume = REALM * ClientPocket.presence();
            if (!ClientPocket.inside()) stop();
            return;
        }
        if (gate.isRemoved() || gate.level() != Minecraft.getInstance().level) {
            stop();
            return;
        }
        place();
        volume = GATE * gate.openNow * (1.0F - ClientPocket.presence()) * (pitch > 1.0F ? 0.6F : 1.0F);
    }

    static void tickAll(Minecraft mc) {
        if (mc.level == null) {
            GATES.clear();
            realm = null;
            return;
        }
        if (ClientPocket.inside()) {
            if (realm == null || realm.isStopped() || !mc.getSoundManager().isActive(realm) && mc.level.getGameTime() % 20L == 0L) {
                realm = new AstralHum(null);
                mc.getSoundManager().play(realm);
            }
        } else realm = null;
        if (mc.level.getGameTime() % 5L != 0L) return;
        GATES.values().removeIf(h -> h.isStopped() || h.gate.isRemoved());
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof RiftEntity g)) continue;
            AstralHum h = GATES.get(g.getId());
            // (sounds are dropped when the game reloads them, or when too many play at once)
            if (h != null && h.gate == g && (mc.getSoundManager().isActive(h) || mc.level.getGameTime() % 40L != 0L)) continue;
            if (h != null) mc.getSoundManager().stop(h);
            h = new AstralHum(g);
            GATES.put(g.getId(), h);
            mc.getSoundManager().play(h);
        }
    }

    /** For looking into: how many play right now. */
    static String playing(Minecraft mc) {
        int n = 0;
        for (AstralHum h : GATES.values()) if (mc.getSoundManager().isActive(h)) n++;
        return "gates " + n + "/" + GATES.size() + " realm " + (realm != null && mc.getSoundManager().isActive(realm) ? realm.volume : -1);
    }
}
