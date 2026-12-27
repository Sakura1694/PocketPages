package dev.pages;

import java.util.List;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

record BoxGrid(List<Slot> cells) {
  static java.util.BitSet locks(net.minecraft.world.inventory.AbstractContainerMenu menu) {
    return new java.util.BitSet();
  }

  static final int BASE = 256;
  static int address(Slot s) { return BASE + s.f_40219_; }

  static BoxGrid of(net.minecraft.world.inventory.AbstractContainerMenu menu, Player player) {
    return new BoxGrid(List.of(menu.m_38853_(0)));
  }

  Slot slot(int id) {
    return id >= BASE && id - BASE < cells.size() ? cells.get(id - BASE) : null;
  }

  static boolean writable(Slot slot, Player player) {
    return !slot.locked;
  }

  static boolean accepts(Slot slot, ItemStack stack) {
    return !slot.locked && (stack == null || stack.m_41613_() <= 64);
  }

  static boolean commit(List<Slot> slots, List<ItemStack> items) {
    return VerifiedWrites.commit(
        items,
        i -> slots.get(i).stack,
        (i, value) -> slots.get(i).m_5852_(value),
        ItemStack::m_41777_,
        ItemStack::m_41728_);
  }
}
