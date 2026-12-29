package dev.asterion.astral.mixin.client;

import dev.asterion.astral.client.ClientAstral;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While a spirit is being drawn its armour slots read as empty, so armour that mods draw in layers of their own stays away too. */
@Mixin(Player.class)
public abstract class PlayerArmorMixin {
    @Inject(method = "m_6844_", at = @At("HEAD"), cancellable = true, remap = false)
    private void asterian_astral$bare(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> cir) {
        if (slot.getType() != EquipmentSlot.Type.ARMOR) return;
        if (ClientAstral.hidesArmor()) {
            cir.setReturnValue(ItemStack.EMPTY);
            return;
        }
        // in another's body: wearing what that body wears
        ItemStack worn = ClientAstral.borrowedArmor((Player) (Object) this, slot);
        if (worn != null) cir.setReturnValue(worn);
    }

    /** Someone in another's body goes by that body's name. */
    @Inject(method = "m_5446_", at = @At("HEAD"), cancellable = true, remap = false)
    private void asterian_astral$borrowedName(CallbackInfoReturnable<net.minecraft.network.chat.Component> cir) {
        net.minecraft.network.chat.Component name = ClientAstral.borrowedName((Player) (Object) this);
        if (name != null) cir.setReturnValue(name);
    }
}
