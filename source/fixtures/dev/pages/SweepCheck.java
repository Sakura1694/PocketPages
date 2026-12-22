package dev.pages;

import static dev.pages.Regression.check;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

class SweepCheck {
  static Operations.Request swipe(int[] cells, int... checks) {
    return new Operations.Request(0, "sweep", 0, 0, cells, checks, 1);
  }

  static void split() {
    ServerPlayer p = new ServerPlayer();
    CompoundTag d = new CompoundTag();
    d.m_128405_("rows0", 20);
    int[] targets = {9, 10, 11, 42, 46, 58, 73, 88, 102, 188};
    SplitPlan expected = new SplitPlan(64, 64);
    ItemStack held = new ItemStack(64);
    p.f_36096_.cursor = held;
    Storage.write(p, d, 0, 102, new ItemStack(62));
    for (int i : targets) expected.add(i, Storage.read(p, d, 0, i).m_41613_());
    var request = new ShelfOps.Request(1, 0, 0, false, targets);
    d.m_128405_(Rows.lockKey(0, 188), Rows.bit(188));
    check(!request.split(p, d, held));
    check(held.m_41613_() == 64 && Storage.read(p, d, 0, 9).m_41619_());
    d.m_128405_(Rows.lockKey(0, 188), 0);
    check(request.split(p, d, held));
    check(expected.remainder() == 8 && held.m_41613_() == 8);
    for (int id : targets) check(Storage.read(p, d, 0, id).m_41613_() == expected.count(id));
    check(new ShelfOps.Request(1, 0, 0, false, new int[] {9, 188}).split(p, d, held));
    check(p.f_36096_.cursor.m_41619_() && Storage.read(p, d, 0, 188).m_41613_() == 10);
    System.out.println(
        "PASS server split matches preview on visible and hidden cells, partial stack, zero"
            + " remainder, locked-cell rejection");
  }

  static Operations.Request belt(int[] cells, int... checks) {
    return new Operations.Request(0, "sweep", 0, 0, cells, checks, 0);
  }

  static void hotbar() {
    for (int first : new int[] {0, 8, 17}) {
      ServerPlayer p = new ServerPlayer();
      CompoundTag d = new CompoundTag();
      d.m_128405_("rows0", 20);
      d.m_128405_("first0", first);
      int[] ids = new int[9], checks = new int[9], bar = new int[9];
      for (int i = 0; i < 9; i++) {
        bar[i] = i;
        ids[i] = 9 + 20 * i;
        checks[i] = 64;
        Storage.write(p, d, 0, ids[i], new ItemStack(64));
      }
      check(Sweep.apply(p, d, null, belt(ids, checks)).contains("576"));
      for (int i = 0; i < 9; i++)
        check(p.inv.m_8020_(i).m_41613_() == 64 && Storage.read(p, d, 0, ids[i]).m_41619_());
      Storage.write(p, d, 0, 188, new ItemStack(10));
      check(Sweep.apply(p, d, null, belt(new int[] {188}, 10)).contains("空间"));
      check(Storage.read(p, d, 0, 188).m_41613_() == 10);
      d.m_128405_(Rows.lockKey(0, 9), Rows.bit(9));
      check(Sweep.apply(p, d, null, belt(bar, checks)).contains("576"));
      check(Storage.read(p, d, 0, 9).m_41619_());
      check(Storage.read(p, d, 0, 188).m_41613_() == 64);
      int sum = 0;
      for (int i = 0; i < 189; i++) sum += Storage.read(p, d, 0, i).m_41613_();
      check(sum == 586);
      for (int i = 0; i < 9; i++) check(p.inv.m_8020_(i).m_41619_());
      check(Sweep.apply(p, d, null, belt(new int[] {0, 10}, 1, 64)).contains("无效"));
      d.m_128379_("frozen0", true);
      check(Sweep.apply(p, d, null, belt(new int[] {188}, 64)).contains("锁定"));
      d.m_128379_("frozen0", false);
      Storage.write(p, d, 0, 0, new ItemStack(11));
      Storage.write(p, d, 0, 8, new ItemStack(15));
      BoxGrid box = new BoxGrid(List.of(new Slot(0)));
      check(Sweep.apply(p, d, box, swipe(new int[] {0, 8}, 11, 15)).contains("26"));
      check(box.slot(256).stack.m_41613_() == 26);
    }
    System.out.println(
        "PASS hotbar 1-9 both directions, full bar, locks, mixed sources, three scroll positions,"
            + " hotbar to chest");
  }

