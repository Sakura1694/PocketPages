package dev.pages;

import java.util.*;
import java.util.function.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Server-thread API v1. Includes hotbar once and all pages. No armor, offhand or nested contents.
 * Callbacks must be pure and receive detached stacks. Failures must never be treated as an empty
 * inventory.
 */
public final class PocketPagesAPI {
  private PocketPagesAPI() {}

  private static final ThreadLocal<Boolean> busy = new ThreadLocal<>();
  private static final System.Logger LOG = System.getLogger("pocketpages.api");

  /** Page -1 denotes shared hotbar (0..8). Page slots start at 9. */
  public record Slot(int page, int slot, boolean locked, ItemStack stack) {}

  /** Read-only diagnostic record for an isolated unreadable or pending-recovery item. */
  public record RecoveryIssue(
      String source,
      int page,
      int slot,
      String itemId,
      int count,
      boolean blocking,
      String reason,
      String hint) {}

  /** Mutually exclusive categories. A frozen page takes priority over a slot lock. */
  public record Stock(long available, long locked, long frozen, long overstacked) {
    public long total() {
      return available + locked + frozen + overstacked;
    }

    public long unavailable() {
      return total() - available;
    }
  }

  private enum Kind {
    AVAILABLE,
    LOCKED,
    FROZEN,
    OVERSTACKED
  }

  private static Kind kind(CompoundTag d, Slot s) {
    if (s.locked) return d.m_128471_("frozen" + s.page) ? Kind.FROZEN : Kind.LOCKED;
    return s.stack.m_41613_() > Storage.base(s.stack) ? Kind.OVERSTACKED : Kind.AVAILABLE;
  }

  /** Returns all isolated unreadable or pending-recovery entries without modifying player data. */
  public static List<RecoveryIssue> inspectRecoveryIssues(ServerPlayer player) {
    return guarded(player, () -> SavedRecovery.inspect(
        player.getPersistentData().m_128469_("PlayerPersisted").m_128469_("pocketpages")));
  }

  /** One pass. The classifier receives detached stacks and may return null to skip a stack. */
  public static <K> Map<K, Stock> countBatch(
      ServerPlayer player, Function<ItemStack, K> classifier) {
    Objects.requireNonNull(classifier);
    return call(
        player,
        d -> {
          var counts = new LinkedHashMap<K, long[]>();
          scan(
              player,
              d,
              null,
              s -> {
                int n = s.stack.m_41613_();
                int category = kind(d, s).ordinal();
                K key = classifier.apply(s.stack);
                if (key != null) counts.computeIfAbsent(key, unused -> new long[4])[category] += n;
                return true;
              });
          var out = new LinkedHashMap<K, Stock>();
          counts.forEach((k, v) -> out.put(k, new Stock(v[0], v[1], v[2], v[3])));
          return Collections.unmodifiableMap(out);
        });
  }

  private record Edit(Slot old, ItemStack next) {}

  public static int getApiVersion() {
    return 1;
  }

  private static <T> T call(ServerPlayer p, Function<CompoundTag, T> action) {
    return guarded(p, () -> action.apply(PageInventory.state(p)));
  }

  private static <T> T guarded(ServerPlayer p, Supplier<T> action) {
    ApiRuntime.requireServer(Objects.requireNonNull(p));
    if (busy.get() != null) throw new IllegalStateException("Recursive PocketPages call");
    busy.set(true);
    try {
      return action.get();
    } finally {
      busy.remove();
    }
  }

  public static int getPageCount(ServerPlayer p) {
    return call(p, Storage::size);
  }

  private static void scan(
      ServerPlayer p, CompoundTag d, Predicate<ItemStack> blockingFilter, Predicate<Slot> visit) {
    SavedRecovery.checkBlocking(d, blockingFilter);
    int active = d.m_128451_("active"), size = Storage.size(d);
    if (active < 0 || active >= size) throw new IllegalStateException("Invalid active page");
    for (int i = 0; i < 9; i++) {
      ItemStack s = Storage.read(p, d, active, i);
      if (!s.m_41619_() && !visit.test(new Slot(-1, i, false, s.m_41777_()))) return;
    }
    var pages = Layout.used(d);
    pages.remove(active);
    var ordered = new ArrayList<Integer>(pages.size() + 1);
    ordered.add(active);
    ordered.addAll(pages);
    for (int page : ordered) {
      if (page < 0 || page >= size) continue;
      String key = "p" + page;
      if (page != active && !d.m_128441_(key)) continue;
      if (d.m_128441_(key) && !d.m_128425_(key, 10))
        throw new IllegalStateException("Invalid page data");
      var saved = d.m_128469_(key);
      int rows = Storage.rows(d, page), end = Rows.end(rows);
      int first = Rows.clamp(d.m_128451_("first" + page), rows);
      // Visit stored keys and the live window in logical order, even on very sparse pages.
      BitSet slots = new BitSet(end);
      if (page == active) slots.set(Rows.logical(9, first), Rows.logical(36, first));
      for (String name : saved.m_128431_()) {
        int i;
        try {
          i = Integer.parseInt(name);
        } catch (NumberFormatException ex) {
          continue;
        }
        if (i >= 9 && i < end && Integer.toString(i).equals(name)) slots.set(i);
      }
      for (int i = slots.nextSetBit(9); i >= 0; i = slots.nextSetBit(i + 1)) {
        int physical = page == active ? Rows.physical(i, first) : -1;
        boolean hidden = physical < 0;
        ItemStack s =
            hidden
                ? SavedRecovery.decode(saved.m_128469_(Integer.toString(i)))
                : p.m_150109_().m_8020_(physical);
        // Isolate unreadable hidden slots without deleting raw NBT or blocking healthy items.
        if (hidden && s.m_41619_()) continue;
        if (!s.m_41619_()
            && !visit.test(
                new Slot(page, i, Organize.lockedAt(d, page, i), hidden ? s : s.m_41777_())))
          return;
      }
    }
  }

