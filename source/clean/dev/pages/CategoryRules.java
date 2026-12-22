package dev.pages;

import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

record CategoryRules(
    Map<Integer, String> names,
    Map<String, Integer> items,
    Map<String, Integer> mods,
    boolean legacy) {
  static final String KEY = "categoryRules";
  static final CategoryRules DEFAULT = defaults();

  CategoryRules {
    names = Collections.unmodifiableMap(new TreeMap<>(names));
    items = Map.copyOf(items);
    mods = Map.copyOf(mods);
  }

  static CategoryRules defaults() {
    var names = new TreeMap<Integer, String>();
    for (int i = 1; i < Categories.BASE.size(); ++i) names.put(i, Categories.BASE.get(i));
    return new CategoryRules(names, Map.of(), Map.of(), false);
  }

  String name(int id) {
    return id == 0 ? "通用" : names.getOrDefault(id, "未分类");
  }

  int mask() {
    int bits = 0;
    for (int id : names.keySet()) bits |= PageDraft.bit(id);
    return bits;
  }

  static String namespace(String key) {
    int colon = key.indexOf(':');
    return colon < 1 ? "" : key.substring(0, colon);
  }

  int inherited(String key, int base) {
    return mods.getOrDefault(namespace(key), base);
  }

  int resolve(String key, int base) {
    int group = items.getOrDefault(key, inherited(key, base));
    return names.containsKey(group) ? group : 0;
  }

  int free() {
    for (int i = legacy ? 11 : Categories.BASE.size(); i <= Categories.LIMIT; i++)
      if (!names.containsKey(i)) return i;
    return -1;
  }

  CategoryRules rename(int id, String name) {
    var next = new TreeMap<>(names);
    next.put(id, name.strip());
    return new CategoryRules(next, items, mods, legacy);
  }

  private static Map<String, Integer> without(Map<String, Integer> original, int id) {
    var copy = new HashMap<>(original);
    copy.values().removeIf(v -> v == id);
    return copy;
  }

  CategoryRules delete(int id) {
    var next = new TreeMap<>(names);
    next.remove(id);
    return new CategoryRules(next, without(items, id), without(mods, id), legacy);
  }

  CategoryRules assign(String key, int type) {
    var next = new HashMap<>(items);
    if (type < 0) next.remove(key);
    else next.put(key, type);
    return new CategoryRules(names, next, mods, legacy);
  }

  CategoryRules assignMod(String ns, int type) {
    var next = new HashMap<>(mods);
    if (type < 1) next.remove(ns);
    else next.put(ns, type);
    return new CategoryRules(names, items, next, legacy);
  }

  String error() {
    Set<String> used = new HashSet<>();
    for (var e : names.entrySet()) {
      String label = e.getValue();
      if (PageDraft.bit(e.getKey()) == 0
          || label.isBlank()
          || label.length() > 16
          || !label.equals(label.strip())
          || label.matches(".*[\\p{Cntrl}§].*")
          || label.equals("通用")
          || label.equals("未分类")) return "分类名需为 1–16 个有效字符";
      if (!used.add(label.toLowerCase(Locale.ROOT))) return "已有同名分类";
    }
    int budget = 0;
    for (var e : items.entrySet()) {
      String key = e.getKey();
      if (key.length() > 256
          || ResourceLocation.m_135820_(key) == null
          || namespace(key).isEmpty()
          || key.endsWith(":")
          || (e.getValue() != 0 && !names.containsKey(e.getValue()))) return "物品或分类编号无效";
      budget += key.getBytes(StandardCharsets.UTF_8).length + 3;
    }
    for (var e : mods.entrySet()) {
      String ns = e.getKey();
      if (ns.length() > 256 || !ns.matches("[a-z0-9_.-]+") || !names.containsKey(e.getValue()))
        return "模组或分类编号无效";
      budget += ns.length() + 3;
    }
    return budget > 24576 || items.size() > 2048 || mods.size() > 2048 ? "自定义条目过多，请减少后再保存" : "";
  }

  private static CompoundTag mapTag(Map<String, Integer> map) {
    var tag = new CompoundTag();
    map.forEach(tag::m_128405_);
    return tag;
  }

  private static Map<String, Integer> readTag(CompoundTag tag) {
    var map = new HashMap<String, Integer>();
    for (String key : tag.m_128431_()) map.put(key, tag.m_128451_(key));
    return map;
  }

  void store(CompoundTag data) {
    var config = new CompoundTag();
    names.forEach((id, label) -> config.m_128359_("" + id, label));
    config.m_128405_("schema", 2);
    config.m_128379_("legacyTabs", legacy);
    config.m_128365_("items", mapTag(items));
    config.m_128365_("mods", mapTag(mods));
    data.m_128365_(KEY, config);
  }

  static CategoryRules load(CompoundTag data) {
    if (!data.m_128425_(KEY, 10)) return DEFAULT;
    var config = data.m_128469_(KEY);
    Map<Integer, String> names = new TreeMap<>();
    for (int i = 1; i <= Categories.LIMIT; i++)
      if (config.m_128425_("" + i, 8)) names.put(i, config.m_128461_("" + i));
    return new CategoryRules(
        names,
        readTag(config.m_128469_("items")),
        readTag(config.m_128469_("mods")),
        config.m_128451_("schema") < 2 || config.m_128471_("legacyTabs"));
  }

  private static void writeMap(FriendlyByteBuf b, Map<String, Integer> map) {
    b.m_130130_(map.size());
    map.forEach(
        (k, v) -> {
          b.m_130072_(k, 256);
          b.writeByte(v);
        });
  }

  private static Map<String, Integer> readMap(FriendlyByteBuf b) {
    int size = b.m_130242_();
    if (size < 0 || size > 2048) throw new IllegalArgumentException("Too many assignments");
    var map = new HashMap<String, Integer>();
    for (int i = 0; i < size; i++) map.put(b.m_130136_(256), (int) b.readUnsignedByte());
    return map;
  }

  void encode(FriendlyByteBuf b) {
    b.writeByte(names.size());
    names.forEach(
        (k, v) -> {
          b.writeByte(k);
          b.m_130072_(v, 16);
        });
    writeMap(b, items);
    writeMap(b, mods);
    b.writeBoolean(legacy);
  }

  static CategoryRules decode(FriendlyByteBuf b) {
    int n = b.readUnsignedByte();
    if (n > Categories.LIMIT) throw new IllegalArgumentException("Too many categories");
    Map<Integer, String> names = new TreeMap<>();
    for (int i = 0; i < n; i++) names.put((int) b.readUnsignedByte(), b.m_130136_(16));
    return new CategoryRules(names, readMap(b), readMap(b), b.readBoolean());
  }
}