  static void crafting() {
    ServerPlayer p = new ServerPlayer();
    CompoundTag data = new CompoundTag();
    data.m_128405_("rows0", 20);
    CraftingMenu bench = new CraftingMenu();
    p.f_36096_ = bench;
    ResultSlot result = new ResultSlot();
    bench.f_38839_.add(result);
    CraftingContainer container = new CraftingContainer() {};
    for (int i = 0; i < 9; i++) {
      Slot slot = new Slot(i == 0 ? 62 : i == 1 ? 0 : 64);
      slot.f_40218_ = container;
      slot.index = i;
      bench.f_38839_.add(slot);
    }
    for (int i = 0; i < 9; i++) {
      Slot slot = new Slot(0);
      slot.f_40218_ = p.inv;
      slot.index = i;
      bench.f_38839_.add(slot);
    }
    check(Workbench.matches(bench) && Workbench.targets(p).size() == 18);
    Storage.write(p, data, 0, 9, new ItemStack(12));
    Storage.write(p, data, 0, 188, new ItemStack(64));
    var request = swipe(new int[] {9, 188}, 12, 64);
    bench.f_38839_.get(2).reject = true;
    check(Sweep.apply(p, data, null, request).contains("恢复原位"));
    check(
        bench.f_38839_.get(1).stack.m_41613_() == 62
            && Storage.read(p, data, 0, 188).m_41613_() == 64);
    bench.f_38839_.get(2).reject = false;
    check(Sweep.apply(p, data, null, request).contains("76"));
    for (int i = 1; i <= 9; i++) check(bench.f_38839_.get(i).stack.m_41613_() == 64);
    check(bench.f_38839_.get(10).stack.m_41613_() == 10 && result.stack.m_41613_() == 1);
    check(Storage.read(p, data, 0, 188).m_41619_() && Storage.read(p, data, 0, 9).m_41619_());
    check(Sweep.apply(p, data, null, swipe(new int[] {256}, 1)).contains("展开页"));
    System.out.println(
        "PASS workbench input priority, nine slots, output exclusion, hotbar overflow, hidden rows"
            + " and rejected writes");
  }

  static void run() {
    crafting();
    hotbar();
    split();
    ServerPlayer p = new ServerPlayer();
    CompoundTag d = new CompoundTag();
    d.m_128405_("rows0", 20);
    Storage.write(p, d, 0, 9, new ItemStack(10));
    Storage.write(p, d, 0, 100, new ItemStack(30));
    Storage.write(p, d, 0, 101, new ItemStack(20));
    d.m_128405_(Rows.lockKey(0, 101), Rows.bit(101));
    BoxGrid box = new BoxGrid(List.of(new Slot(60), new Slot(0), new Slot(0)));
    box.slot(258).locked = true;
    var store = swipe(new int[] {9, 100, 101}, 10, 30, 20);
    box.slot(257).reject = true;
    check(Sweep.apply(p, d, box, store).contains("恢复原位"));
    check(box.slot(256).stack.m_41613_() == 60 && Storage.read(p, d, 0, 100).m_41613_() == 30);
    box.slot(257).reject = false;
    check(Sweep.apply(p, d, box, store).contains("40"));
    check(box.slot(256).stack.m_41613_() == 64 && box.slot(257).stack.m_41613_() == 36);
    check(Storage.read(p, d, 0, 9).m_41619_() && Storage.read(p, d, 0, 100).m_41619_());
    check(Storage.read(p, d, 0, 101).m_41613_() == 20);
    Storage.write(p, d, 0, 100, new ItemStack(45));
    check(Sweep.apply(p, d, box, store).contains("变化"));
    check(Sweep.apply(p, d, box, swipe(new int[] {100}, 45)).contains("28"));
    check(Storage.read(p, d, 0, 100).m_41613_() == 17 && box.slot(258).stack.m_41619_());
    check(Sweep.apply(p, d, box, swipe(new int[] {256, 257}, 64, 64)).contains("128"));
    check(box.slot(256).stack.m_41619_() && box.slot(257).stack.m_41619_());
    int sum = 0;
    for (int i = 9; i < 189; i++) sum += Storage.read(p, d, 0, i).m_41613_();
    check(sum == 165 && Storage.read(p, d, 0, 101).m_41613_() == 20);
    check(Sweep.apply(p, d, box, swipe(new int[] {9, 9}, 64, 64)).contains("无效"));
    System.out.println(
        "PASS two-way sweep on simulated slots, visible and hidden cells, locked slots, stale"
            + " checks, partial capacity, rollback");
  }
}
