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
