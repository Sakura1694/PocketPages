package dev.pages;

import static dev.pages.PocketPagesAPI.*;
import static dev.pages.QuantityCheck.stack;
import static dev.pages.Regression.check;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

final class ApiCheck {
  static class Failing extends Inventory {
    boolean reject;

    public void m_6836_(int i, ItemStack s) {
      if (i == 10 && reject) {
        reject = false;
        throw new IllegalStateException("Injected reject");
      }
      super.m_6836_(i, s);
    }
  }

  static void run() {
    recoveryCheck();
    invalidNbtCheck();
    undoCheck();
    var p = new ServerPlayer();
    var d = PageInventory.state(p);
    d.m_128405_("pages", 5000);
    d.m_128405_("rows0", 20);
    d.m_128405_("first0", 17);
    Storage.write(p, d, 0, 0, stack(3, 64, "loan"));
    Storage.write(p, d, 0, 9, stack(4, 64, "loan"));
    Storage.write(p, d, 0, 162, stack(4, 64, "loan"));
    Storage.write(p, d, 0, 188, stack(4, 64, "owned"));
    Storage.write(p, d, 4999, 9, stack(10, 64, "loan"));
    Storage.write(p, d, 7, 9, stack(5, 64, "loan"));
    d.m_128379_("frozen7", true);
    d.m_128405_(Rows.lockKey(0, 9), Rows.bit(9));
    Predicate<ItemStack> match = s -> s.m_41783_().m_128461_("variant").equals("loan");
    check(getApiVersion() == 1 && getPageCount(p) == 5000 && snapshot(p).size() == 6);
    check(snapshot(p).stream().filter(Slot::locked).count() == 2);
    check(snapshot(p).get(0).page() == -1);
    check(count(p, match) == 26 && count(p, x -> true) == 30);
    int[] visits = {0};
    var batch =
        countBatch(
            p,
            s -> {
              visits[0]++;
              return s.m_41783_().m_128461_("variant");
            });
    check(visits[0] == 6 && batch.size() == 2);
    check(batch.get("loan").equals(new Stock(17, 4, 5, 0)));
    check(batch.get("owned").available() == 4 && batch.get("loan").total() == count(p, match));
    check(batch.get("loan").available() == simulateExtract(p, match, 999));
    try {
      batch.clear();
      throw new AssertionError();
    } catch (UnsupportedOperationException expected) {
    }
    var capPlayer = new ServerPlayer();
    capPlayer.inv.m_6836_(1, stack(65, 128, "loan"));
    capPlayer.inv.m_6836_(2, stack(4, 64, "skip"));
    check(
        countBatch(capPlayer, s -> match.test(s) ? "loan" : null).get("loan").overstacked() == 65);
    check(simulateExtract(capPlayer, match, 99) == 0 && extract(capPlayer, match, 1) == 0);
    check(
        countBatch(
                    capPlayer,
                    s -> {
                      s.m_41764_(0);
                      return 1;
                    })
                .get(1)
                .total()
            == 69);
    check(count(capPlayer, s -> true) == 69);
    System.out.println(
        "PASS batch count, frozen/locked split, overstack cap, detached callback, exact debit"
            + " parity");
    forEachStack(p, s -> s.m_41764_(0));
    check(count(p, match) == 26);
    for (int i : new int[] {0, 17, 4, 5, 17}) {
      PageInventory.swap(p, d, 0, i);
      check(count(p, match) == 26);
    }
    PageInventory.swap(p, d, 4999, 0);
    check(count(p, match) == 26);
    PageInventory.swap(p, d, 0, 17);
    System.out.println(
        "PASS API v1 copied stacks, shared hotbar, scrolled rows, page 5000, matching NBT, no"
            + " double count");
    check(
        simulateExtract(p, match, 999) == 17
            && extract(p, match, 18) == 0
            && ApiRuntime.syncs == 0);
    check(count(p, match) == 26);
    check(extract(p, match, 12) == 12 && count(p, match) == 14 && ApiRuntime.syncs == 1);
    check(Storage.read(p, d, 4999, 9).m_41613_() == 5);
    check(count(p, x -> true) == 18 && simulateExtract(p, match, 100) == 5);
    check(extract(p, match, 5) == 5 && count(p, match) == 9);
    check(extract(p, match, 1) == 0 && count(p, x -> true) == 13);
    check(count(new ServerPlayer(), match) == 0);
    System.out.println(
        "PASS API v1 exact extraction, simulation, partial stacks, locked and frozen, isolated"
            + " players and sync");
    try {
      extract(p, match, 0);
      throw new AssertionError();
    } catch (IllegalArgumentException ok) {
    }
    try {
      count(p, s -> count(p, match) > 0);
      throw new AssertionError();
    } catch (IllegalStateException ok) {
    }
    var q = new ServerPlayer();
    var inv = new Failing();
    q.inv = inv;
    inv.m_6836_(9, stack(3, 64, "loan"));
    inv.m_6836_(10, stack(3, 64, "loan"));
    inv.reject = true;
    try {
      extract(q, match, 6);
      throw new AssertionError();
    } catch (IllegalStateException ok) {
      check("Injected reject".equals(ok.getMessage()));
    }
    check(count(q, match) == 6);
    try {
      extract(
          q,
          s -> {
            inv.m_6836_(9, stack(3, 64, "owned"));
            return true;
          },
          6);
      throw new AssertionError();
    } catch (ConcurrentModificationException ok) {
    }
    check(count(q, match) == 3 && count(q, x -> true) == 6);
    System.out.println(
        "PASS API v1 rollback on second write, stale tag rejection, invalid request and recursion"
            + " guard");
  }

