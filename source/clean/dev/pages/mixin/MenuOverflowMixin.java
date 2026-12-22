package dev.pages.mixin;

import dev.pages.ManualMoves;
import dev.pages.Overflow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AbstractContainerMenu.class, remap = false)
abstract class MenuOverflowMixin {
  @Inject(
      method =
          "m_150399_(IILnet/minecraft/world/inventory/ClickType;Lnet/minecraft/world/entity/player/Player;)V",
      at = @At("HEAD"))
  private void pocketpages$beginClick(
      int slot, int button, ClickType type, Player player, CallbackInfo ci) {
    ManualMoves.beginClick((AbstractContainerMenu) (Object) this, player, slot, type);
  }

  @Inject(
      method =
          "m_150399_(IILnet/minecraft/world/inventory/ClickType;Lnet/minecraft/world/entity/player/Player;)V",
      at = @At("RETURN"))
  private void pocketpages$endClick(
      int slot, int button, ClickType type, Player player, CallbackInfo ci) {
    ManualMoves.endClick((AbstractContainerMenu) (Object) this, player);
  }

  @Inject(
      method = "m_38903_(Lnet/minecraft/world/item/ItemStack;IIZ)Z",
      at = @At("RETURN"),
      cancellable = true)
  private void pocketpages$afterMove(
      ItemStack stack,
      int start,
      int end,
      boolean reverse,
      CallbackInfoReturnable<Boolean> result) {
    if (!stack.m_41619_()
        && Overflow.fromMenu((AbstractContainerMenu) (Object) this, stack, start, end))
      result.setReturnValue(true);
  }
}
