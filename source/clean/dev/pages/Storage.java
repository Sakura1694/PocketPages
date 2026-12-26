package dev.pages;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

final class Storage {
  static int size(CompoundTag d) {
    int saved = d.m_128451_("pages");
    return saved > 0 ? saved : 5;
  }

  static int rows(CompoundTag d, int page) {
    return Rows.count(
        d.m_128441_("layout")
            ? Layout.range(d, page).m_128451_("rows")
            : d.m_128451_("rows" + page));
  }

  static int first(CompoundTag d, int page) {
    return Rows.clamp(d.m_128451_("first" + page), rows(d, page));
  }

  static int slot(CompoundTag d, int page, int i) {
    if (i < 9) {
      return i;
    } else {
      return page == d.m_128451_("active") ? Rows.physical(i, first(d, page)) : -1;
    }
  }

  static int base(ItemStack s) {
    return Math.max(1, Math.min(64, s.m_41741_()));
  }

  // A lookup never rewrites player data. Only explicit writes and the login migration may do that.
  static ItemStack read(ServerPlayer p, CompoundTag d, int page, int i) {
    int physical = slot(d, page, i);
    if (physical >= 0) {
      return p.m_150109_().m_8020_(physical);
    } else {
      CompoundTag saved = d.m_128469_("p" + page);
      return saved.m_128441_(i + "")
          ? SavedRecovery.decode(saved.m_128469_(i + ""))
          : ItemStack.f_41583_;
    }
  }

  static void write(ServerPlayer p, CompoundTag d, int page, int i, ItemStack logical) {
    if (logical.m_41613_() > base(logical)) {
      throw new IllegalArgumentException("Stack exceeds slot capacity");
    }
    ManualMoves.beforeWrite(p, d, page, i);
    HiddenInventory.changed(p);
    String key = Integer.toString(i);
    ItemStack front = logical.m_41777_();
    int physical = slot(d, page, i);
    if (physical >= 0) {
      p.m_150109_().m_6836_(physical, front);
    } else {
      CompoundTag saved = d.m_128469_("p" + page);
      if (saved.m_128441_(key) && SavedRecovery.decode(saved.m_128469_(key)).m_41619_()) {
        SavedRecovery.preserve(d, page, key, saved.m_128423_(key));
      }
      if (front.m_41619_()) {
        saved.m_128473_(key);
      } else {
        saved.m_128365_(key, front.m_41739_(new CompoundTag()));
      }

      if (saved.m_128456_()) {
        d.m_128473_("p" + page);
      } else {
        d.m_128365_("p" + page, saved);
      }
    }
  }

  static boolean occupied(ServerPlayer p, CompoundTag d, int page) {
    if (d.m_128469_("p" + page).m_128456_()) {
      if (page == d.m_128451_("active")) {
        for (int i = 9; i < 36; i++) {
          if (!p.m_150109_().m_8020_(i).m_41619_()) {
            return true;
          }
        }
      }

      return false;
    } else {
      return true;
    }
  }

  static int occupiedTail(ServerPlayer p, CompoundTag d, int page, int keep) {
    CompoundTag saved = d.m_128469_("p" + page);

    for (int i = Rows.end(keep); i < Rows.end(rows(d, page)); i++) {
      int physical = slot(d, page, i);
      if (saved.m_128441_(i + "") || physical >= 0 && !p.m_150109_().m_8020_(physical).m_41619_()) {
        return (i - 9) / 9 + 1;
      }
    }

    return 0;
  }

  static boolean insert(
      ServerPlayer p, CompoundTag d, int page, ItemStack incoming, boolean allowEmpty) {
    if (!PageFilter.allows(d, page, incoming)) {
      return false;
    } else {
      int end = Rows.end(rows(d, page));
      int[] amounts =
          Transfer.plan(
              end,
              incoming.m_41613_(),
              base(incoming),
              allowEmpty,
              ix -> {
                if (Organize.lockedAt(d, page, ix)) {
                  return -1;
                } else {
                  ItemStack s = read(p, d, page, ix);
                  if (s == null) {
                    return -1;
                  } else if (!s.m_41619_()) {
                    return ItemStack.m_150942_(s, incoming) ? s.m_41613_() : -1;
                  } else {
                    return slot(d, page, ix) < 0 && d.m_128469_("p" + page).m_128441_(ix + "")
                        ? -1
                        : 0;
                  }
                }
              });
      if (amounts == null) {
        return false;
      } else {
        for (int i = 9; i < end; i++) {
          if (amounts[i] > 0) {
            write(p, d, page, i, incoming.m_255036_(amounts[i]));
          }
        }

        return true;
      }
    }
  }

  static String transfer(ServerPlayer p, Pages.Move a) {
    AbstractContainerMenu menu = p.f_36096_;
    if (!p.m_6084_() || p.m_5833_() || !Pages.canNavigate(p, a.container())) return "界面已变化，请重新打开";
    CompoundTag d = PageInventory.state(p);
    String error;
    try (ManualMoves watch = a.slot() == -1 ? ManualMoves.start(p, d) : null) {
      error =
          move(
              p,
              d,
              a,
              stack -> {
                if (a.slot() != -1) PageBindings.offer(p, d, a.dest(), java.util.List.of(stack));
              });
    }
    if (!error.isEmpty()) return error;
    p.m_150109_().m_6596_();
    menu.m_182423_();
    String status = "已移至第 " + (a.dest() + 1) + " 页";
    if (a.slot() == -1 && a.source() == a.dest()) {
      int left = menu.m_142621_().m_41613_();
      status = left == 0 ? "已存入本页" : "本页空间不足，手中剩余 " + left + " 个";
    }
    Organize.sync(p, d, status);

    return "";
  }

  static String move(
      ServerPlayer p,
      CompoundTag d,
      Pages.Move a,
      java.util.function.Consumer<ItemStack> onCrossPage) {
    AbstractContainerMenu menu = p.f_36096_;
    int page = d.m_128451_("active");
    int offset = first(d, page);
    boolean cursor = a.slot() == -1;
    if (!Transfer.valid(size(d), page, offset, a.source(), a.first(), a.dest(), a.slot())
        || !cursor && !menu.m_142621_().m_41619_()) return "页码或物品已变化，请重试";
    if (d.m_128471_("frozen" + a.dest())) return "目标页已锁定";

    int cell = Rows.logical(a.slot(), offset);
    ItemStack stack = cursor ? menu.m_142621_() : read(p, d, page, cell);
    if (stack.m_41619_() || Pages.fingerprint(stack) != a.check()) return "物品已变化，请重试";
    if (!cursor && Organize.lockedAt(d, page, cell)) return "请先解锁来源页或格子";
    if (stack.m_41613_() > base(stack)) return "请先拆分超过单格上限的物品";
    if (!PageFilter.allows(d, a.dest(), stack)) {
      PageFilter.promptAdd(p, a.dest(), stack);
      return "目标页已限定物品白名单，无法放入";
    }
    if (cursor && page == a.dest()) {
      return BagIntake.fromCursor(p, d) > 0 ? "" : "本页没有可用空间，物品仍在手中";
    }
    if (!insert(p, d, a.dest(), stack, true)) return "目标页可用空间不足，未移动";
    if (cursor) menu.m_142503_(ItemStack.f_41583_);
    else write(p, d, page, cell, ItemStack.f_41583_);
    onCrossPage.accept(stack);
    return "";
  }
}
