package dev.pages;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.PacketDistributor;

/** Store only a per-player destination and variant signature, never a duplicate inventory. */
final class PageBindings {
  static final String KEY = "itemBindings";

  record Choice(String id, int previous, ItemStack sample) {}

  record Offer(int menu, int page, List<Choice> choices) {}

  static String identity(ItemStack item) {
    String id = PageFilter.keyOf(item);
    if (id.isEmpty() || id.length() > 128) return "";
    CompoundTag data = item.m_41739_(new CompoundTag()).m_6426_();
    data.m_128473_("id");
    data.m_128473_("Count");
    if (data.m_128425_("tag", 10)) {
      CompoundTag tag = data.m_128469_("tag");
      if (item.m_41776_() > 0) tag.m_128473_("Damage");
      if (tag.m_128456_()) data.m_128473_("tag");
    }
    if (data.m_128456_()) return id;
    // 1.20.1 StringTagVisitor sorts compound keys. List order and numeric types stay intact.
    try {
      byte[] signature =
          MessageDigest.getInstance("SHA-256")
              .digest(data.toString().getBytes(StandardCharsets.UTF_8));
      return id + "#" + HexFormat.of().formatHex(signature);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  // A bare ID is the old exact key for an untagged stack. Keep wildcard keys distinct.
  static String broad(String key) {
    int n = key.indexOf('#');
    return (n < 0 ? key : key.substring(0, n)) + "#*";
  }

  static int resolved(CompoundTag d, String key) {
    if (key.isEmpty()) return -1;
    int specific = target(d, key);
    return specific >= 0 ? specific : target(d, broad(key));
  }

  static int target(CompoundTag d, ItemStack stack) {
    return d.m_128441_(KEY) ? resolved(d, identity(stack)) : -1;
  }

  static int target(CompoundTag d, String id) {
    CompoundTag map = d.m_128469_(KEY);
    if (!map.m_128425_(id, 3)) return -1;
    int page = map.m_128451_(id);
    return page >= 0 && page < Storage.size(d) ? page : -1;
  }

  static List<String> list(CompoundTag d, int page) {
    return d.m_128469_(KEY).m_128431_().stream()
        .filter(id -> target(d, id) == page)
        .sorted()
        .toList();
  }

  static void trim(CompoundTag d) {
    if (!d.m_128441_(KEY)) return;
    CompoundTag map = d.m_128469_(KEY);
    for (String id : new HashSet<>(map.m_128431_())) if (target(d, id) < 0) map.m_128473_(id);
    if (map.m_128456_()) d.m_128473_(KEY);
  }

  static Map<String, ItemStack> samples(ServerPlayer p, CompoundTag d, int page) {
    var found = new LinkedHashMap<String, ItemStack>();
    int end = Rows.end(Storage.rows(d, page));
    for (int i = 9; i < end; i++) {
      ItemStack s = Storage.read(p, d, page, i);
      if (!s.m_41619_()) found.putIfAbsent(identity(s), s);
    }
    found.remove("");
    return found;
  }

  static boolean update(ServerPlayer p, CompoundTag d, int page, List<String> ids, boolean remove) {
    return update(p, d, page, ids, remove, false);
  }

  static boolean update(
      ServerPlayer p, CompoundTag d, int page, List<String> ids, boolean remove, boolean byId) {
    if (page < 0 || page >= Storage.size(d) || ids.isEmpty() || ids.size() > PageFilter.MAX_ITEMS)
      return false;
    CompoundTag map = d.m_128469_(KEY);
    if (remove) {
      for (String id : ids) if (target(d, id) != page) return false;
      for (String id : ids) map.m_128473_(id);
    } else {
      // Recheck the exact transferred variants server-side before committing the entire selection.
      if (!samples(p, d, page).keySet().containsAll(ids)) return false;
      Set<String> chosen = new HashSet<>(list(d, page));
      Set<String> keys = new HashSet<>();
      for (String id : ids) keys.add(byId ? broad(id) : id);
      if (byId) chosen.removeAll(ids);
      chosen.addAll(keys);
      if (chosen.size() > PageFilter.MAX_ITEMS) return false;
      if (byId) for (String id : ids) map.m_128473_(id);
      for (String id : keys) map.m_128405_(id, page);
    }
    if (map.m_128456_()) d.m_128473_(KEY);
    else d.m_128365_(KEY, map);
    return true;
  }

  static ItemStack preview(ItemStack item) {
    if (item.m_41619_()) return ItemStack.f_41583_;
    // Do not send a batch of inventories or long books in a single confirmation packet.
    if (item.m_41739_(new CompoundTag()).toString().length() > 4096) return ItemStack.f_41583_;
    return item.m_255036_(1);
  }

  static List<Choice> choices(CompoundTag d, int dest, List<ItemStack> items) {
    if (dest < 0 || dest >= Storage.size(d)) return List.of();
    var found = new LinkedHashMap<String, Choice>();
    for (ItemStack s : items) {
      String id = identity(s);
      int previous = resolved(d, id);
      if (!id.isEmpty() && previous != dest && !found.containsKey(id))
        found.put(id, new Choice(id, previous, preview(s)));
    }
    return List.copyOf(found.values());
  }

  static void offer(ServerPlayer p, CompoundTag d, int dest, List<ItemStack> items) {
    var choices = choices(d, dest, items);
    if (!choices.isEmpty())
      Pages.NET.send(
          PacketDistributor.PLAYER.with(() -> p), new Offer(p.f_36096_.f_38840_, dest, choices));
  }

  static void manage(ServerPlayer p, CompoundTag d, int page) {
    var samples = samples(p, d, page);
    for (var entry : new ArrayList<>(samples.entrySet()))
      samples.putIfAbsent(broad(entry.getKey()), entry.getValue());
    var choices =
        list(d, page).stream()
            .map(id -> new Choice(id, -1, preview(samples.getOrDefault(id, ItemStack.f_41583_))))
            .toList();
    Pages.NET.send(PacketDistributor.PLAYER.with(() -> p), new Offer(-1, page, choices));
  }
}
