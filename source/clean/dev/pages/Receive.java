package dev.pages;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.SortedSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class Receive {
  static String take(ServerPlayer p, CompoundTag d, List<Slot> sources) {
    Directory dir = Layout.directory(d);
    int current = d.m_128451_("active");
    SortedSet<Integer> used = Layout.used(d);
    HashMap<Integer, List<Integer>> routes = new HashMap<>();
    LinkedHashMap<Receive.Address, ItemStack> pending = new LinkedHashMap<>();
    HashMap<Receive.Address, ItemStack> before = new HashMap<>();
    HashMap<Receive.Address, ItemStack> cache = new HashMap<>();
    ArrayList<Receive.Debit> debit = new ArrayList<>();
    int count = 0;
    boolean partial = false;

    for (Slot slot : sources) {
      if (slot.m_6657_()) {
        if (!BoxGrid.writable(slot, p)) {
          partial = true;
        } else {
          ItemStack stack = slot.m_7993_().m_41777_();
          int type = Classifier.type(stack, RuleSync.get(p, d));
          List<Integer> pages =
              routes.computeIfAbsent(
                  type, t -> Intake.destinations(dir, used, current, t, sources.size()));
          List<Intake.Change> changes =
              Intake.plan(
                  dir,
                  pages,
                  type,
                  stack.m_41613_(),
                  (page, i, merge) -> {
                    if (Organize.lockedAt(d, page, i) || !PageFilter.allows(d, page, stack)) {
                      return 0;
                    } else {
                      Receive.Address keyx = new Receive.Address(page, i);
                      ItemStack at = pending.get(keyx);
                      if (at == null) {
                        at = cache.computeIfAbsent(keyx, k -> Storage.read(p, d, page, i));
                      }

                      if (at == null || at.m_41619_() == merge) {
                        return 0;
                      } else if (at.m_41619_()
                          && Storage.slot(d, page, i) < 0
                          && d.m_128469_("p" + page).m_128441_(i + "")) {
                        return 0;
                      } else {
                        return merge && !ItemStack.m_150942_(at, stack)
                            ? 0
                            : Storage.base(stack) - at.m_41613_();
                      }
                    }
                  });
          int moved = 0;

          for (Intake.Change change : changes) {
            Receive.Address key = new Receive.Address(change.page(), change.slot());
            ItemStack initial =
                before.computeIfAbsent(key, k -> Storage.read(p, d, k.page, k.cell).m_41777_());
            int old = pending.getOrDefault(key, initial).m_41613_();
            pending.put(key, stack.m_255036_(old + change.amount()));
            moved += change.amount();
          }

          if (moved < stack.m_41613_()) {
            partial = true;
          }

          if (moved > 0) {
            debit.add(new Receive.Debit(slot, stack, moved));
            count += moved;
          }
        }
      }
    }

    if (count == 0) {
      return "没有可取物品或合适的背包空间";
    } else {
      for (Receive.Debit a : debit) {
        if (!ItemStack.m_41728_(a.slot.m_7993_(), a.before) || !BoxGrid.writable(a.slot, p)) {
          return "容器已变化，请重新取出";
        }
      }

      List<Slot> cells = debit.stream().map(Receive.Debit::slot).toList();
      List<ItemStack> remainder =
          debit.stream().map(ax -> ax.before.m_255036_(ax.before.m_41613_() - ax.moved)).toList();
      boolean debited = false;

      try {
        if (!BoxGrid.commit(cells, remainder)) {
          p.f_36096_.m_182423_();
          return "容器拒绝取出，已恢复原位";
        }

        debited = true;
        pending.forEach((k, v) -> Storage.write(p, d, k.page, k.cell, v));
      } catch (RuntimeException var26) {
        boolean restored = false;
        if (debited) {
          before.forEach((k, v) -> Storage.write(p, d, k.page, k.cell, v));

          try {
            restored = BoxGrid.commit(cells, debit.stream().map(Receive.Debit::before).toList());
          } catch (RuntimeException var25) {
            restored = false;
          }
        }

        p.f_36096_.m_182423_();
        return restored ? "无法取出，已恢复原位" : "容器恢复失败，请立即核对物品";
      }

      p.m_150109_().m_6596_();
      p.f_36096_.m_182423_();
      return "已取出 " + count + " 个物品" + (partial ? "，其余留在容器" : "");
    }
  }

  record Address(int page, int cell) {}

  record Debit(Slot slot, ItemStack before, int moved) {}
}
