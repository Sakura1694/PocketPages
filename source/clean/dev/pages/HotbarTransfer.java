package dev.pages;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Inventory-screen quick moves use logical page cells and physical hotbar slots (0..8). */
final class HotbarTransfer {
  static String apply(ServerPlayer player, CompoundTag data, Operations.Request request) {
    int page = request.source(), end = Rows.end(Storage.rows(data, page));
    int[] ids = request.cells();
    if (player.f_36096_ != player.f_36095_
        || request.menu() != 0
        || page != data.m_128451_("active")
        || !SelectionRules.valid(ids, request.checks().length, end, false)
        || data.m_128471_("frozen" + page)) return "当前页已锁定或界面已变化";
    boolean fromBar = ids[0] < 9;
    for (int id : ids) if (id >= end || (id < 9) != fromBar) return "转移来源无效";
    if (fromBar) {
      int moved = 0;
      for (int i = 0; i < ids.length; i++) {
        int id = ids[i];
        ItemStack at = Storage.read(player, data, page, id);
        if (PlayerSlots.canTouch(player, id)
            && !at.m_41619_()
            && at.m_41613_() <= Storage.base(at)
            && Pages.fingerprint(at) == request.checks()[i])
          moved += BagIntake.fromBar(player, data, id, at);
      }
      if (moved == 0) return "没有可转移物品或可用空间";
      player.m_150109_().m_6596_();
      player.f_36096_.m_182423_();
      return "已移入背包 " + moved + " 个物品";
    }
    List<Integer> cells = new ArrayList<>();
    List<ItemStack> plan = new ArrayList<>();
    for (int i = 0; i < 9; i++) {
      if (!PlayerSlots.canTouch(player, i)) continue;
      ItemStack at = Storage.read(player, data, page, i);
      cells.add(i);
      plan.add(at.m_41777_());
    }
    int targetCount = plan.size();
    int moved = 0;
    for (int i = 0; i < ids.length; i++) {
      int id = ids[i];
      if (Organize.lockedAt(data, page, id)) continue;
      ItemStack item = Storage.read(player, data, page, id);
      if (item.m_41619_()
          || item.m_41613_() > Storage.base(item)
          || Pages.fingerprint(item) != request.checks()[i]) continue;
      int left = item.m_41613_();
      for (int pass = 0; pass < 2 && left > 0; pass++) {
        for (int j = 0; j < targetCount && left > 0; j++) {
          ItemStack at = plan.get(j);
          if (at.m_41619_() != (pass == 1) || pass == 0 && !ItemStack.m_150942_(item, at)) continue;
          int put = Math.min(left, Storage.base(item) - at.m_41613_());
          if (put <= 0) continue;
          plan.set(j, item.m_255036_(at.m_41613_() + put));
          left -= put;
        }
      }
      if (left < item.m_41613_()) {
        moved += item.m_41613_() - left;
        cells.add(id);
        plan.add(left == 0 ? ItemStack.f_41583_ : item.m_255036_(left));
      }
    }
    if (moved == 0) return "没有可转移物品或可用空间";
    try {
      boolean ok =
          VerifiedWrites.commit(
              plan,
              i -> Storage.read(player, data, page, cells.get(i)),
              (i, value) -> Storage.write(player, data, page, cells.get(i), value),
              ItemStack::m_41777_,
              ItemStack::m_41728_);
      return ok ? "已移入快捷栏 " + moved + " 个物品" : "转移失败，已恢复原位";
    } catch (IllegalStateException failed) {
      return "恢复失败，请立即核对物品";
    } finally {
      player.m_150109_().m_6596_();
      player.f_36096_.m_182423_();
    }
  }
}