  public static List<Slot> snapshot(ServerPlayer p) {
    return call(
        p,
        d -> {
          var out = new ArrayList<Slot>();
          scan(p, d, null, out::add);
          return List.copyOf(out);
        });
  }

  public static void forEachStack(ServerPlayer p, Consumer<ItemStack> action) {
    Objects.requireNonNull(action);
    call(
        p,
        d -> {
          scan(
              p,
              d,
              null,
              s -> {
                action.accept(s.stack);
                return true;
              });
          return null;
        });
  }

  /** Counts all matching items, including protected slots. */
  public static long count(ServerPlayer p, Predicate<ItemStack> filter) {
    Objects.requireNonNull(filter);
    return call(
        p,
        d -> {
          long[] total = {0};
          scan(
              p,
              d,
              filter,
              s -> {
                int n = s.stack.m_41613_();
                if (filter.test(s.stack)) total[0] += n;
                return true;
              });
          return total[0];
        });
  }

  /** Returns the removable quantity up to amount, without reserving anything. */
  public static int simulateExtract(ServerPlayer p, Predicate<ItemStack> filter, int amount) {
    return take(p, filter, amount, false);
  }

  /** Exact debit: returns amount on success or zero for insufficient unlocked stock. */
  public static int extract(ServerPlayer p, Predicate<ItemStack> filter, int amount) {
    return take(p, filter, amount, true);
  }

  private static int take(ServerPlayer p, Predicate<ItemStack> filter, int amount, boolean commit) {
    Objects.requireNonNull(filter);
    if (amount <= 0) throw new IllegalArgumentException("positive amount required");
    return call(
        p,
        d -> {
          int active = d.m_128451_("active"),
              first = Storage.first(d, active),
              size = Storage.size(d);
          List<Edit> edits = new ArrayList<>();
          int[] left = {amount};
          scan(
              p,
              d,
              filter,
              s -> {
                ItemStack stack = s.stack;
                if (kind(d, s) != Kind.AVAILABLE || !filter.test(stack.m_41777_())) return true;
                int n = Math.min(left[0], stack.m_41613_());
                if (commit)
                  edits.add(
                      new Edit(
                          s,
                          n == stack.m_41613_()
                              ? ItemStack.f_41583_
                              : stack.m_255036_(stack.m_41613_() - n)));
                left[0] -= n;
                return left[0] > 0;
              });
          if (!commit) return amount - left[0];
          if (left[0] > 0) return 0;
          ApiRuntime.requireServer(p);
          if (PageInventory.state(p) != d
              || active != d.m_128451_("active")
              || first != Storage.first(d, active)
              || size != Storage.size(d)) throw new ConcurrentModificationException("Page changed");
          for (Edit e : edits) {
            Slot s = e.old;
            if (s.page >= 0
                && (s.slot >= Rows.end(Storage.rows(d, s.page))
                    || Organize.lockedAt(d, s.page, s.slot)))
              throw new ConcurrentModificationException("Slot protected or resized");
            verify(p, d, s, s.stack);
          }
          int attempted = 0;
          Undo.clear(p);
          try {
            for (Edit e : edits) {
              verify(p, d, e.old, e.old.stack);
              attempted++;
              Storage.write(p, d, e.old.page, e.old.slot, e.next);
            }
            for (Edit e : edits) verify(p, d, e.old, e.next);
          } catch (RuntimeException failure) {
            for (int i = attempted - 1; i >= 0; i--) {
              Slot s = edits.get(i).old;
              try {
                Storage.write(p, d, s.page, s.slot, s.stack);
                verify(p, d, s, s.stack);
              } catch (RuntimeException rollback) {
                failure.addSuppressed(rollback);
              }
            }
            throw failure;
          } finally {
            Undo.clear(p);
            try {
              ApiRuntime.sync(p, d);
            } catch (RuntimeException failure) {
              LOG.log(
                  System.Logger.Level.ERROR,
                  "PocketPages inventory sync failed; do not repeat debit",
                  failure);
            }
          }
          return amount;
        });
  }

  private static void verify(ServerPlayer p, CompoundTag d, Slot s, ItemStack expected) {
    ItemStack live = Storage.read(p, d, s.page, s.slot);
    if (!ItemStack.m_41728_(expected, live)
        || !expected.m_41619_()
            && !expected.m_41739_(new CompoundTag()).equals(live.m_41739_(new CompoundTag())))
      throw new ConcurrentModificationException("Stack changed " + s.page + "/" + s.slot);
  }
}
