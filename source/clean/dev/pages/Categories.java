package dev.pages;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Categories {
  static final List<String> BASE =
      List.of("通用", "方块", "材料", "食物药水", "武器", "护甲", "工具", "附魔书", "红石", "矿物", "杂项", "农作物", "战利品");
  static final int LIMIT = 30;
  static final int BLOCK = 1,
      MATERIAL = 2,
      FOOD = 3,
      WEAPON = 4,
      ARMOR = 5,
      TOOL = 6,
      BOOK = 7,
      REDSTONE = 8,
      MINERAL = 9,
      MISC = 10,
      CROP = 11,
      LOOT = 12;
  private static final List<String> KEYS =
      List.of(
          "",
          "blocks",
          "materials",
          "food",
          "weapons",
          "armor",
          "tools",
          "enchanted_books",
          "redstone",
          "minerals",
          "misc",
          "crops",
          "loot");
  private static final Map<String, Integer> tabs = readTabs();
  private static final Set<String> drops =
      Set.of(
          "bone",
          "rotten_flesh",
          "gunpowder",
          "ender_pearl",
          "blaze_rod",
          "ghast_tear",
          "phantom_membrane",
          "spider_eye",
          "slime_ball",
          "magma_cream",
          "rabbit_foot",
          "rabbit_hide",
          "shulker_shell",
          "nether_star",
          "string",
          "feather",
          "leather",
          "ink_sac",
          "glow_ink_sac",
          "prismarine_shard",
          "prismarine_crystals",
          "nautilus_shell",
          "scute");
  private static final Set<String> minerals =
      Set.of(
          "coal",
          "lapis_lazuli",
          "raw_gold",
          "raw_copper",
          "raw_iron",
          "ancient_debris",
          "amethyst_shard",
          "quartz",
          "netherite_scrap",
          "diamond",
          "emerald",
          "iron_block",
          "gold_block",
          "copper_block",
          "diamond_block",
          "coal_block",
          "lapis_block",
          "emerald_block",
          "netherite_block",
          "raw_iron_block",
          "raw_copper_block",
          "raw_gold_block");
  private static final Set<String> crops =
      Set.of(
          "wheat",
          "carrot",
          "potato",
          "beetroot",
          "sugar_cane",
          "cocoa_beans",
          "nether_wart",
          "pumpkin",
          "melon",
          "bamboo",
          "sweet_berries",
          "glow_berries",
          "pitcher_pod");

  private static Map<String, Integer> readTabs() {
    Map<String, Integer> result = new HashMap<>();
    try (var stream = Categories.class.getResourceAsStream("vanilla-tabs.txt");
        var reader =
            new BufferedReader(
                new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8))) {
      for (String line; (line = reader.readLine()) != null; ) {
        String[] words = line.split(" ");
        int tab = Integer.parseInt(words[0]);
        for (int i = 1; i < words.length; i++) result.put("minecraft:" + words[i], tab);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return Map.copyOf(result);
  }

  static int tab(String id) {
    return tabs.getOrDefault(id, 0);
  }

  static int vanilla(String id) {
    if (!id.startsWith("minecraft:")) return 0;
    String path = id.substring(10);
    if (drops.contains(path)) return LOOT;
    if (crops.contains(path) || path.endsWith("_seeds")) return CROP;
    if (minerals.contains(path)
        || path.endsWith("_ore")
        || path.endsWith("_ingot")
        || path.endsWith("_nugget")) return MINERAL;
    if (path.equals("redstone_block")
        || path.equals("redstone_torch")
        || path.endsWith("_button")
        || path.endsWith("_pressure_plate")) return REDSTONE;
    if (path.equals("enchanted_book")) return BOOK;
    if (path.equals("elytra")
        || path.equals("shield")
        || path.equals("totem_of_undying")
        || path.endsWith("_horse_armor")) return ARMOR;
    if (path.equals("egg")) return MATERIAL;
    if (path.startsWith("music_disc_")) return MISC;
    return switch (tab(id)) {
      case 1, 2, 3, 4 -> BLOCK;
      case 5 -> REDSTONE;
      case 6 -> TOOL;
      case 7 ->
          path.endsWith("_helmet")
                  || path.endsWith("_chestplate")
                  || path.endsWith("_leggings")
                  || path.endsWith("_boots")
              ? ARMOR
              : WEAPON;
      case 8 -> FOOD;
      case 9 -> MATERIAL;
      case 10 -> MISC;
      default -> 0;
    };
  }

  // A datapack can classify a registry entry without a hard dependency on its mod.
  static int explicitTag(String tag) {
    String prefix = "pocketpages:category/";
    if (tag.startsWith(prefix)) {
      String key = tag.substring(prefix.length());
      return switch (key) {
        case "special" -> MISC;
        case "ammo", "spells" -> WEAPON;
        case "backpacks" -> TOOL;
        default -> Math.max(0, KEYS.indexOf(key));
      };
    }
    return 0;
  }

  static int commonTag(String tag) {
    if (tag.startsWith("curios:") || tag.startsWith("trinkets:")) return ARMOR;
    int separator = tag.indexOf(':');
    if (separator < 0) return 0;
    String path = tag.substring(separator + 1);
    if (path.startsWith("tools/") || path.startsWith("armors/") || path.startsWith("weapons/")) {
      String kind = path.substring(path.indexOf('/') + 1);
      if (Set.of("swords", "bows", "crossbows", "tridents", "spears").contains(kind)) return WEAPON;
      if (kind.equals("shields")) return ARMOR;
    }
    int slash = path.indexOf('/');
    String root = slash < 0 ? path : path.substring(0, slash);
    return switch (root) {
      case "crops", "seeds", "grain", "grains" -> CROP;
      case "foods", "food", "drinks", "potions", "edible" -> FOOD;
      case "ores",
              "ores_in_ground",
              "raw_materials",
              "ingots",
              "nuggets",
              "gems",
              "dusts",
              "storage_blocks",
              "raw_ores",
              "metal_ingots" ->
          path.endsWith("/redstone") ? REDSTONE : MINERAL;
      case "armor",
              "armors",
              "helmets",
              "chestplates",
              "leggings",
              "boots",
              "shields",
              "curios",
              "trinkets",
              "head_armor",
              "chest_armor",
              "leg_armor",
              "foot_armor" ->
          ARMOR;
      case "weapons",
              "bows",
              "arrows",
              "swords",
              "ammo",
              "crossbows",
              "tridents",
              "spears",
              "ammunition" ->
          WEAPON;
      case "tools",
              "hoes",
              "axes",
              "pickaxes",
              "shovels",
              "shears",
              "wrenches",
              "fishing_rods",
              "backpacks",
              "buckets" ->
          TOOL;
      case "enchanted_books" -> BOOK;
      case "mob_drops", "loot", "bones", "ender_pearls", "slimeballs" -> LOOT;
      case "redstone", "redstone_components", "circuits" -> REDSTONE;
      case "plates", "rods", "wires", "gears", "dyes", "leather", "fabric", "strings", "parts" ->
          MATERIAL;
      case "planks", "logs", "stairs", "slabs", "glass", "bricks" -> BLOCK;
      default -> 0;
    };
  }

  static int hint(String key) {
    String id = key.substring(key.indexOf(':') + 1);
    if (id.endsWith("_spawn_egg")) return MISC;
    if (id.endsWith("_horse_armor")) return ARMOR;
    if (id.endsWith("_enchanted_book")) return BOOK;
    String last = id.substring(Math.max(id.lastIndexOf('_'), id.lastIndexOf('/')) + 1);
    return switch (last) {
      case "ingot", "ore", "nugget", "dust", "gem", "crystal" -> MINERAL;
      case "seeds", "seed", "crop", "sapling" -> CROP;
      case "sword",
              "bow",
              "crossbow",
              "arrow",
              "dagger",
              "trident",
              "spear",
              "katana",
              "greatsword",
              "staff",
              "wand",
              "spellbook",
              "gun",
              "bullet",
              "ammo" ->
          WEAPON;
      case "armor",
              "helmet",
              "boots",
              "leggings",
              "chestplate",
              "shield",
              "ring",
              "amulet",
              "necklace",
              "elytra" ->
          ARMOR;
      case "hammer",
              "wrench",
              "pickaxe",
              "shovel",
              "axe",
              "hoe",
              "drill",
              "backpack",
              "satchel",
              "pouch",
              "bucket",
              "shears" ->
          TOOL;
      case "potion", "elixir", "soup", "juice", "sandwich", "bread" -> FOOD;
      case "circuit", "relay" -> REDSTONE;
      case "gear", "plate", "wire", "rod", "sheet", "alloy", "component" -> MATERIAL;
      default -> 0;
    };
  }

  static int previous(int mask) {
    int[] map = {
      0, BLOCK, MATERIAL, FOOD, WEAPON, ARMOR, TOOL, BOOK, MISC, WEAPON, MISC, CROP, MINERAL, LOOT,
      WEAPON, TOOL
    };
    int result = 0;
    for (int id = 1; id < map.length; id++)
      if (PageDraft.matches(mask, id)) result |= PageDraft.bit(map[id]);
    if (PageDraft.matches(mask, 1)) result |= PageDraft.bit(REDSTONE);
    return result;
  }

  static int migrate(int mask) {
    int[] old = {0, 1, 3, 8, 6, 7, 2, 8, 8, 9, 8, 8, 4, 5, 4, 14, 3, 9, 12, 12, 12, 11, 10, 15, 9};
    int prior = 0;
    for (int i = 1; i < old.length; i++)
      if (PageDraft.matches(mask, i)) prior |= PageDraft.bit(old[i]);
    if ((mask & 4) != 0) prior |= PageDraft.bit(4) | PageDraft.bit(5) | PageDraft.bit(15);
    return previous(prior);
  }

  static int rank(int mask, int type) {
    return PageDraft.matches(mask, type) ? 2 : 0;
  }
}
