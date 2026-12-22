package net.minecraft.world.inventory;

import net.minecraft.world.item.ItemStack;

public class Slot {
  public net.minecraft.world.Container f_40218_;
  public int index, f_40219_;
  public int cap = 64;

  public boolean m_8010_(net.minecraft.world.entity.player.Player p) {
    return !locked;
  }

  public int getSlotIndex() {
    return index;
  }

  public boolean m_6659_() {
    return true;
  }

  public boolean m_5857_(ItemStack item) {
    return !locked;
  }

  public boolean locked, reject;
  public ItemStack stack;

  public Slot(int count) {
    stack = new ItemStack(count);
  }

  public int m_6641_() {
    return cap;
  }

  public int m_5866_(ItemStack item) {
    return cap;
  }

  public ItemStack m_7993_() {
    return stack;
  }

  public boolean m_6657_() {
    return !stack.m_41619_();
  }

  public void m_5852_(ItemStack value) {
    if (!reject) stack = value;
  }
}
