package dev.pages;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * Keeps unknown/unreadable stacks isolated outside sortable slots without ever deleting raw NBT.
 * Retries restoration only at login; during API queries, missing-mod/corrupted/overstacked entries
 * are safely isolated so healthy items remain fully usable, while valid normal-sized items still
 * waiting in recovery remain protected against miscount/false loans.
 */
final class SavedRecovery {
  static final String KEY = "unreadableStacks";

  record Result(CompoundTag data, int pending, int restored, int blocking) {}

  static ItemStack decode(CompoundTag raw) {
    try {
      // Numeric tags wider than a byte can wrap to a plausible smaller stack in ItemStack.of.
      double count = raw.m_128459_("Count");
      if (count < 1 || count > Byte.MAX_VALUE || count != Math.rint(count)) return ItemStack.f_41583_;
      return ItemStack.m_41712_(raw.m_6426_());
    } catch (RuntimeException ex) {
      return ItemStack.f_41583_;
    }
  }

  static void preserve(CompoundTag d, int page, String slot, net.minecraft.nbt.Tag raw) {
    if (d.m_128441_(KEY) && !d.m_128425_(KEY, 10))
      throw new IllegalStateException("Invalid recovery data");
    CompoundTag vault = d.m_128469_(KEY);
    String key = page + "/" + slot;
    if (vault.m_128441_(key)) key += "/" + UUID.randomUUID();
    vault.m_128365_(key, raw.m_6426_());
    d.m_128365_(KEY, vault);
  }

  private static int[] parseVaultKey(String key) {
    int page = -1, slot = -1;
    String[] parts = key.split("/");
    if (parts.length >= 2) {
      try {
        page = Integer.parseInt(parts[0]);
      } catch (NumberFormatException ignored) {
      }
      try {
        slot = Integer.parseInt(parts[1]);
      } catch (NumberFormatException ignored) {
      }
    }
    return new int[] {page, slot};
  }

  private static String rawItemId(CompoundTag raw) {
    if (raw == null) return "<null>";
    String id = raw.m_128461_("id");
    return id == null || id.isEmpty() ? "<missing id>" : id;
  }

  private static int rawCount(CompoundTag raw) {
    if (raw == null) return 0;
    if (raw.m_128441_("Units")) return raw.m_128451_("Units");
    return raw.m_128451_("Count");
  }

  private static ItemStack decodeLegacyTemplate(CompoundTag raw) {
    if (raw == null || !raw.m_128425_("id", 8) || LegacyMigration.quantity(raw).signum() <= 0) return ItemStack.f_41583_;
    CompoundTag template = raw.m_6426_();
    template.m_128473_("Large");
    template.m_128473_("Units");
    template.m_128344_("Count", (byte) 1);
    return decode(template);
  }

  /**
   * Fail-closed guard for ONLY currently-valid normal-sized items still queued in recovery/legacy
   * reserves (prevents under-counting real stock and causing false loans). Unreadable/missing-mod,
   * empty/corrupted, or overstacked entries are isolated and never block healthy items.
   */
  static void checkBlocking(CompoundTag d, Predicate<ItemStack> filter) {
    if (d.m_128441_(KEY)) {
      if (!d.m_128425_(KEY, 10)) throw new IllegalStateException("Invalid recovery data");
      CompoundTag vault = d.m_128469_(KEY);
      for (String key : vault.m_128431_()) {
        if (!vault.m_128425_(key, 10)) continue;
        ItemStack stack = decode(vault.m_128469_(key));
        if (!stack.m_41619_() && stack.m_41613_() <= Storage.base(stack)) {
          if (filter == null || filter.test(stack.m_41777_())) {
            throw new IllegalStateException("Pending item recovery: 有可恢复的有效物品待拆分，请重新登录完成恢复");
          }
        }
      }
    }
    for (String key : d.m_128431_()) {
      if (!LegacyMigration.isExtraKey(key) || !d.m_128425_(key, 10)) continue;
      CompoundTag entries = d.m_128469_(key);
      for (String slot : entries.m_128431_()) {
        if (!entries.m_128425_(slot, 10)) continue;
        ItemStack template = decodeLegacyTemplate(entries.m_128469_(slot));
        if (!template.m_41619_()) {
          if (filter == null || filter.test(template.m_41777_())) {
            throw new IllegalStateException("Pending item recovery: 有旧版储备有效物品尚未拆分，请重新登录继续迁移");
          }
        }
      }
    }
  }

