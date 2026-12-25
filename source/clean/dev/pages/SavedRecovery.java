package dev.pages;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Keep unknown stacks outside sortable slots. Retry only at login, never during API queries. */
final class SavedRecovery {
  static final String KEY = "unreadableStacks";

  record Result(CompoundTag data, int pending, int restored) {}

  static ItemStack decode(CompoundTag raw) {
    try {
      return ItemStack.m_41712_(raw.m_6426_());
    } catch (RuntimeException ex) {
      return ItemStack.f_41583_;
    }
  }

  static void preserve(CompoundTag d, int page, String slot, CompoundTag raw) {
    if (d.m_128441_(KEY) && !d.m_128425_(KEY, 10))
      throw new IllegalStateException("Invalid recovery data");
    CompoundTag vault = d.m_128469_(KEY);
    String key = page + "/" + slot;
    if (vault.m_128441_(key)) key += "/" + UUID.randomUUID();
    vault.m_128365_(key, raw.m_6426_());
    d.m_128365_(KEY, vault);
  }

  static Result prepare(CompoundTag original) {
    CompoundTag d = original;
    int restored = 0;
    if (original.m_128425_(KEY, 10)) {
      d = original.m_6426_();
      var vault = d.m_128469_(KEY);
      var pages = new ArrayList<CompoundTag>();
      int width = Rows.MAX * Rows.WIDTH;
      for (String key : new TreeSet<>(vault.m_128431_())) {
        if (restored == LegacyMigration.MAX_STACKS) break;
        var raw = vault.m_128469_(key);
        var stack = decode(raw);
        if (stack.m_41619_() || stack.m_41613_() > Storage.base(stack)) continue;
        if (restored % width == 0) pages.add(new CompoundTag());
        pages.get(pages.size() - 1).m_128365_(Integer.toString(9 + restored % width), raw);
        vault.m_128473_(key);
        restored++;
      }
      if (vault.m_128456_()) d.m_128473_(KEY);
      LegacyMigration.append(d, pages, "异常物品恢复", true);
    }
    for (int page : Layout.used(original)) {
      if (page < 0 || page >= Storage.size(original)) continue;
      String name = "p" + page;
      var saved = original.m_128469_(name);
      if (saved.m_128456_()) continue;
      int end = Rows.end(Storage.rows(original, page));
      for (String key : saved.m_128431_()) {
        int slot;
        try {
          slot = Integer.parseInt(key);
        } catch (NumberFormatException ex) {
          continue;
        }
        if (slot < 9
            || slot >= end
            || !key.equals(Integer.toString(slot))
            || !saved.m_128425_(key, 10)) continue;
        var raw = saved.m_128469_(key);
        if (!decode(raw).m_41619_()) continue;
        if (d == original) d = original.m_6426_();
        preserve(d, page, key, raw);
        d.m_128469_(name).m_128473_(key);
      }
      if (d.m_128469_(name).m_128456_()) d.m_128473_(name);
    }
    return new Result(d, d.m_128469_(KEY).m_128431_().size(), restored);
  }
}
