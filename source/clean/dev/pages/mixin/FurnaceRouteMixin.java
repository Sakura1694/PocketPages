package dev.pages.mixin;

import dev.pages.FurnaceRoute;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = AbstractFurnaceMenu.class, remap = false)
abstract class FurnaceRouteMixin implements FurnaceRoute {
  @Shadow
  protected abstract boolean m_38977_(ItemStack stack);

  @Shadow
  protected abstract boolean m_38988_(ItemStack stack);

  public int pocketpages$target(ItemStack stack) {
    return m_38977_(stack) ? 0 : m_38988_(stack) ? 1 : -1;
  }
}