  /** Read-only diagnostic scan of all isolated/unreadable and pending-recovery entries. */
  static List<PocketPagesAPI.RecoveryIssue> inspect(CompoundTag d) {
    List<PocketPagesAPI.RecoveryIssue> out = new ArrayList<>();
    if (d.m_128441_(KEY)) {
      if (!d.m_128425_(KEY, 10)) {
        out.add(
            new PocketPagesAPI.RecoveryIssue(
                "unreadableStacks",
                -1,
                -1,
                "<invalid>",
                0,
                true,
                "恢复库 NBT 结构异常",
                "请先备份存档并检查玩家 PlayerPersisted.pocketpages.unreadableStacks"));
      } else {
        CompoundTag vault = d.m_128469_(KEY);
        for (String key : new TreeSet<>(vault.m_128431_())) {
          int[] coords = parseVaultKey(key);
          if (!vault.m_128425_(key, 10)) {
            out.add(
                new PocketPagesAPI.RecoveryIssue(
                    "unreadableStacks",
                    coords[0],
                    coords[1],
                    "<non-compound>",
                    0,
                    false,
                    "异常条目格式无效",
                    "已安全隔离，不影响正常材料施工；数据原样保留"));
            continue;
          }
          CompoundTag raw = vault.m_128469_(key);
          String id = rawItemId(raw);
          int cnt = rawCount(raw);
          ItemStack stack = decode(raw);
          if (stack.m_41619_()) {
            boolean emptyTag =
                id.equals("<missing id>") || id.equals("minecraft:air") || cnt <= 0;
            out.add(
                new PocketPagesAPI.RecoveryIssue(
                    "unreadableStacks",
                    coords[0],
                    coords[1],
                    id,
                    cnt,
                    false,
                    emptyTag ? "空物品或数量异常" : "缺失模组或物品 ID 未注册",
                    emptyTag
                        ? "已安全隔离，不影响正常材料施工；如需处理请先备份存档"
                        : "装回对应模组并重新登录会自动恢复到末尾冻结页；当前已隔离，不影响正常施工"));
          } else if (stack.m_41613_() > Storage.base(stack)) {
            out.add(
                new PocketPagesAPI.RecoveryIssue(
                    "unreadableStacks",
                    coords[0],
                    coords[1],
                    id,
                    stack.m_41613_(),
                    false,
                    "超出单格堆叠上限 (" + stack.m_41613_() + "/" + Storage.base(stack) + ")",
                    "超堆叠物品不参与自动扣料，已安全隔离，不影响正常施工"));
          } else {
            out.add(
                new PocketPagesAPI.RecoveryIssue(
                    "unreadableStacks",
                    coords[0],
                    coords[1],
                    id,
                    stack.m_41613_(),
                    true,
                    "可恢复的有效物品（尚未拆入冻结恢复页）",
                    "请重新登录一次，系统会自动恢复至末尾冻结恢复页"));
          }
        }
      }
    }

    int size = Storage.size(d);
    for (int page : Layout.used(d)) {
      if (page < 0 || page >= size) continue;
      String name = "p" + page;
      if (!d.m_128425_(name, 10)) continue;
      CompoundTag saved = d.m_128469_(name);
      int end = Rows.end(Storage.rows(d, page));
      for (String key : new TreeSet<>(saved.m_128431_())) {
        int slot;
        try {
          slot = Integer.parseInt(key);
        } catch (NumberFormatException ex) {
          continue;
        }
        if (slot < 9 || slot >= end || !key.equals(Integer.toString(slot))) continue;
        if (!saved.m_128425_(key, 10)) {
          out.add(new PocketPagesAPI.RecoveryIssue("hidden_slot", page, slot, "<non-compound>",
              0, false, "隐藏格数据格式异常", "切页或重登会将原始数据移入隔离库"));
          continue;
        }
        CompoundTag raw = saved.m_128469_(key);
        if (!decode(raw).m_41619_()) continue;
        String id = rawItemId(raw);
        int cnt = rawCount(raw);
        boolean emptyTag = id.equals("<missing id>") || id.equals("minecraft:air") || cnt <= 0;
        out.add(
            new PocketPagesAPI.RecoveryIssue(
                "hidden_slot",
                page,
                slot,
                id,
                cnt,
                false,
                emptyTag ? "隐藏格为空物品或数量异常" : "隐藏格存在未注册/缺失模组物品",
                "已自动跳过隔离，不影响正常施工；切页或重登会移入异常隔离库保留"));
      }
    }

    for (String key : new TreeSet<>(d.m_128431_())) {
      if (!LegacyMigration.isExtraKey(key)) continue;
      int page = -1;
      try {
        page = Integer.parseInt(key.substring("extra".length()));
      } catch (NumberFormatException ignored) {
      }
      if (!d.m_128425_(key, 10)) {
        out.add(
            new PocketPagesAPI.RecoveryIssue(
                "legacy_extra",
                page,
                -1,
                "<invalid>",
                0,
                false,
                "旧版储备结构异常 (" + key + ")",
                "已原样保留，请先备份存档并检查日志"));
        continue;
      }
      CompoundTag entries = d.m_128469_(key);
      for (String slotKey : new TreeSet<>(entries.m_128431_())) {
        int slot = -1;
        try {
          slot = Integer.parseInt(slotKey);
        } catch (NumberFormatException ignored) {
        }
        if (!entries.m_128425_(slotKey, 10)) {
          out.add(new PocketPagesAPI.RecoveryIssue("legacy_extra", page, slot, "<non-compound>",
              0, false, "旧版储备条目格式异常", "数据原样保留，请备份后检查"));
          continue;
        }
        CompoundTag raw = entries.m_128469_(slotKey);
        String id = rawItemId(raw);
        var quantity = LegacyMigration.quantity(raw);
        int cnt = quantity.min(java.math.BigInteger.valueOf(Integer.MAX_VALUE)).intValue();
        if (cnt == 0) {
          out.add(new PocketPagesAPI.RecoveryIssue("legacy_extra", page, slot, id,
              0, false, "旧版储备数量异常", "数据原样保留，不参与扣料，请备份后检查"));
          continue;
        }
        boolean valid = !decodeLegacyTemplate(raw).m_41619_();
        out.add(
            new PocketPagesAPI.RecoveryIssue(
                "legacy_extra",
                page,
                slot,
                id,
                cnt,
                valid,
                valid ? "旧版储备有效物品尚未拆分完毕" : "旧版储备含缺失模组/不可识别物品",
                valid
                    ? "请重新登录继续将旧储备拆入恢复页"
                    : "已原样保留，装回模组并重登可迁移；当前不影响正常材料施工"));
      }
    }

    return List.copyOf(out);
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
            || !key.equals(Integer.toString(slot))) continue;
        var raw = saved.m_128423_(key);
        if (raw instanceof CompoundTag tag && !decode(tag).m_41619_()) continue;
        if (d == original) d = original.m_6426_();
        preserve(d, page, key, raw);
        d.m_128469_(name).m_128473_(key);
      }
      if (d.m_128469_(name).m_128456_()) d.m_128473_(name);
    }
    int pending = d.m_128469_(KEY).m_128431_().size();
    int blocking = 0;
    if (pending > 0 && d.m_128425_(KEY, 10)) {
      CompoundTag vault = d.m_128469_(KEY);
      for (String key : vault.m_128431_()) {
        if (!vault.m_128425_(key, 10)) continue;
        ItemStack st = decode(vault.m_128469_(key));
        if (!st.m_41619_() && st.m_41613_() <= Storage.base(st)) blocking++;
      }
    }
    return new Result(d, pending, restored, blocking);
  }
}
