package dev.pages;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

final class PlayerSlots {
  static Inventory inventory(Slot slot) {
    if (slot == null) return null;
    if (slot.f_40218_ instanceof Inventory inv) return inv;
    if (slot instanceof SlotItemHandler wrapped && !StorageBridge.storageSlot(slot)) {
      IItemHandler handler = wrapped.getItemHandler();
      if (handler instanceof InvWrapper wrapper && wrapper.getInv() instanceof Inventory inv)
        return inv;
      if (handler instanceof PlayerMainInvWrapper main) return main.getInventoryPlayer();
    }
    return null;
  }

  static boolean belongs(Slot slot, Player p) {
    return p != null && inventory(slot) == p.m_150109_();
  }

  static boolean canTouch(Player p, int index) {
    if (p.f_36096_ == p.f_36095_) {
      return true;
    } else {
      for (Slot slot : p.f_36096_.f_38839_) {
        if (belongs(slot, p) && slot.getSlotIndex() == index) {
          return slot.m_6659_() && (!slot.m_6657_() || slot.m_8010_(p));
        }
      }

      return false;
    }
  }

  static boolean present(AbstractContainerMenu menu, Player p) {
    if (p != null && menu.f_38840_ > 0 && menu.f_38839_.size() >= 27) {
      int mask = 0;

      for (Slot slot : menu.f_38839_) {
        if (belongs(slot, p)) {
          int i = slot.getSlotIndex();
          if (i >= 9 && i < 36 && slot.m_6659_()) {
            if (slot.m_6657_() && !slot.m_8010_(p)) {
              return false;
            }

            mask = Rows.includePlayerSlot(mask, i);
          }
        }
      }

      return Rows.completeBag(mask);
    } else {
      return false;
    }
  }
}
