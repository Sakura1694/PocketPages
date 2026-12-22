package dev.pages;

import static dev.pages.Regression.check;

import java.util.List;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

class QuantityCheck {
  static ItemStack stack(int n, int cap, String name) {
    var s = new ItemStack(n);
    s.m_41784_().m_128405_("cap", cap);
    s.m_41784_().m_128359_("variant", name);
    return s;
  }

  static void run() {
    check(StackSize.parse("000000000000000000000065") == 65);
    check(StackSize.parse("12345678901234") == 12345678901234L);
    check(StackSize.parse("9".repeat(5000)) == Long.MAX_VALUE);
    check(StackSize.parse("9".repeat(5000) + "?") == 0);
    for (int cap : new int[] {1, 16, 64})
      for (int first : new int[] {0, 8, 17})
        for (int source : new int[] {0, 11, 73, 180}) {
          for (int qty :
              new int[] {1, cap, cap + 1, cap * 31 + 1, cap * 180, cap * 360, cap * 360 + 2}) {
            var d = new CompoundTag();
            d.m_128405_("pages", 2);
            d.m_128405_("active", 1);
            d.m_128405_("rows0", 20);
            d.m_128405_("rows1", 20);
            d.m_128405_("first1", first);
            var p = new ServerPlayer();
            ItemStack original = stack(1, cap, "keep");
            int cell = source >= 73 ? source - 64 : source == 0 ? 0 : Rows.logical(source, first);
            Storage.write(p, d, 1, cell, original);
            var before = d.m_6426_();
            String issue = QuantityEdit.apply(p, d, source, original, qty, null);
            boolean fits = qty <= cap * (source == 0 ? 361 : 360);
            if (issue.isEmpty() != fits)
              throw new AssertionError("qty " + qty + " source " + source + " issue " + issue);
            if (!fits) check(before.equals(d));
            int total = p.inv.m_8020_(0).m_41613_();
            for (int page = 0; page < 2; page++)
              for (int i = 9; i < 189; i++) {
                var at = Storage.read(p, d, page, i);
                if (at.m_41619_()) continue;
                check(at.m_41613_() <= cap && "keep".equals(at.m_41783_().m_128461_("variant")));
                total += at.m_41613_();
              }
            check(total == (fits ? qty : 1));
          }
        }
    System.out.println(
        "PASS 252 quantity edits: limits 1/16/64, hotbar, visible and offscreen rows, cross-page"
            + " totals, overflow refusal, NBT preservation");
    var data = new CompoundTag();
    data.m_128405_("pages", 4);
    data.m_128379_("frozen1", true);
    data.m_128405_("locks0", Rows.bit(10));
    ListTag allow = new ListTag();
    allow.add(StringTag.m_129297_("test:other"));
    data.m_128365_("allow2", allow);
    var p = new ServerPlayer();
    ItemStack original = stack(20, 64, "a");
    Storage.write(p, data, 0, 9, original);
    Storage.write(p, data, 0, 11, stack(13, 64, "b"));
    Storage.write(p, data, 0, 13, stack(61, 64, "a"));
    check(QuantityEdit.apply(p, data, 9, original, 66, null).isEmpty());
    check(
        p.inv.m_8020_(9).m_41613_() == 64
            && p.inv.m_8020_(13).m_41613_() == 63
            && p.inv.m_8020_(12).m_41619_());
    check(QuantityEdit.apply(p, data, 9, p.inv.m_8020_(9), 64 * 25 + 8, null).isEmpty());
    check(p.inv.m_8020_(10).m_41619_() && p.inv.m_8020_(11).m_41613_() == 13);
    check(
        !Storage.occupied(p, data, 1)
            && !Storage.occupied(p, data, 2)
            && Storage.read(p, data, 3, 9).m_41613_() == 64
            && Storage.read(p, data, 3, 10).m_41613_() == 7);
    var unchanged = data.m_6426_();
    check(
        !QuantityEdit.apply(p, data, 9, p.inv.m_8020_(9), Long.MAX_VALUE, null).isEmpty()
            && unchanged.equals(data));
    System.out.println(
        "PASS merging compatible variants first, skip locks, frozen pages and whitelist mismatch,"
            + " huge decimal refusal");
    var a = new Slot(20);
    var b = new Slot(0);
    var c = new Slot(0);
    var e = new Slot(0);
    var grid = new BoxGrid(List.of(a, b, c, e));
    b.locked = true;
    c.cap = 16;
    e.reject = true;
    check(!QuantityEdit.apply(p, data, 256, a.stack, 100, grid).isEmpty());
    check(
        a.stack.m_41613_() == 20 && b.stack.m_41619_() && c.stack.m_41619_() && e.stack.m_41619_());
    e.reject = false;
    check(QuantityEdit.apply(p, data, 256, a.stack, 100, grid).isEmpty());
    check(
        a.stack.m_41613_() == 64
            && b.stack.m_41619_()
            && c.stack.m_41613_() == 16
            && e.stack.m_41613_() == 20);
    check(
        !QuantityEdit.apply(p, data, 256, a.stack, 110, grid).isEmpty()
            && e.stack.m_41613_() == 20);
    var gearPlayer = new ServerPlayer();
    for (int i = 0; i < 46; i++) gearPlayer.f_36095_.f_38839_.add(new Slot(0));
    var gear = gearPlayer.f_36095_.m_38853_(5);
    gear.index = 39;
    gear.cap = 1;
    gear.stack = stack(1, 1, "helmet");
    check(QuantityEdit.apply(gearPlayer, new CompoundTag(), 39, gear.stack, 3, null).isEmpty());
    check(
        gear.stack.m_41613_() == 1
            && gearPlayer.inv.m_8020_(9).m_41613_() == 1
            && gearPlayer.inv.m_8020_(10).m_41613_() == 1);
    System.out.println(
        "PASS equipment overflow into bag, restricted container space, per-slot limits, rollback"
            + " after refused write");
  }
}
