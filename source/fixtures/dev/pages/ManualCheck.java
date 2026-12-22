package dev.pages;

import static dev.pages.QuantityCheck.stack;
import static dev.pages.Regression.check;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

final class ManualCheck {
  static void run() {
    var p = new ServerPlayer();
    var d = new CompoundTag();
    d.m_128405_("pages", 5);
    d.m_128405_("rows1", 20);
    var s = stack(16, 64, "apple");
    var menu = p.f_36096_;
    p.inv.m_6836_(9, s);
    var watch = ManualMoves.start(p, d);
    watch.visible(9);
    menu.cursor = s;
    p.inv.m_6836_(9, ItemStack.f_41583_);
    check(watch.finish().isEmpty());

    d.m_128405_("active", 1);
    watch = ManualMoves.start(p, d);
    check(watch.finish().isEmpty());
    watch = ManualMoves.start(p, d);
    watch.visible(10);
    p.inv.m_6836_(10, s.m_255036_(1));
    s.m_41774_(1);
    var gained = watch.finish();
    check(gained.size() == 1 && gained.get(1).size() == 1);
    watch = ManualMoves.start(p, d);
    watch.visible(10);
    p.inv.m_8020_(10).m_41764_(2);
    s.m_41774_(1);
    check(watch.finish().containsKey(1));
    watch = ManualMoves.start(p, d);
    var drag = new ShelfOps.Request(1, 0, 1, false, new int[] {45, 46, 47});
    check(drag.split(p, d, s));
    var result = watch.finish();
    check(result.get(1).size() == 3);
    var entries = PageBindings.choices(d, 1, result.get(1));
    check(entries.size() == 1);
    var samePage = new PageBindings.Offer(0, 1, entries);
    var queue = new ArrayDeque<PageBindings.Offer>();
    queue.add(samePage);
    queue.add(new PageBindings.Offer(0, 2, entries));
    check(BindingScreen.combine(samePage, queue).choices().size() == 1 && queue.size() == 1);
    watch = ManualMoves.start(p, d);
    check(BagIntake.fromCursor(p, d) == 2);
    check(watch.finish().containsKey(1));
    check(p.f_36096_.cursor.m_41619_());
    System.out.println(
        "PASS ordinary cursor, partial right click, merged stack, hidden-row drag, current-page"
            + " button after turn and grouped prompts");
    p.inv.m_6836_(9, stack(1, 1, "blade"));
    watch = ManualMoves.start(p, d);
    watch.visible(9);
    menu.cursor = p.inv.m_8020_(9);
    p.inv.m_6836_(9, ItemStack.f_41583_);
    check(watch.finish().isEmpty());
    d.m_128405_("active", 2);
    d.m_128405_("active", 3);
    watch = ManualMoves.start(p, d);
    watch.visible(10);
    var swap = p.inv.m_8020_(10);
    p.inv.m_6836_(10, menu.cursor);
    menu.cursor = swap;
    check(watch.finish().containsKey(3));
    watch = ManualMoves.start(p, d);
    check(BagIntake.fromCursor(p, d) > 0 && watch.finish().isEmpty());
    watch = ManualMoves.start(p, d);
    watch.visible(10);
    p.inv.m_6836_(7, p.inv.m_8020_(10));
    p.inv.m_6836_(10, ItemStack.f_41583_);
    check(watch.finish().isEmpty());
    d.m_128405_("active", 4);
    watch = ManualMoves.start(p, d);
    check(BagIntake.fromBar(p, d, 7, p.inv.m_8020_(7)) == 1 && watch.finish().isEmpty());
    System.out.println("PASS direct swaps across multiple turns, no same-page or hotbar prompts");
    p.f_36096_ = new AbstractContainerMenu();
    p.f_36096_.f_38840_ = 5;
    for (int i = 0; i < 54; i++) {
      watch = ManualMoves.start(p, d);
      Storage.write(p, d, i % 3, 9 + i % 18, stack(1, 64, "glass"));
      check(watch.finish().isEmpty());
    }
    watch = ManualMoves.start(p, d);
    p.f_36096_.cursor = stack(3, 64, "chest");
    check(watch.finish().isEmpty());
    d.m_128405_("active", 2);
    watch = ManualMoves.start(p, d);
    Storage.write(p, d, 2, 9, p.f_36096_.cursor);
    p.f_36096_.cursor = ItemStack.f_41583_;
    check(watch.finish().isEmpty());
    watch = ManualMoves.start(p, d);
    watch.visible(9);
    p.f_36096_.cursor = p.inv.m_8020_(9);
    p.inv.m_6836_(9, ItemStack.f_41583_);
    check(watch.finish().isEmpty());
    watch = ManualMoves.start(p, d);
    Storage.write(p, d, 3, 9, p.f_36096_.cursor);
    p.f_36096_.cursor = ItemStack.f_41583_;
    check(watch.finish().containsKey(3));
    ManualMoves.clear(p);
    System.out.println(
        "PASS 54 off-page arrivals and chest cursor excluded, direct page-to-page deposit still"
            + " detected with chest open");
  }
}
