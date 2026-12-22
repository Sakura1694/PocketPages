package dev.pages;

import static dev.pages.Regression.check;

import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;

class CategoryCheck {
  static void run() {
    var base = CategoryRules.DEFAULT;
    check(base.names().size() == 12 && base.free() == 13 && base.error().isEmpty());
    String[] samples = {
      "stone",
      "stick",
      "apple",
      "diamond_sword",
      "diamond_chestplate",
      "diamond_pickaxe",
      "enchanted_book",
      "repeater",
      "iron_ingot",
      "zombie_spawn_egg",
      "wheat",
      "bone"
    };
    for (int i = 0; i < samples.length; i++) {
      int type = Categories.vanilla("minecraft:" + samples[i]);
      if (type != i + 1) throw new AssertionError(samples[i] + " → " + type);
    }
    check(Categories.vanilla("example:stone") == 0);
    check(
        Categories.explicitTag("pocketpages:category/ammo") == 4
            && Categories.explicitTag("pocketpages:category/backpacks") == 6);
    check(Categories.explicitTag("pocketpages:category/minerals") == 9);
    check(!base.rename(13, "材料").error().isEmpty());
    check(!base.rename(13, " ").error().isEmpty());
    var rules =
        base.rename(13, "建筑用料")
            .rename(13, "建筑仓库")
            .rename(30, "稀有矿石")
            .assign("minecraft:stone", 13)
            .assign("example:blue", 30)
            .assign("minecraft:apple", 0)
            .assignMod("mymod", 13);
    check(rules.error().isEmpty() && rules.resolve("minecraft:stone", 1) == 13);
    check(rules.resolve("minecraft:apple", 3) == 0 && base.resolve("minecraft:apple", 3) == 3);
    check(rules.assign("minecraft:stone", -1).resolve("minecraft:stone", 1) == 1);
    check(rules.delete(13).resolve("minecraft:stone", 1) == 1);
    check(rules.delete(1).resolve("minecraft:granite", 1) == 0);
    check(rules.resolve("example:blue", 9) == 30 && rules.resolve("example:green", 9) == 9);
    check(
        Categories.vanilla("minecraft:diamond_ore") == 9
            && Categories.vanilla("minecraft:diamond") == 9);
    check(
        Categories.vanilla("minecraft:red_wool") == 1
            && Categories.vanilla("minecraft:chest") == 1);
    check(
        Categories.vanilla("minecraft:potion") == 3
            && Categories.vanilla("minecraft:rotten_flesh") == 12);
    check(
        Categories.commonTag("forge:ingots/tin") == 9 && Categories.commonTag("c:gems/ruby") == 9);
    check(
        Categories.commonTag("forge:tools/swords") == 4
            && Categories.commonTag("curios:ring") == 5);
    check(
        Categories.commonTag("forge:seeds/corn") == 11
            && Categories.commonTag("c:foods/bread") == 3);
    check(Categories.hint("storage:gold_backpack") == 6 && Categories.hint("tech:zinc_ingot") == 9);
    check(
        Categories.explicitTag("pocketpages:category/loot") == 12
            && Categories.explicitTag("other:category/loot") == 0);
    check(
        rules.resolve("mymod:new_item", 1) == 13 && rules.resolve("mymod_extra:new_item", 1) == 1);
    check(!rules.assignMod("invalid:mod", 13).error().isEmpty());
    check(!rules.assignMod("valid", 29).error().isEmpty());
    var specific = rules.assign("mymod:ore", 9).assign("mymod:skip", 0);
    check(specific.resolve("mymod:ore", 9) == 9 && specific.resolve("mymod:skip", 1) == 0);
    check(specific.assign("mymod:ore", -1).resolve("mymod:ore", 9) == 13);
    check(
        specific.delete(13).mods().isEmpty()
            && specific.assignMod("mymod", -1).resolve("mymod:new_item", 1) == 1);
    check(specific.assignMod("mymod", 1).resolve("mymod:ore", 9) == 9);
    System.out.println(
        "PASS namespaces, future items, overrides, deletion, Forge/common tags, datapack tags and"
            + " mod paths");
    CompoundTag data = new CompoundTag();
    rules.store(data);
    check(CategoryRules.load(data.m_6426_()).equals(rules));
    check(CategoryRules.load(new CompoundTag()).equals(base));
    Directory dir = new Directory(7);
    dir.assign(1, 3, new PageDraft.Entry("自定义", PageDraft.bit(30) | PageDraft.bit(13), 20));
    check(PageNetwork.fitsSettings(dir, rules));
    Directory large = new Directory(2048);
    for (int i = 0; i < 2048; i++) large.assign(i, i + 1, new PageDraft.Entry("不同的背包名称" + i, 0, 3));
    check(!PageNetwork.fitsSettings(large, rules));
    var buf = new FriendlyByteBuf(Unpooled.buffer());
    PageNetwork.encodePages(buf, dir);
    rules.encode(buf);
    check(
        PageNetwork.decodePages(buf).equals(dir)
            && CategoryRules.decode(buf).equals(rules)
            && buf.readableBytes() == 0);
    buf.release();
    PageDraft draft = new PageDraft(dir, 1);
    draft.retainGroups(rules.delete(13).mask());
    check(draft.at(2).groups() == PageDraft.bit(30));
    check(Intake.destinations(dir, new TreeSet<>(Set.of(0, 1)), 0, 30, 1).get(0) == 1);
    int[] placed = {-1};
    check(
        Route.move(
                dir,
                0,
                13,
                page -> {
                  placed[0] = page;
                  return true;
                })
            && placed[0] == 1);
    CompoundTag old = new CompoundTag(), first = new CompoundTag();
    old.m_128405_("pages", 5);
    first.m_128405_("start", 0);
    first.m_128405_("rows", 10);
    first.m_128405_("groups", PageDraft.bit(5) | PageDraft.bit(12));
    first.m_128359_("name", "保留旧页");
    ListTag layout = new ListTag();
    layout.add(first);
    old.m_128365_("layout", layout);
    var copy = old.m_6426_();
    var upgraded = Layout.directory(old);
    check(upgraded.get(0).groups() == (PageDraft.bit(5) | PageDraft.bit(9)) && old.equals(copy));
    Layout.store(old, upgraded);
    rules.store(old);
    check(Layout.directory(old).equals(upgraded) && Storage.rows(old, 0) == 10);
    migration203();
    System.out.println(
        "PASS gameplay categories, custom names, overrides, reset/delete, per-player NBT, network,"
            + " routing, slot 30, legacy page preferences");
  }

