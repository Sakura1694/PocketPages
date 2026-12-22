package dev.pages;

import static dev.pages.Categories.*;

import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.item.*;
import net.minecraftforge.event.TagsUpdatedEvent;

final class Classifier {
  record Match(int type, String reason) {}

  private record TagMatch(Match result, boolean explicit) {}

  private static final ConcurrentHashMap<Item, TagMatch> tags = new ConcurrentHashMap<>();

  static void reload(TagsUpdatedEvent event) {
    tags.clear();
  }

  private static TagMatch tags(ItemStack stack) {
    int explicit = 0, auto = 0;
    String source = "";
    try (var stream = stack.m_204131_()) {
      var iterator = stream.iterator();
      while (iterator.hasNext()) {
        String tag = iterator.next().f_203868_().toString();
        int id = explicitTag(tag);
        if (id > 0 && (explicit == 0 || id < explicit)) explicit = id;
        int common = commonTag(tag);
        if (common > 0
            && (auto == 0
                || priority(common) < priority(auto)
                || common == auto && tag.compareTo(source) < 0)) {
          auto = common;
          source = tag;
        }
      }
    }
    return explicit > 0
        ? new TagMatch(new Match(explicit, "数据包分类标签"), true)
        : new TagMatch(new Match(auto, source), false);
  }

  private static int priority(int group) {
    return switch (group) {
      case BOOK, WEAPON, ARMOR, CROP, REDSTONE, LOOT -> group;
      case FOOD -> 13;
      case TOOL -> 14;
      case MINERAL -> 15;
      case MATERIAL -> 16;
      default -> 17;
    };
  }

  static Match match(ItemStack stack, String key, boolean legacy) {
    try {
      Item item = stack.m_41720_();
      if (legacy) return new Match(legacyBase(stack, key, item), "保留的旧分类");
      TagMatch cached = tags.computeIfAbsent(item, k -> tags(stack));
      Match tag = cached.result();
      if (cached.explicit()) return tag;
      int vanilla = vanilla(key);
      if (vanilla != 0) return new Match(vanilla, "原版物品用途");
      if (tag.type() > 0) return tag;
      if (item instanceof SpawnEggItem) return new Match(MISC, "刷怪蛋");
      if (item instanceof EnchantedBookItem) return new Match(BOOK, "附魔书");
      if (item instanceof PotionItem || stack.m_41614_()) return new Match(FOOD, "食物或药水");
      if (item instanceof ArmorItem || item instanceof ShieldItem || item instanceof ElytraItem)
        return new Match(ARMOR, "防具");
      if (item instanceof SwordItem
          || item instanceof ProjectileWeaponItem
          || item instanceof TridentItem
          || item instanceof ArrowItem) return new Match(WEAPON, "战斗物品");
      if (item instanceof DiggerItem
          || item instanceof ShearsItem
          || item instanceof FishingRodItem) return new Match(TOOL, "工具");
      int hint = hint(key);
      if (hint > 0) return new Match(hint, "注册名");
      if (item instanceof BlockItem) return new Match(BLOCK, "方块物品");
      if (item instanceof Equipable) return new Match(ARMOR, "可穿戴物品");
      if (stack.m_41776_() > 0) return new Match(TOOL, "耐久物品");
    } catch (RuntimeException | LinkageError ignored) {
      return new Match(MISC, "无法读取物品属性");
    }
    return new Match(MISC, "未匹配其他用途");
  }

  private static int legacyBase(ItemStack stack, String key, Item item) {
    int tab = Categories.tab(key);
    if (tab > 0) return tab;
    if (item instanceof SpawnEggItem) return 10;
    if (item instanceof PotionItem || stack.m_41614_()) return 8;
    if (item instanceof BlockItem) return 1;
    if (item instanceof ArmorItem
        || item instanceof ShieldItem
        || item instanceof SwordItem
        || item instanceof ProjectileWeaponItem
        || item instanceof TridentItem
        || item instanceof ArrowItem) return 7;
    if (item instanceof DiggerItem || stack.m_41776_() > 0) return 6;
    return 9;
  }

  static Match explain(ItemStack stack, CategoryRules rules) {
    String key = PageFilter.keyOf(stack);
    if (rules.items().containsKey(key)) return new Match(rules.resolve(key, 0), "单件指定");
    String ns = CategoryRules.namespace(key);
    if (rules.mods().containsKey(ns)) return new Match(rules.resolve(key, 0), "模组 " + ns);
    var base = match(stack, key, rules.legacy());
    return new Match(rules.resolve(key, base.type()), base.reason());
  }

  static int type(ItemStack stack, CategoryRules rules) {
    return explain(stack, rules).type();
  }
}
