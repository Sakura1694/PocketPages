package dev.pages;

import static dev.pages.QuantityCheck.stack;
import static dev.pages.Regression.check;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

final class DepositCheck {
  static Pages.Move req(int n) {
    return new Pages.Move(42, 0, 1, 17, -1, n, 1);
  }

  static void run() {
    var p = new ServerPlayer();
    var d = new CompoundTag();
    d.m_128405_("pages", 3);
    d.m_128405_("active", 1);
    d.m_128405_("rows1", 20);
    d.m_128405_("first1", 17);
    var calls = new ArrayList<ItemStack>();
    Storage.write(p, d, 1, 9, stack(60, 64, "apple"));
    Storage.write(p, d, 1, 163, stack(62, 64, "apple"));
    p.f_36096_.cursor = stack(12, 64, "apple");
    check(Storage.move(p, d, req(12), calls::add).isEmpty());
    check(
        Storage.read(p, d, 1, 9).m_41613_() == 64
            && Storage.read(p, d, 1, 163).m_41613_() == 64
            && Storage.read(p, d, 1, 10).m_41613_() == 6
            && p.f_36096_.cursor.m_41619_()
            && calls.isEmpty());
    for (int i = 9; i < 189; i++) Storage.write(p, d, 1, i, stack(64, 64, "stone"));
    Storage.write(p, d, 1, 188, stack(62, 64, "apple"));
    p.f_36096_.cursor = stack(10, 64, "apple");
    d.m_128379_("frozen1", true);
    check(!Storage.move(p, d, req(10), calls::add).isEmpty());
    d.m_128379_("frozen1", false);
    d.m_128405_(Rows.lockKey(1, 188), Rows.bit(188));
    check(!Storage.move(p, d, req(10), calls::add).isEmpty());
    d.m_128473_(Rows.lockKey(1, 188));
    var allow = new ListTag();
    allow.add(StringTag.m_129297_("test:other"));
    d.m_128365_("allow1", allow);
    check(BagIntake.fromCursor(p, d) == 0);
    d.m_128473_("allow1");
    check(!Storage.move(p, d, new Pages.Move(0, 0, 1, 16, -1, 10, 1), calls::add).isEmpty());
    check(Storage.move(p, d, req(10), calls::add).isEmpty());
    check(p.f_36096_.cursor.m_41613_() == 8 && Storage.read(p, d, 1, 188).m_41613_() == 64);
    check(
        !Storage.move(p, d, req(10), calls::add).isEmpty()
            && !Storage.move(p, d, req(8), calls::add).isEmpty());
    check(
        Storage.read(p, d, 0, 9).m_41619_()
            && Storage.read(p, d, 2, 9).m_41619_()
            && p.inv.m_8020_(0).m_41619_()
            && calls.isEmpty());
    check(Storage.move(p, d, new Pages.Move(0, 0, 1, 17, -1, 8, 2), calls::add).isEmpty());
    check(
        calls.size() == 1
            && calls.get(0).m_41613_() == 8
            && p.f_36096_.cursor.m_41619_()
            && Storage.read(p, d, 2, 9).m_41613_() == 8);
    check(
        !Storage.move(p, d, new Pages.Move(0, 0, 1, 17, 9, 64, 1), calls::add).isEmpty()
            && calls.size() == 1);
    check(
        Storage.move(p, d, new Pages.Move(0, 0, 1, 17, 9, 64, 0), calls::add).isEmpty()
            && calls.size() == 2);
    System.out.println(
        "PASS current page visible/hidden merge, partial and full, no spill, stale, locks,"
            + " whitelist; prompts only on successful cross-page transfers");
    var reject =
        new InventoryMenu() {
          @Override
          public void m_142503_(ItemStack held) {}
        };
    p.f_36095_ = reject;
    p.f_36096_ = reject;
    reject.cursor = stack(4, 64, "apple");
    Storage.write(p, d, 1, 9, stack(63, 64, "apple"));
    check(!Storage.move(p, d, req(4), calls::add).isEmpty());
    check(
        Storage.read(p, d, 1, 9).m_41613_() == 63
            && Storage.read(p, d, 1, 162).m_41619_()
            && reject.cursor.m_41613_() == 4);
    System.out.println("PASS rejected cursor write rolls back all current-page changes");
  }
}
