package dev.asterion.astral;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The astral pocket: a step-in-place realm. A projected spirit closes its eyes on the world and opens them on a starry
 * sphere of its own, {@link #ROOM} blocks out from its middle, without going anywhere: the spirit stays exactly where
 * it was, and the realm is drawn only on its own screen. What it drops there is kept with the player (not in any
 * world), each kind of item in one floating heap with its place in the realm, and comes back the next time.
 */
public final class Pocket {
    public static final double ROOM = 40.0;
    public static final int MAX_ENTRIES = 256;
    /** Client to server, in {@link AstralNetwork.PocketPayload}. */
    public static final int CAMERA = 0, WITHDRAW = 1, LAYOUT = 2;
    private static final String TAG = "asterian_astral_pocket";

    /** Who is in their realm right now, and where in it they are looking from. */
    private static final Map<UUID, Vec3> INSIDE = new HashMap<>();

    private Pocket() {}

    public static boolean inside(Player p) {
        return INSIDE.containsKey(p.getUUID());
    }

    /** The pocket key. */
    static void toggle(ServerPlayer p) {
        if (Dreams.inside(p)) Dreams.leave(p, false);
        else if (inside(p)) leave(p, false);
        else enter(p);
    }

    private static void enter(ServerPlayer p) {
        if (!AstralManager.isAstral(p)) {
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.pocket.body"), 0xFF9FB8);
            return;
        }
        if (AstralManager.riding(p)) {
            Powers.say(p, "possess.busy", 0xFF9FB8);
            return;
        }
        if (Exchange.on(p)) {
            Powers.say(p, "possess.pocket", 0xFF9FB8); // what they carry is not theirs to put away
            return;
        }
        INSIDE.put(p.getUUID(), Vec3.ZERO);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8F, 1.3F);
        sync(p);
    }

    /** Out of the realm and back to the world (quietly when projection itself is ending). */
    static void leave(ServerPlayer p, boolean quiet) {
        if (INSIDE.remove(p.getUUID()) == null) return;
        if (!quiet) p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8F, 0.8F);
        sync(p);
    }

    static void forget(ServerPlayer p) {
        INSIDE.remove(p.getUUID());
    }

    static void tick(ServerPlayer p) {
        if (inside(p) && !AstralManager.isAstral(p)) leave(p, true);
    }

    static void handle(ServerPlayer p, AstralNetwork.PocketPayload msg) {
        if (Dreams.inside(p)) {
            if (msg.action() == CAMERA) Dreams.move(p, msg.x(), msg.y(), msg.z(), msg.id());
            return;
        }
        if (!inside(p)) return;
        Vec3 at = clamp(new Vec3(msg.x(), msg.y(), msg.z()), ROOM - 1.0);
        switch (msg.action()) {
            case CAMERA -> INSIDE.put(p.getUUID(), at);
            case WITHDRAW -> withdraw(p, msg.id());
            case LAYOUT -> {
                CompoundTag e = find(p, msg.id());
                if (e != null) {
                    Vec3 put = clamp(new Vec3(msg.x(), msg.y(), msg.z()), ROOM - 0.6);
                    e.putDouble("x", put.x);
                    e.putDouble("y", put.y);
                    e.putDouble("z", put.z);
                }
            }
            default -> { }
        }
    }

    /**
     * Something let go of inside the realm: it joins the heap of its kind if there is one, else floats out ahead of
     * where the spirit is looking from. False (nothing kept) when the realm is full.
     */
    static boolean deposit(ServerPlayer p, ItemStack stack) {
        if (!inside(p) || stack.isEmpty()) return false;
        ListTag list = entries(p);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.getCompound(i);
            ItemStack kind = loadStack(p.registryAccess(), e.getCompound("Item"));
            if (ItemStack.isSameItemSameComponents(kind, stack)) {
                e.putInt("Count", e.getInt("Count") + stack.getCount());
                chime(p, 1.4F);
                sync(p);
                return true;
            }
        }
        if (list.size() >= MAX_ENTRIES) {
            AstralManager.feedback(p, Component.translatable("message.asterian_astral.pocket.full"), 0xFF9FB8);
            return false;
        }
        Vec3 cam = INSIDE.getOrDefault(p.getUUID(), Vec3.ZERO);
        Vec3 at = clamp(cam.add(p.getLookAngle().scale(1.6)), ROOM - 0.6);
        CompoundTag e = new CompoundTag();
        CompoundTag root = root(p);
        int id = root.getInt("next") + 1;
        root.putInt("next", id);
        e.putInt("id", id);
        e.put("Item", saveStack(p.registryAccess(), stack));
        e.putInt("Count", stack.getCount());
        e.putDouble("x", at.x);
        e.putDouble("y", at.y);
        e.putDouble("z", at.z);
        list.add(e);
        chime(p, 1.4F);
        sync(p);
        return true;
    }

    /** One stack of a heap back into the inventory (as much as fits). */
    private static void withdraw(ServerPlayer p, int id) {
        ListTag list = entries(p);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.getCompound(i);
            if (e.getInt("id") != id) continue;
            ItemStack kind = loadStack(p.registryAccess(), e.getCompound("Item"));
            int count = e.getInt("Count");
            if (kind.isEmpty() || count <= 0) {
                list.remove(i);
                sync(p);
                return;
            }
            ItemStack give = kind.copyWithCount(Math.min(count, kind.getMaxStackSize()));
            int before = give.getCount();
            p.getInventory().add(give);
            int taken = before - give.getCount();
            if (taken > 0) {
                count -= taken;
                if (count <= 0) list.remove(i);
                else e.putInt("Count", count);
                p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.6F);
                chime(p, 1.8F);
            } else {
                AstralManager.feedback(p, Component.translatable("message.asterian_astral.pocket.no_room"), 0xFF9FB8);
            }
            sync(p);
            return;
        }
    }

    private static void chime(ServerPlayer p, float pitch) {
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6F, pitch);
    }

    /** What the realm holds (the whole of it while inside, nothing outside) to its owner's screen. */
    static void sync(ServerPlayer p) {
        boolean in = inside(p);
        List<CompoundTag> out = new ArrayList<>();
        if (in) {
            ListTag list = entries(p);
            for (int i = 0; i < list.size(); i++) out.add(list.getCompound(i).copy());
        }
        AstralNetwork.sendToPlayer(p, new AstralNetwork.PocketSyncPayload(in, out));
    }

    /** Carries the realm over to the new player object after death or the End's exit portal. */
    static void copy(Player from, Player to) {
        CompoundTag old = dev.asterion.astral.fabric.Kept.of(from);
        if (old.contains(TAG, Tag.TAG_COMPOUND)) dev.asterion.astral.fabric.Kept.of(to).put(TAG, old.getCompound(TAG).copy());
    }

    // ------------------------------------------------------------------ storage

    private static CompoundTag root(Player p) {
        CompoundTag data = dev.asterion.astral.fabric.Kept.of(p);
        if (!data.contains(TAG, Tag.TAG_COMPOUND)) data.put(TAG, new CompoundTag());
        return data.getCompound(TAG);
    }

    private static ListTag entries(Player p) {
        CompoundTag root = root(p);
        if (!root.contains("entries", Tag.TAG_LIST)) root.put("entries", new ListTag());
        return root.getList("entries", Tag.TAG_COMPOUND);
    }

    private static CompoundTag find(Player p, int id) {
        ListTag list = entries(p);
        for (int i = 0; i < list.size(); i++) if (list.getCompound(i).getInt("id") == id) return list.getCompound(i);
        return null;
    }

    private static Vec3 clamp(Vec3 v, double r) {
        double l = v.length();
        return l > r ? v.scale(r / l) : v;
    }

    /** One of a kind, without its count (heaps keep their count beside it, past any stack limit). */
    public static CompoundTag saveStack(HolderLookup.Provider reg, ItemStack stack) {
        return (CompoundTag) stack.copyWithCount(1).save(reg);
    }

    public static ItemStack loadStack(HolderLookup.Provider reg, CompoundTag tag) {
        return ItemStack.parseOptional(reg, tag);
    }
}
