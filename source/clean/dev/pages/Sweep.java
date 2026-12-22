package dev.pages;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** One ordered batch of newly crossed cells. Never scroll the player's active window. */
final class Sweep {
  static String apply(
      ServerPlayer player, CompoundTag data, BoxGrid box, Operations.Request request) {
    int page = request.source();
    int[] ids = request.cells();
    if (request.menu() == 0) return HotbarTransfer.apply(player, data, request);
    boolean crafting = Workbench.matches(player.f_36096_);
    boolean machine = MachineSlots.matches(player.f_36096_);
    if (box == null && !crafting && !machine
        || !SelectionRules.valid(
            ids, request.checks().length, Rows.end(Storage.rows(data, page)), false))
      return "转移来源无效";
    if ((crafting || machine) && (ids[0] < 9 || ids[0] >= BoxGrid.BASE)) return "请从展开页转移";
    if (ids[0] >= BoxGrid.BASE) {
      List<Slot> sources = new ArrayList<>();
      for (int i = 0; i < ids.length; i++) {
        Slot slot = box.slot(ids[i]);
        if (slot != null
            && slot.m_6657_()
            && Pages.fingerprint(slot.m_7993_()) == request.checks()[i]) sources.add(slot);
      }
      return sources.isEmpty() ? "容器物品已变化" : Receive.take(player, data, sources);
    }
    List<Integer> sources = new ArrayList<>();
    List<ItemStack> remaining = new ArrayList<>();
    for (int i = 0; i < ids.length; i++) {
      int id = ids[i];
      if ((id < 9) != (ids[0] < 9)) return "转移来源无效";
      if (id < 9 ? !PlayerSlots.canTouch(player, id) : Organize.lockedAt(data, page, id)) continue;
      ItemStack stack = Storage.read(player, data, page, id);
      if (stack.m_41619_()
          || stack.m_41613_() > Storage.base(stack)
          || Pages.fingerprint(stack) != request.checks()[i]) continue;
      sources.add(id);
      remaining.add(stack.m_41777_());
    }
    if (sources.isEmpty()) return "物品已变化或格子已锁定";
    List<Slot> destinations = new ArrayList<>();
    List<ItemStack> plan = new ArrayList<>();
    for (Slot slot :
        machine
            ? MachineSlots.targets(player.f_36096_)
            : crafting ? Workbench.targets(player) : box.cells()) {
      if (machine && PlayerSlots.belongs(slot, player)) return "容器槽位已变化";
      if (!crafting && !machine && !BoxGrid.writable(slot, player)) continue;
      destinations.add(slot);
      plan.add(slot.m_6657_() ? slot.m_7993_().m_41777_() : null);
    }
    if (destinations.isEmpty()) return "没有可用目标格";
    int moved = 0;
    int primary = crafting ? 9 : destinations.size();
    for (ItemStack stack : remaining) {
      int count = stack.m_41613_();
      if (machine) {
        int target = MachineSlots.preferred(player.f_36096_, stack);
        if (target >= 0) fill(stack, destinations, plan, target, target + 1, true);
        else if (!(player.f_36096_ instanceof FurnaceRoute))
          fill(stack, destinations, plan, 0, primary, true);
      } else fill(stack, destinations, plan, 0, primary, crafting);
      if (crafting && !stack.m_41619_())
        fill(stack, destinations, plan, primary, plan.size(), true);
      moved += count - stack.m_41613_();
    }
    if (moved == 0) return "容器没有合适的空间";
    int n = destinations.size();
    plan.addAll(remaining);
    plan.replaceAll(stack -> stack == null || stack.m_41619_() ? ItemStack.f_41583_ : stack);
    // The destination and source are checked and rolled back as one transaction.
    try {
      boolean ok =
          VerifiedWrites.commit(
              plan,
              i ->
                  i < n
                      ? destinations.get(i).m_7993_()
                      : Storage.read(player, data, page, sources.get(i - n)),
              (i, value) -> {
                if (i < n) destinations.get(i).m_5852_(value);
                else Storage.write(player, data, page, sources.get(i - n), value);
              },
              ItemStack::m_41777_,
              ItemStack::m_41728_);
      if (ok && (crafting || machine)) Undo.clear(player);
      return ok ? "已存入 " + moved + " 个物品" : "容器拒绝写入，已恢复原位";
    } catch (IllegalStateException failed) {
      return "恢复失败，请立即核对物品";
    } finally {
      player.m_150109_().m_6596_();
      player.f_36096_.m_182423_();
    }
  }

  private static void fill(
      ItemStack stack,
      List<Slot> destinations,
      List<ItemStack> plan,
      int start,
      int end,
      boolean crafting) {
    for (boolean empty : new boolean[] {false, true}) {
      for (int j = start; j < end && !stack.m_41619_(); j++) {
        ItemStack at = plan.get(j);
        if (empty != (at == null) || !empty && !ItemStack.m_150942_(at, stack)) continue;
        Slot slot = destinations.get(j);
        if (crafting && (!slot.m_6659_() || !slot.m_5857_(stack))) continue;
        int before = empty ? 0 : at.m_41613_();
        int capacity = Math.min(Storage.base(stack), Math.min(slot.m_6641_(), slot.m_5866_(stack)));
        int amount = Math.min(stack.m_41613_(), capacity - before);
        if (amount <= 0) continue;
        ItemStack next = stack.m_255036_(before + amount);
        if (!crafting && !BoxGrid.accepts(slot, next)) continue;
        plan.set(j, next);
        stack.m_41764_(stack.m_41613_() - amount);
      }
    }
  }
}