  private static void invalidNbtCheck() {
    var p = new ServerPlayer();
    check(inspectRecoveryIssues(p).isEmpty() && p.saved.m_128456_());
    var d = PageInventory.state(p);
    var page = new net.minecraft.nbt.CompoundTag();
    page.m_128359_("9", "bad-slot");
    page.m_128405_("10", 37);
    d.m_128365_("p1", page);
    var reserve = new net.minecraft.nbt.CompoundTag();
    var tag = new net.minecraft.nbt.CompoundTag();
    tag.m_128359_("id", "minecraft:stone");
    tag.m_128405_("Units", 7);
    tag.m_128359_("Large", "broken");
    reserve.m_128365_("9", tag);
    d.m_128365_("extra1", reserve);
    var before = d.m_6426_();
    check(inspectRecoveryIssues(p).size() == 3 && before.equals(d));
    var recovered = SavedRecovery.prepare(d);
    check(recovered.pending() == 2 && before.equals(d));
    check(recovered.data().m_128469_(SavedRecovery.KEY).m_128451_("1/10") == 37);
    Storage.write(p, d, 1, 10, stack(4, 64, "ok"));
    PageInventory.swap(p, d, 1, 0);
    check(d.m_128469_(SavedRecovery.KEY).m_128461_("1/9").equals("bad-slot"));
    check(d.m_128469_(SavedRecovery.KEY).m_128451_("1/10") == 37);
    check(countBatch(p, s -> "ok").get("ok").available() == 4);
    check(inspectRecoveryIssues(p).stream().noneMatch(RecoveryIssue::blocking));
    tag.m_128359_("Large", "8");
    check(inspectRecoveryIssues(p).stream().anyMatch(i -> i.blocking() && i.count() == 8));
    try {
      snapshot(p);
      throw new AssertionError();
    } catch (IllegalStateException expected) {
      check(expected.getMessage().contains("Pending item recovery"));
    }
    System.out.println("PASS read-only inspect, malformed legacy quantity and lossless raw slot isolation");
  }

