package net.minecraft.world.entity.player;

import net.minecraft.world.item.ItemStack;

public class Inventory implements net.minecraft.world.Container {
  public Player f_35978_;

  public int m_6643_() {
    return slots.length;
  }

  public void m_6596_() {}

  ItemStack[] slots = new ItemStack[36];

  public Inventory() {
    java.util.Arrays.fill(slots, ItemStack.f_41583_);
  }

  public ItemStack m_8020_(int i) {
    return slots[i];
  }

  public void m_6836_(int i, ItemStack v) {
    slots[i] = v;
  }
}
