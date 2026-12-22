package dev.pages;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Plans one incoming stack without moving the active three-row window. */
final class BagIntake {
  private static final int CURSOR = -1;

  private record Cell(int page, int index) {}

  private final List<Cell> cells = new ArrayList<>();
  private final List<ItemStack> values = new ArrayList<>();
  private final Set<Integer> visited = new HashSet<>();
  private final ServerPlayer owner;
  private final CompoundTag data;
  private final ItemStack item;
  private final int active, cap;
  private int left;

  private BagIntake(ServerPlayer p, CompoundTag d, ItemStack stack) {
    owner = p;
    data = d;
    active = d.m_128451_("active");
    item = stack;
    cap = Storage.base(stack);
    left = stack.m_41613_();
  }

  static boolean receive(
      ServerPlayer p,
      CompoundTag d,
      ItemStack stack,
      boolean ground,
      boolean auto,
      boolean partial) {
    if (stack.m_41619_() || stack.m_41613_() > 64) return false;
    BagIntake plan = new BagIntake(p, d, stack);
    if (ground) plan.fill(plan.active, 0, 9, false);
    if (plan.left > 0 && auto) plan.priorities(!ground);
    if (plan.left > 0) plan.page(plan.active, !ground);
    for (int page = 0; plan.left > 0 && page < Storage.size(d); page++) plan.page(page, !ground);
    return plan.commit(partial);
  }

  // Manual deposits never spill into the hotbar or another page, even with auto-pickup on.
  static int fromCursor(ServerPlayer p, CompoundTag d) {
    ItemStack held = p.f_36096_.m_142621_();
    if (held.m_41619_() || held.m_41613_() > Storage.base(held)) return 0;
    BagIntake plan = new BagIntake(p, d, held);
    plan.page(plan.active, false);
    return plan.commitSource(CURSOR);
  }

  // A hotbar sweep explicitly targets the bag. The source is committed together with the pages.
  static int fromBar(ServerPlayer p, CompoundTag d, int slot, ItemStack source) {
    BagIntake plan = new BagIntake(p, d, source);
    plan.page(plan.active, false);
    for (int page = 0; plan.left > 0 && page < Storage.size(d); page++) plan.page(page, false);
    return plan.commitSource(slot);
  }

  private int commitSource(int slot) {
    int moved = item.m_41613_() - left;
    if (moved == 0) return 0;
    cells.add(new Cell(active, slot));
    values.add(left == 0 ? ItemStack.f_41583_ : item.m_255036_(left));
    return write() ? moved : 0;
  }

  private void priorities(boolean hidden) {
    var used = Layout.used(data);
    if (PageFilter.hasAny(data)) {
      for (int page : used) {
        if (left == 0) return;
        if (page >= 0 && page < Storage.size(data) && PageFilter.matchesExplicit(data, page, item))
          page(page, hidden);
      }
    }
    if (left == 0) return;
    var dir = Layout.directory(data);
    if (dir.runs.values().stream().noneMatch(entry -> entry.groups() != 0)) return;
    int type = Classifier.type(item, RuleSync.get(owner, data));
    for (int page : Intake.destinations(dir, used, active, type, (left + cap - 1) / cap)) {
      if (left == 0) return;
      if (Intake.rank(dir.get(page).groups(), type) > 1) page(page, hidden);
    }
  }

  private void page(int page, boolean hidden) {
    if (!visited.add(page)
        || data.m_128471_("frozen" + page)
        || !PageFilter.allows(data, page, item)) return;
    fill(page, 9, Rows.end(Storage.rows(data, page)), hidden);
  }

  private void fill(int page, int begin, int end, boolean hidden) {
    for (int pass = 0; pass < 2 && left > 0; pass++) {
      for (int index = begin; index < end && left > 0; index++) {
        int physical = Storage.slot(data, page, index);
        if (physical >= 0 && (hidden || !PlayerSlots.canTouch(owner, physical))) continue;
        if (index >= 9 && Organize.lockedAt(data, page, index)) continue;
        ItemStack at = Storage.read(owner, data, page, index);
        if (at == null || at.m_41619_() != (pass == 1)) continue;
        if (pass == 0 && !ItemStack.m_150942_(at, item)) continue;
        if (pass == 1
            && physical < 0
            && data.m_128469_("p" + page).m_128441_(Integer.toString(index))) continue;
        int amount = Math.min(left, cap - at.m_41613_());
        if (amount <= 0) continue;
        ItemStack after = (pass == 0 ? at : item).m_255036_(at.m_41613_() + amount);
        if (physical >= 0) after.m_41754_(5);
        cells.add(new Cell(page, index));
        values.add(after);
        left -= amount;
      }
    }
  }

  private boolean commit(boolean partial) {
    if (cells.isEmpty() || !partial && left > 0 || !write()) return false;
    item.m_41764_(left);
    return true;
  }

  private boolean write() {
    return VerifiedWrites.commit(
        values,
        i -> {
          var c = cells.get(i);
          return c.index == CURSOR
              ? owner.f_36096_.m_142621_()
              : Storage.read(owner, data, c.page, c.index);
        },
        (i, value) -> {
          var c = cells.get(i);
          if (c.index == CURSOR) owner.f_36096_.m_142503_(value);
          else Storage.write(owner, data, c.page, c.index, value);
        },
        ItemStack::m_41777_,
        ItemStack::m_41728_);
  }
}
