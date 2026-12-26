package dev.pages;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;

/** The only code that interprets the previous reserve format. Runs once per login. */
final class LegacyMigration {
  private static final Pattern EXTRA = Pattern.compile("extra(-1|[0-9]+)");
  private static final Pattern FACTOR = Pattern.compile("factor[0-9]+");
  private static final int SLOTS = Rows.MAX * Rows.WIDTH;
  static final int MAX_STACKS = SLOTS * 3;
  private static final int MAX_BYTES = 2 * 1024 * 1024;

  static boolean isExtraKey(String key) {
    return key != null && EXTRA.matcher(key).matches();
  }

  // Large replaces Units. Never fall back to stale Units if Large is malformed.
  static BigInteger quantity(CompoundTag tag) {
    if (!tag.m_128441_("Large")) return BigInteger.valueOf(Math.max(0, tag.m_128451_("Units")));
    String digits = tag.m_128461_("Large");
    if (digits.length() > 32767 || !digits.matches("[0-9]+")) return BigInteger.ZERO;
    return new BigInteger(digits);
  }

  record Result(CompoundTag data, int stacks, boolean pending, boolean unreadable) {}

  static void login(PlayerLoggedInEvent event) {
    if (!(event.getEntity() instanceof ServerPlayer p)) return;
    CompoundTag keep = p.getPersistentData().m_128469_("PlayerPersisted");
    CompoundTag data = keep.m_128469_("pocketpages");
    Result result;
    SavedRecovery.Result recovery;
    try {
      recovery = SavedRecovery.prepare(data);
      result =
          prepare(
              recovery.data(),
              tag -> {
                ItemStack item = ItemStack.m_41712_(tag);
                return item.m_41619_() ? 0 : Storage.base(item);
              });
    } catch (RuntimeException ex) {
      org.slf4j.LoggerFactory.getLogger("PocketPages")
          .warn("Legacy inventory migration deferred", ex);
      p.m_5661_(Component.m_237113_("分页背包：恢复未完成，已保留原数据。请检查存档和日志。"), false);
      return;
    }
    if (recovery.blocking() > 0) {
      p.m_5661_(
          Component.m_237113_(
              "分页背包：还有 "
                  + recovery.blocking()
                  + " 组有效物品待恢复，请重新登录完成恢复；输入 /pocketpages inspect 查看详情。"),
          false);
    } else if (recovery.pending() > 0) {
      p.m_5661_(
          Component.m_237113_(
              "分页背包：已安全隔离 "
                  + recovery.pending()
                  + " 组缺失模组/异常物品，不影响正常背包与蓝图施工；输入 /pocketpages inspect 查看具体模组与格位。"),
          false);
    }
    if (result.data == data) return;
    // Commit the new pages and the debited reserve together. Never edit live slots.
    keep.m_128365_("pocketpages", result.data);
    if (recovery.restored() > 0) {
      HiddenInventory.changed(p);
      p.m_5661_(
          Component.m_237113_("分页背包：已恢复 " + recovery.restored() + " 组物品，存放在末尾的冻结恢复页。"), false);
    }
    if (result.stacks > 0) {
      HiddenInventory.changed(p);
      p.m_5661_(Component.m_237113_("分页背包：已将旧储备拆为 " + result.stacks + " 组，放在末尾的恢复页。"), false);
    }
    if (result.pending) p.m_5661_(Component.m_237113_("还有旧储备尚未拆分，已保留，下次登录继续。"), false);
    if (result.unreadable) p.m_5661_(Component.m_237113_("存在无法识别的旧储备，已原样保留。请检查物品所属模组和存档。"), false);
  }

