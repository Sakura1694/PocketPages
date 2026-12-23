package dev.pages;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class Undo implements AutoCloseable {
  private static final UndoHistory<ServerPlayer, AbstractContainerMenu, Undo.Snapshot> last =
      new UndoHistory<>(Undo.Snapshot::same);
  private static final java.util.Map<ServerPlayer, Object> epochs = new java.util.WeakHashMap<>();
  private final Object epoch;
  final ServerPlayer p;
  final Undo.Snapshot before;

  static Undo start(ServerPlayer p, boolean enabled) {
    return enabled
            && p != null
            && p.m_6084_()
            && !p.m_5833_()
            && Pages.canNavigate(p, p.f_36096_.f_38840_)
        ? new Undo(p)
        : null;
  }

  private Undo(ServerPlayer p) {
    this.p = p;
    epoch = epochs.get(p);
    this.before = Undo.Snapshot.of(p);
  }

  @Override
  public void close() {
    if (epoch != epochs.get(p)) return;
    Undo.Snapshot after = Undo.Snapshot.of(this.p);
    last.record(this.p, this.p.f_36096_, this.before, after);
  }

  static void clear(ServerPlayer p) {
    last.clear(p);
    epochs.put(p, new Object());
  }

  static void restore(ServerPlayer p, int id) {
    if (Pages.canNavigate(p, id) && p.m_6084_() && !p.m_5833_()) {
      CompoundTag d = PageInventory.state(p);
      if (!last.has(p)) {
        Organize.sync(p, d, "没有可撤回的操作");
      } else {
        Undo.Snapshot before = last.take(p, p.f_36096_, Undo.Snapshot.of(p));
        if (before == null) {
          Organize.sync(p, d, "页面、箱子或物品已变化，未撤回");
        } else {
          for (int i = 41; i < before.slots.size(); i++) {
            Slot slot = p.f_36096_.m_38853_(before.addresses.get(i - 41));
            if (!ItemStack.m_41728_(slot.m_7993_(), before.slots.get(i))
                && (!BoxGrid.writable(slot, p) || !BoxGrid.accepts(slot, before.slots.get(i)))) {
              Organize.sync(p, d, "容器格已受限，未撤回");
              return;
            }
          }

          BitSet protectedSlots = BoxGrid.locks(p.f_36096_);
          protectedSlots.clear();
          protectedSlots.or(before.locks);

          for (String k : new HashSet<>(d.m_128431_())) {
            d.m_128473_(k);
          }

          d.m_128391_(before.data);

          for (int ix = 0; ix < before.slots.size(); ix++) {
            ItemStack s = before.slots.get(ix);
            if (!ItemStack.m_41728_(
                s,
                ix < 41
                    ? p.m_150109_().m_8020_(ix)
                    : p.f_36096_.m_38853_(before.addresses.get(ix - 41)).m_7993_())) {
              if (ix < 41) {
                p.m_150109_().m_6836_(ix, s.m_41777_());
              } else {
                p.f_36096_.m_38853_(before.addresses.get(ix - 41)).m_5852_(s.m_41777_());
              }
            }
          }

          p.f_36096_.m_142503_(before.held.m_41777_());
          ManualMoves.clear(p);
          Operations.clear(p);
          p.m_150109_().m_6596_();
          p.f_36096_.m_182423_();
          Organize.sync(p, d, "已撤回上一步");
        }
      }
    }
  }

  record Snapshot(
      CompoundTag data,
      List<ItemStack> slots,
      List<Integer> addresses,
      BitSet locks,
      ItemStack held) {
    static Undo.Snapshot of(ServerPlayer p) {
      ArrayList<ItemStack> items = new ArrayList<>();

      for (int i = 0; i < 41; i++) {
        items.add(p.m_150109_().m_8020_(i).m_41777_());
      }

      ArrayList<Integer> addresses = new ArrayList<>();
      BoxGrid grid = BoxGrid.of(p.f_36096_, p);
      if (grid != null) {
        for (Slot cell : grid.cells()) {
          addresses.add(cell.f_40219_);
          items.add(cell.m_7993_().m_41777_());
        }
      }

      return new Undo.Snapshot(
          PageInventory.state(p).m_6426_(),
          items,
          addresses,
          (BitSet) BoxGrid.locks(p.f_36096_).clone(),
          p.f_36096_.m_142621_().m_41777_());
    }

    boolean same(Undo.Snapshot other) {
      if (this.locks.equals(other.locks)
          && this.addresses.equals(other.addresses)
          && this.slots.size() == other.slots.size()
          && this.data.equals(other.data)
          && ItemStack.m_41728_(this.held, other.held)) {
        for (int i = 0; i < this.slots.size(); i++) {
          if (!ItemStack.m_41728_(this.slots.get(i), other.slots.get(i))) {
            return false;
          }
        }

        return true;
      } else {
        return false;
      }
    }
  }
}
