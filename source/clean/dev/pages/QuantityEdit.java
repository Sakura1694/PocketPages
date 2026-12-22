package dev.pages;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Replace one stack's total. The plan never constructs an oversized stack or writes a partial edit.
 */
final class QuantityEdit {
  static final String FULL = "可用空间不足，数量未修改";
  static final String LOCKED = "来源已锁定或不允许修改";
  static final String HEAVY = "本次数据量过大，请分批修改";

  private record Cell(int page, int index, Slot slot) {}

  private final ServerPlayer player;
  private final CompoundTag data;
  private final ItemStack template;
  private final int cap;
  private final List<Cell> targets = new ArrayList<>();
  private final List<ItemStack> values = new ArrayList<>();
  private long left;
  private long memory;
  private long bytes;

  private QuantityEdit(ServerPlayer player, CompoundTag data, ItemStack original, long total) {
    this.player = player;
    this.data = data;
    this.template = original;
    this.left = total;
    cap = Storage.base(original);
  }

  static String apply(
      ServerPlayer p, CompoundTag data, int id, ItemStack original, long total, BoxGrid grid) {
    if (total <= 0 || original.m_41619_()) return "请输入正整数";
    var edit = new QuantityEdit(p, data, original, total);
    try {
      String issue = edit.plan(id, grid);
      if (!issue.isEmpty()) return issue;
      if (edit.left != 0) return FULL;
      return VerifiedWrites.commit(
              edit.values,
              i -> edit.read(edit.targets.get(i)),
              (i, value) -> edit.write(edit.targets.get(i), value),
              ItemStack::m_41777_,
              ItemStack::m_41728_)
          ? ""
          : "写入被拒绝，已恢复原位";
    } catch (IllegalStateException failed) {
      return "无法确认写入，请核对物品";
    }
  }

  private ItemStack read(Cell c) {
    return c.slot != null ? c.slot.m_7993_() : Storage.read(player, data, c.page, c.index);
  }

  private void write(Cell c, ItemStack value) {
    if (c.slot != null) c.slot.m_5852_(value);
    else Storage.write(player, data, c.page, c.index, value);
  }

  private int limit(Slot slot) {
    return slot == null ? cap : Math.min(cap, Math.min(slot.m_6641_(), slot.m_5866_(template)));
  }

  private void add(Cell dest, ItemStack stack, int amount) {
    targets.add(dest);
    values.add(stack);
    left -= amount;
  }

  private String plan(int id, BoxGrid grid) {
    int active = data.m_128451_("active");
    boolean box = id >= BoxGrid.BASE;
    boolean gear = id >= 36 && id <= 40;
    Cell origin;
    if (box) {
      Slot slot = grid == null ? null : grid.slot(id);
      if (slot == null || !BoxGrid.writable(slot, player)) return LOCKED;
      origin = new Cell(-1, -1, slot);
    } else if (gear) {
      Slot slot = player.f_36095_.m_38853_(id == 40 ? 45 : 44 - id);
      if (slot.getSlotIndex() != id || !slot.m_8010_(player)) return LOCKED;
      origin = new Cell(-1, -1, slot);
    } else {
      int logical =
          id >= 73 ? id - 64 : id < 9 ? id : Rows.logical(id, Storage.first(data, active));
      if (logical < 0 || logical >= Rows.end(Storage.rows(data, active))) return LOCKED;
      if (logical >= 9 && Organize.lockedAt(data, active, logical)) return LOCKED;
      int visible = Storage.slot(data, active, logical);
      if (visible >= 0 && !PlayerSlots.canTouch(player, visible)) return LOCKED;
      origin = new Cell(active, logical, null);
    }
    if (!ItemStack.m_41728_(template, read(origin))) return "物品已改变，请重新打开";
    int front = (int) Math.min(left, limit(origin.slot));
    if (front <= 0) return LOCKED;
    ItemStack main = template.m_255036_(front);
    if (box && !BoxGrid.accepts(origin.slot, main) || gear && !origin.slot.m_5857_(main))
      return LOCKED;
    add(origin, main, front);
    if (left == 0) return "";

    // Bound work by the actual inventory and available heap, even for sparse billion-page saves.
    long slots = box ? grid.cells().size() - 1L : 9L * Rows.MAX * Storage.size(data);
    if (left > slots * cap) return FULL;
    Runtime runtime = Runtime.getRuntime();
    memory = (runtime.maxMemory() - runtime.totalMemory() + runtime.freeMemory()) / 8;
    bytes = 512L + Math.max(0, template.m_41739_(new CompoundTag()).m_263179_());
    if ((left + cap - 1) / cap > memory / bytes) return HEAVY;
    if (box) {
      for (int pass = 0; pass < 2 && left > 0; pass++) {
        for (Slot slot : grid.cells()) {
          if (left == 0) break;
          if (slot == origin.slot || !BoxGrid.writable(slot, player)) continue;
          offer(new Cell(-1, -1, slot), pass == 0);
          if (memory < 0) return HEAVY;
        }
      }
    } else {
      // Keep spare hotbar and equipment slots untouched. Visit the current page first.
      for (int n = 0; n < Storage.size(data) && left > 0; n++) {
        int page = n == 0 ? active : n <= active ? n - 1 : n;
        if (data.m_128471_("frozen" + page) || !PageFilter.allows(data, page, template)) continue;
        int end = Rows.end(Storage.rows(data, page));
        for (int pass = 0; pass < 2 && left > 0; pass++) {
          for (int i = 9; i < end && left > 0; i++) {
            if (page == origin.page && i == origin.index || Organize.lockedAt(data, page, i))
              continue;
            int physical = Storage.slot(data, page, i);
            if (physical >= 0 && !PlayerSlots.canTouch(player, physical)) continue;
            offer(new Cell(page, i, null), pass == 0);
            if (memory < 0) return HEAVY;
          }
        }
      }
    }
    return left == 0 ? "" : FULL;
  }

  private void offer(Cell dest, boolean merge) {
    ItemStack at = read(dest);
    if (at == null || at.m_41619_() == merge) return;
    if (merge && !ItemStack.m_150942_(at, template)) return;
    if (!merge
        && dest.slot == null
        && Storage.slot(data, dest.page, dest.index) < 0
        && data.m_128469_("p" + dest.page).m_128441_("" + dest.index)) return;
    int amount = (int) Math.min(left, limit(dest.slot) - at.m_41613_());
    if (amount <= 0) return;
    ItemStack target = (merge ? at : template).m_255036_(at.m_41613_() + amount);
    if (dest.slot != null && !BoxGrid.accepts(dest.slot, target)) return;
    memory -= bytes;
    add(dest, target, amount);
  }
}
