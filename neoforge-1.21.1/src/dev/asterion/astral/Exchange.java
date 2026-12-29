package dev.asterion.astral;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * While a spirit walks about in another's body the two hold each other's inventories: hotbar, backpack, armour and
 * offhand. The stacks themselves change hands, so nothing is ever copied. Astral pockets stay with their owners, and
 * shut, as they would otherwise take in or give out the wrong player's things.
 *
 * What goes to disk is always each player's own inventory ({@link #saved}), so a crash in the middle leaves nobody
 * with the other's things.
 */
public final class Exchange {
    /** Both ways round. */
    private static final Map<UUID, UUID> WITH = new HashMap<>();

    /** Holding another's inventory right now. */
    public static boolean on(Player p) {
        return !WITH.isEmpty() && WITH.containsKey(p.getUUID());
    }

    /** Trades the two inventories, unless one of them is in a trade already. */
    static void begin(ServerPlayer guest, ServerPlayer host) {
        if (!AstralConfig.POSSESSION_ITEMS.get() || on(guest) || on(host)) return;
        Pocket.leave(host, true);
        trade(guest, host);
        WITH.put(guest.getUUID(), host.getUUID());
        WITH.put(host.getUUID(), guest.getUUID());
    }

    /** Everyone has their own things again. */
    static void end(ServerPlayer p) {
        ServerPlayer other = partner(p);
        if (other == null) return;
        trade(p, other);
        WITH.remove(p.getUUID());
        WITH.remove(other.getUUID());
    }

    static void clear() {
        WITH.clear();
    }

    private static ServerPlayer partner(ServerPlayer p) {
        UUID id = WITH.get(p.getUUID());
        return id == null ? null : p.server.getPlayerList().getPlayer(id);
    }

    private static void trade(ServerPlayer a, ServerPlayer b) {
        settle(a);
        settle(b);
        Inventory x = a.getInventory(), y = b.getInventory();
        for (int i = 0, n = Math.min(x.getContainerSize(), y.getContainerSize()); i < n; i++) {
            ItemStack was = x.getItem(i);
            x.setItem(i, y.getItem(i));
            y.setItem(i, was);
        }
        int slot = x.selected;
        x.selected = y.selected;
        y.selected = slot;
        show(a);
        show(b);
    }

    /** Whatever is on the cursor or laid out in a menu goes back into the inventory it came from first. */
    private static void settle(ServerPlayer p) {
        p.stopUsingItem();
        if (p.containerMenu != p.inventoryMenu) p.closeContainer();
        else p.doCloseContainer();
    }

    private static void show(ServerPlayer p) {
        p.getInventory().setChanged();
        p.connection.send(new ClientboundSetCarriedItemPacket(p.getInventory().selected));
        p.inventoryMenu.sendAllDataToRemote();
    }

    /** The player is being written to disk: their own inventory goes there, not the one they hold. */
    public static void saved(Player p, CompoundTag tag) {
        if (!on(p) || !(p instanceof ServerPlayer sp)) return;
        ServerPlayer other = partner(sp);
        if (other == null) return;
        tag.put("Inventory", other.getInventory().save(new ListTag()));
        tag.putInt("SelectedItemSlot", other.getInventory().selected);
    }

    private Exchange() {}
}