  static Result prepare(CompoundTag original, ToIntFunction<CompoundTag> limit) {
    boolean dirty =
        original.m_128431_().stream()
            .anyMatch(k -> EXTRA.matcher(k).matches() || FACTOR.matcher(k).matches());
    for (Tag row : original.m_128437_("layout", 10)) {
      if (((CompoundTag) row).m_128441_("factor")) dirty = true;
    }
    if (!dirty) return new Result(original, 0, false, false);
    CompoundTag d = original.m_6426_();
    ListTag ranges = d.m_128437_("layout", 10);
    for (Tag row : ranges) ((CompoundTag) row).m_128473_("factor");
    int first = Storage.size(d);
    List<CompoundTag> pages = new ArrayList<>();
    int stacks = 0;
    long budget = MAX_BYTES;
    boolean pending = false, unreadable = false;
    for (String key : new TreeSet<>(d.m_128431_())) {
      if (FACTOR.matcher(key).matches()) d.m_128473_(key);
      if (!EXTRA.matcher(key).matches()) continue;
      if (!d.m_128425_(key, 10)) {
        unreadable = true;
        continue;
      }
      CompoundTag entries = d.m_128469_(key);
      for (String slot : new TreeSet<>(entries.m_128431_())) {
        CompoundTag tag = entries.m_128469_(slot);
        BigInteger left = quantity(tag);
        if (left.signum() <= 0 || !tag.m_128425_("id", 8)) {
          unreadable = true;
          continue;
        }
        CompoundTag template = tag.m_6426_();
        template.m_128473_("Large");
        template.m_128473_("Units");
        template.m_128344_("Count", (byte) 1);
        int cap;
        try {
          cap = Math.min(64, limit.applyAsInt(template.m_6426_()));
        } catch (RuntimeException ex) {
          cap = 0;
        }
        long bytes = 64L + template.m_263179_();
        if (cap < 1 || bytes <= 0 || bytes > MAX_BYTES) {
          unreadable = true;
          continue;
        }
        int before = stacks;
        while (left.signum() > 0 && stacks < MAX_STACKS && budget >= bytes) {
          if (stacks % SLOTS == 0) {
            int index = Math.addExact(first, pages.size());
            if (index == Integer.MAX_VALUE
                || d.m_128441_("p" + index)
                || index == d.m_128451_("active"))
              throw new IllegalStateException("Recovery page unavailable");
            pages.add(new CompoundTag());
          }
          int n = left.min(BigInteger.valueOf(cap)).intValueExact();
          CompoundTag stack = template.m_6426_();
          stack.m_128344_("Count", (byte) n);
          pages.get(pages.size() - 1).m_128365_(Integer.toString(9 + stacks % SLOTS), stack);
          left = left.subtract(BigInteger.valueOf(n));
          budget -= bytes;
          stacks++;
        }
        if (left.signum() == 0) {
          entries.m_128473_(slot);
        } else {
          pending = true;
          if (before != stacks) {
            if (tag.m_128441_("Large")) tag.m_128359_("Large", left.toString());
            else tag.m_128405_("Units", left.intValueExact());
          }
        }
      }
      if (entries.m_128456_()) d.m_128473_(key);
    }
    append(d, pages, "旧物品恢复", false);
    return new Result(d, stacks, pending, unreadable);
  }

  static void append(CompoundTag d, List<CompoundTag> pages, String label, boolean frozen) {
    int first = Storage.size(d);
    ListTag ranges = d.m_128437_("layout", 10);
    if (!pages.isEmpty()) {
      if (d.m_128441_("layout")) {
        if (ranges.isEmpty() || ranges.m_128728_(ranges.size() - 1).m_128451_("start") >= first)
          throw new IllegalStateException("Invalid layout");
        CompoundTag range = new CompoundTag();
        range.m_128405_("start", first);
        range.m_128359_("name", label);
        range.m_128405_("rows", Rows.MAX);
        range.m_128405_("groups", 0);
        ranges.add(range);
      }
      for (int n = 0; n < pages.size(); n++) {
        int index = first + n;
        if (d.m_128441_("p" + index) || index == d.m_128451_("active"))
          throw new IllegalStateException("Recovery page unavailable");
        if (frozen) d.m_128379_("frozen" + index, true);
        if (!d.m_128441_("layout")) {
          d.m_128359_("name" + index, label);
          d.m_128405_("rows" + index, Rows.MAX);
        }
        d.m_128365_("p" + index, pages.get(n));
      }
      d.m_128405_("pages", Math.addExact(first, pages.size()));
    }
  }
}