  static void migration203() {
    for (int count = 0; count <= 20; count++) {
      var data = new CompoundTag();
      var names = new TreeMap<Integer, String>();
      for (int i = 1; i <= 10; i++) names.put(i, CategoryUpgrade.TABS.get(i));
      for (int i = 1; i <= count; i++) names.put(10 + i, "自设" + i);
      Map<String, Integer> items = new HashMap<>();
      items.put("example:foo", 0);
      int groups = PageDraft.bit(7);
      for (int i = 1; i <= count; i++) {
        items.put("example:item" + i, 10 + i);
        groups |= PageDraft.bit(10 + i);
      }
      var rules = new CategoryRules(names, items, Map.of(), true);
      rules.store(data);
      data.m_128469_(CategoryRules.KEY).m_128473_("schema");
      var dir = new Directory(5);
      dir.assign(0, 2, new PageDraft.Entry("存档", groups, 16));
      Layout.store(data, dir);
      data.m_128359_("p0", "unmodified");
      var renamed = data.m_6426_();
      renamed.m_128469_(CategoryRules.KEY).m_128359_("2", "自选");
      CategoryUpgrade.migrate(renamed);
      check(
          CategoryRules.load(renamed).legacy() && CategoryRules.load(renamed).name(2).equals("自选"));
      if (count > 0) {
        var duplicate = data.m_6426_();
        duplicate.m_128469_(CategoryRules.KEY).m_128359_("11", "矿物");
        CategoryUpgrade.migrate(duplicate);
        check(
            CategoryRules.load(duplicate).legacy()
                && CategoryRules.load(duplicate).name(11).equals("矿物"));
      }
      CategoryUpgrade.migrate(data);
      var current = CategoryRules.load(data);
      int mask = Layout.directory(data).get(0).groups();
      check(current.legacy() == (count > 18));
      check(current.resolve("example:foo", 1) == 0 && current.error().isEmpty());
      if (!current.legacy()) check((mask & 24) == 24);
      for (int i = 1; i <= count; i++) {
        int id = current.resolve("example:item" + i, 0);
        check(PageDraft.matches(mask, id) && current.name(id).equals("自设" + i));
      }
      check(data.m_128461_("p0").equals("unmodified"));
      CompoundTag copy = data.m_6426_();
      CategoryUpgrade.migrate(data);
      check(data.equals(copy));
    }
    System.out.println(
        "PASS 2.0.3 upgrades with 0-20 custom categories, renamed defaults, page masks, explicit"
            + " exclusions, idempotence");
  }
}
