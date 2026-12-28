package dev.pages;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.WeakHashMap;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.FurnaceResultSlot;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.ShulkerBoxSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

record BoxGrid(int width, int rows, List<Slot> cells, List<Slot> layout) {
  static final int BASE = 256;
  private static final Map<AbstractContainerMenu, BitSet> locks = new WeakHashMap<>();

  BoxGrid(int width, int rows, List<Slot> cells) {
    this(width, rows, cells, cells);
  }

  static BitSet locks(AbstractContainerMenu menu) {
    return locks.computeIfAbsent(menu, m -> new BitSet());
  }

  static boolean locked(Player p, int address) {
    BitSet bits = locks.get(p.f_36096_);
    return bits != null && address >= 256 && address < 804 && bits.get(address - 256);
  }

  static int address(Slot s) {
    return 256 + s.f_40219_;
  }

  Slot slot(int id) {
    for (Slot s : this.cells) {
      if (address(s) == id) {
        return s;
      }
    }

    return null;
  }

  static BoxGrid of(AbstractContainerMenu menu, Player player) {
    if (player != null
        && menu.f_38840_ > 0
        && menu.f_38839_.size() <= 548
        && menu.f_38839_.size() >= 41) {
      if (StorageBridge.storageMenu(menu)) {
        return StorageBridge.detect(menu, player);
      } else if (!PlayerSlots.present(menu, player)) {
        return null;
      } else {
        Map<Object, List<GridShape.Cell>> stores = new IdentityHashMap<>();
        String name = menu.getClass().getName().toLowerCase(Locale.ROOT);
        boolean known =
            menu instanceof ChestMenu
                || name.matches(".*(chest|barrel|storage|shulker|crate|backpack|vault).*");
        int extra = 0;

        for (Slot s : menu.f_38839_) {
          if (!PlayerSlots.belongs(s, player)) {
            extra++;
            if (s.m_6659_()
                && s.f_40219_ >= 0
                && s.f_40219_ < menu.f_38839_.size()
                && menu.m_38853_(s.f_40219_) == s
                && s.m_6641_() >= 16
                && !(s instanceof ResultSlot)
                && !(s instanceof FurnaceResultSlot)
                && !(s.f_40218_ instanceof CraftingContainer)
                && !(s.f_40218_ instanceof ResultContainer)) {
              Object store;
              if (s instanceof SlotItemHandler wrapped) {
                IItemHandler handler = wrapped.getItemHandler();
                if (!(handler instanceof IItemHandlerModifiable)
                    || !known
                        && handler.getSlots() < 27
                        && (!(handler instanceof ItemStackHandler)
                            || s.getClass() != SlotItemHandler.class)) {
                  continue;
                }

                store = handler;
              } else {
                if (!known
                    && s.f_40218_.m_6643_() < 27
                    && s.getClass() != Slot.class
                    && s.getClass() != ShulkerBoxSlot.class) {
                  continue;
                }

                store = s.f_40218_;
              }

              stores
                  .computeIfAbsent(store, k -> new ArrayList<>())
                  .add(new GridShape.Cell(s.f_40220_, s.f_40221_, s.f_40219_, s.getSlotIndex()));
            }
          }
        }

        BoxGrid best = null;

        for (Entry<Object, List<GridShape.Cell>> entry : stores.entrySet()) {
          Object store = entry.getKey();
          List<GridShape.Cell> positions = entry.getValue();
          int size = store instanceof IItemHandler h ? h.getSlots() : ((Container) store).m_6643_();
          if (size == extra || size >= 27 && size > extra / 2) {
            GridShape grid = GridShape.detect(positions, size);
            if (grid != null) {
              if (best != null) {
                return null;
              }

              ArrayList<Slot> cells = new ArrayList<>();

              for (int id : grid.order()) {
                cells.add(menu.m_38853_(id));
              }

              best = new BoxGrid(grid.width(), grid.rows(), List.copyOf(cells));
            }
          }
        }

        return best;
      }
    } else {
      return null;
    }
  }

  static boolean writable(Slot s, Player p) {
    if (s == null || !s.m_6659_() || StorageBridge.restricted(s)) {
      return false;
    } else if (locked(p, address(s))) {
      return false;
    } else if (!s.m_6657_()) {
      if (s instanceof SlotItemHandler h) {
        IItemHandler handler = h.getItemHandler();
        int idx = s.getSlotIndex();
        return idx >= 0 && idx < handler.getSlots() && handler.getSlotLimit(idx) > 0;
      }
      return true;
    } else if (!s.m_8010_(p)) {
      return false;
    } else {
      ItemStack item = s.m_7993_();
      if (s instanceof SlotItemHandler h) {
        IItemHandler handler = h.getItemHandler();
        int idx = s.getSlotIndex();
        if (idx < 0 || idx >= handler.getSlots() || handler.getSlotLimit(idx) <= 0) {
          return false;
        }
        ItemStack extracted = handler.extractItem(idx, item.m_41613_(), true);
        if (!ItemHandlerGuard.exactEqual(item, extracted)) {
          return false;
        }
      } else if (!s.f_40218_.m_271862_(p.m_150109_(), s.getSlotIndex(), item)) {
        return false;
      }

      return item.m_41613_() <= Storage.base(item) && accepts(s, item);
    }
  }

  static boolean commit(List<Slot> slots, List<ItemStack> values) {
    List<ItemStack> desired = values.stream().map(s -> s == null ? ItemStack.f_41583_ : s).toList();
    return VerifiedWrites.commit(
        desired,
        i -> slots.get(i).m_7993_(),
        (i, s) -> slots.get(i).m_5852_(s),
        ItemStack::m_41777_,
        ItemHandlerGuard::exactEqual);
  }

  static boolean accepts(Slot s, ItemStack item) {
    if (item != null && !item.m_41619_()) {
      if (!s.m_5857_(item)
          || item.m_41613_() > Storage.base(item)
          || item.m_41613_() > s.m_6641_()) {
        return false;
      } else if (StorageBridge.storageSlot(s)) {
        return item.m_41613_() <= s.m_5866_(item);
      } else if (s instanceof SlotItemHandler h) {
        return item.m_41613_() <= s.m_5866_(item)
            && ItemHandlerGuard.canTransitionSimulated(
                h.getItemHandler(), s.getSlotIndex(), s.m_7993_(), item);
      } else {
        return s.f_40218_.m_7013_(s.getSlotIndex(), item) && item.m_41613_() <= s.m_5866_(item);
      }
    } else {
      return true;
    }
  }
}
