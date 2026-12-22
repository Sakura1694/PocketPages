package dev.pages.mixin;

import dev.pages.Overflow;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Inventory.class, remap = false)
abstract class InventoryOverflowMixin {
  @Inject(
      method = "m_36040_(ILnet/minecraft/world/item/ItemStack;)Z",
      at = @At("HEAD"),
      cancellable = true)
  private void pocketpages$pickup(
      int slot, ItemStack item, CallbackInfoReturnable<Boolean> result) {
    Inventory inv = (Inventory) (Object) this;
    if (slot == -1 && Overflow.pickup(inv, item))
      result.setReturnValue(Overflow.accept(inv, item, true, true));
  }

  @Inject(
      method = "m_36040_(ILnet/minecraft/world/item/ItemStack;)Z",
      at = @At("RETURN"),
      cancellable = true)
  private void pocketpages$afterAdd(
      int slot, ItemStack stack, CallbackInfoReturnable<Boolean> result) {
    if (slot == -1
        && !result.getReturnValueZ()
        && !stack.m_41619_()
        && Overflow.add((Inventory) (Object) this, stack, false)) result.setReturnValue(true);
  }

  @Inject(
      method = "m_150076_(Lnet/minecraft/world/item/ItemStack;Z)V",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/player/Player;m_36176_(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;"),
      cancellable = true)
  private void pocketpages$beforeReturnDrop(ItemStack stack, boolean sync, CallbackInfo ci) {
    if (Overflow.add((Inventory) (Object) this, stack, true) && stack.m_41619_()) ci.cancel();
  }
}