  private static void recoveryCheck() {
    var p = new ServerPlayer();
    var d = PageInventory.state(p);
    var tag = new net.minecraft.nbt.CompoundTag();
    tag.m_128359_("id", "removedmod:magic_brick");
    tag.m_128359_("variant", "missing");
    var page = new net.minecraft.nbt.CompoundTag();
    page.m_128365_("9", tag);
    d.m_128365_("p1", page);
    var prepared = SavedRecovery.prepare(d);
    check(
        prepared.pending() == 1
            && prepared.blocking() == 0
            && prepared.restored() == 0
            && page.m_128441_("9"));
    check(
        !prepared.data().m_128441_("p1") && SavedRecovery.prepare(prepared.data()).pending() == 1);
    // Unreadable hidden slot on p1 is also isolated in-place without deleting or blocking healthy items
    p.inv.m_6836_(9, stack(4, 64, "new"));
    check(count(p, s -> s.m_41783_().m_128461_("variant").equals("new")) == 4);
    check(inspectRecoveryIssues(p).size() == 1);
    check(inspectRecoveryIssues(p).get(0).source().equals("hidden_slot"));
    check(inspectRecoveryIssues(p).get(0).itemId().equals("removedmod:magic_brick"));
    check(!inspectRecoveryIssues(p).get(0).blocking());
    // Swapping moves unreadable slot into unreadableStacks vault; healthy items STILL work!
    PageInventory.swap(p, d, 1, 0);
    check(d.m_128469_(SavedRecovery.KEY).m_128469_("1/9").equals(tag));
    p.inv.m_6836_(9, stack(5, 64, "new"));
    check(snapshot(p).size() == 2); // slot 9 on p0 (now hidden, count 4) + slot 9 on p1 (live, count 5)
    check(simulateExtract(p, s -> s.m_41783_().m_128461_("variant").equals("new"), 9) == 9);
    check(extract(p, s -> s.m_41783_().m_128461_("variant").equals("new"), 3) == 3);
    check(count(p, s -> s.m_41783_().m_128461_("variant").equals("new")) == 6);
    var issues = inspectRecoveryIssues(p);
    check(issues.size() == 1 && issues.get(0).source().equals("unreadableStacks"));
    check(issues.get(0).page() == 1 && issues.get(0).slot() == 9 && !issues.get(0).blocking());
    // Overstacked item in vault is also non-blocking
    var over = new net.minecraft.nbt.CompoundTag();
    over.m_128359_("id", "minecraft:stone");
    over.m_128344_("Count", (byte) 65);
    over.m_128405_("max", 64);
    d.m_128469_(SavedRecovery.KEY).m_128365_("2/9", over);
    check(simulateExtract(p, s -> s.m_41783_().m_128461_("variant").equals("new"), 6) == 6);
    // Now simulate mod coming back BEFORE relog: entry becomes valid normal-sized -> blocks matching item!
    d.m_128469_(SavedRecovery.KEY).m_128473_("2/9");
    d.m_128469_(SavedRecovery.KEY).m_128469_("1/9").m_128344_("Count", (byte) 7);
    check(inspectRecoveryIssues(p).get(0).blocking());
    // Matching pending valid item MUST block extract to prevent false loans
    try {
      extract(p, s -> s.m_41783_().m_128461_("variant").equals("missing"), 1);
      throw new AssertionError();
    } catch (IllegalStateException expected) {
    }
    // Unrelated item extract STILL works!
    check(simulateExtract(p, s -> s.m_41783_().m_128461_("variant").equals("new"), 6) == 6);
    // Batch snapshot blocks when a valid normal-sized item is still pending relog recovery
    try {
      snapshot(p);
      throw new AssertionError();
    } catch (IllegalStateException expected) {
    }
    // Simulate relog: SavedRecovery.prepare restores the valid item to frozen recovery page once
    var ready = SavedRecovery.prepare(d.m_6426_());
    check(
        ready.pending() == 0
            && ready.blocking() == 0
            && ready.restored() == 1
            && Storage.size(ready.data()) == 6);
    check(ready.data().m_128471_("frozen5") && Storage.read(p, ready.data(), 5, 9).m_41613_() == 7);
    check(Storage.read(p, ready.data(), 5, 9).m_41783_().m_128461_("variant").equals("missing"));
    check(SavedRecovery.prepare(ready.data()).restored() == 0);
    System.out.println(
        "PASS unreadable hidden slot isolated without blocking healthy items, valid pending protected,"
            + " inspect API verified, frozen recovery once");
  }

  private static void undoCheck() {
    ServerPlayer p = new ServerPlayer();
    p.inv =
        new Inventory() {
          public ItemStack m_8020_(int i) {
            return i >= 36 ? ItemStack.f_41583_ : super.m_8020_(i);
          }
        };
    p.f_36096_.f_38839_.add(new net.minecraft.world.inventory.Slot(0));
    try {
      var field = Undo.class.getDeclaredField("last");
      field.setAccessible(true);
      @SuppressWarnings("unchecked")
      var history = (UndoHistory<ServerPlayer, ?, ?>) field.get(null);
      try (var u = Undo.start(p, true)) {
        p.inv.m_6836_(9, stack(7, 64, "loan"));
      }
      check(history.has(p));
      check(extract(p, s -> true, 8) == 0 && history.has(p));
      try (var u = Undo.start(p, true)) {
        check(extract(p, s -> true, 3) == 3);
      }
      check(!history.has(p) && count(p, s -> true) == 4);
      try (var u = Undo.start(p, true)) {
        p.inv.m_6836_(10, stack(1, 64, "new"));
      }
      check(history.has(p));
      ApiRuntime.syncs = 0;
      System.out.println(
          "PASS API v1 prevents old and in-flight undo restoring payment, keeps future undo");
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }
}
