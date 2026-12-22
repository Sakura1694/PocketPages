package dev.pages;

import static dev.pages.Categories.*;
import static dev.pages.PageDraft.bit;

import java.util.*;
import net.minecraft.nbt.CompoundTag;

/** Translate 2.0.3 tabs once, without touching any inventory, slot or page size. */
final class CategoryUpgrade {
  static final List<String> TABS =
      List.of(
          "通用", "建筑方块", "染色方块", "自然方块", "功能方块", "红石方块", "工具与实用物品", "战斗用品", "食物与饮品", "原材料", "刷怪蛋");

  static void migrate(CompoundTag data) {
    if (!data.m_128425_(CategoryRules.KEY, 10)
        || data.m_128469_(CategoryRules.KEY).m_128451_("schema") >= 2) return;
    CategoryRules old = CategoryRules.load(data);
    CategoryRules next = CategoryRules.DEFAULT;
    // Keep edited tab semantics when the old configuration cannot be represented losslessly.
    for (int i = 1; i < TABS.size(); i++)
      if (!TABS.get(i).equals(old.names().get(i))) {
        old.store(data);
        return;
      }
    int[] dest = new int[LIMIT + 1];
    int[] primary = {0, BLOCK, BLOCK, BLOCK, BLOCK, REDSTONE, TOOL, WEAPON, FOOD, MATERIAL, MISC};
    System.arraycopy(primary, 0, dest, 0, primary.length);
    for (int id = 13; id <= LIMIT; id++)
      if (old.names().containsKey(id)) {
        dest[id] = id;
        next = next.rename(id, old.name(id));
      }
    for (int id = 11; id <= 12; id++)
      if (old.names().containsKey(id)) {
        int free = next.free();
        if (free < 0) {
          old.store(data);
          return;
        }
        dest[id] = free;
        next = next.rename(free, old.name(id));
      }
    if (!next.error().isEmpty()) {
      old.store(data);
      return;
    }
    var overrides = new HashMap<String, Integer>();
    old.items().forEach((key, id) -> overrides.put(key, id >= 0 && id <= LIMIT ? dest[id] : 0));
    next = new CategoryRules(next.names(), overrides, Map.of(), false);
    int[] masks = new int[dest.length];
    for (int i = 1; i < masks.length; i++) masks[i] = bit(dest[i]);
    masks[3] |= bit(CROP) | bit(MINERAL);
    masks[7] |= bit(ARMOR);
    masks[8] |= bit(CROP);
    masks[9] |= bit(MINERAL) | bit(BOOK) | bit(LOOT) | bit(CROP);
    var layout = data.m_128437_("layout", 10);
    for (int i = 0; i < layout.size(); i++) {
      CompoundTag page = layout.m_128728_(i);
      int oldMask = page.m_128451_("groups"), updated = 0;
      for (int id = 1; id <= LIMIT; id++) if (PageDraft.matches(oldMask, id)) updated |= masks[id];
      page.m_128405_("groups", updated);
    }
    next.store(data);
  }
}
