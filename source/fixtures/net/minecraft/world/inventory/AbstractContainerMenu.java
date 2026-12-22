package net.minecraft.world.inventory;

import net.minecraft.world.item.ItemStack;

public class AbstractContainerMenu {
  public Slot m_38853_(int i) {
    return f_38839_.get(i);
  }

  public int f_38840_;
  public net.minecraft.core.NonNullList<Slot> f_38839_ = net.minecraft.core.NonNullList.m_122779_();
  public ItemStack cursor = ItemStack.f_41583_;

  public void m_182423_() {}

  public void m_142503_(ItemStack held) {
    cursor = held;
  }

  public ItemStack m_142621_() {
    return cursor;
  }
}
