package net.minecraftforge.event.entity.living;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public class LivingEntityUseItemEvent {
  public record Tick(LivingEntity getEntity, ItemStack getItem, int getDuration) {}

  public static class Finish {
    private final LivingEntity p;
    private final ItemStack stack;
    private ItemStack result;

    public Finish(LivingEntity p, ItemStack original) {
      this.p = p;
      stack = original;
      result = original;
    }

    public LivingEntity getEntity() {
      return p;
    }

    public ItemStack getItem() {
      return stack;
    }

    public ItemStack getResultStack() {
      return result;
    }

    public void setResultStack(ItemStack r) {
      result = r;
    }
  }
}
