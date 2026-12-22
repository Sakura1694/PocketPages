package dev.pages;

import static dev.pages.QuantityCheck.stack;
import static dev.pages.Regression.check;

import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

final class IntakeCheck {
  static void fill(ServerPlayer p, int n) {
    for (int i = 0; i < n; i++) p.inv.m_6836_(i, stack(64, 64, "stone"));
  }

  static void pickup() {
    for (boolean auto : new boolean[] {false, true}) {
      var p = new ServerPlayer();
      var d = new CompoundTag();
      d.m_128405_("pages", 3);
      d.m_128405_("active", 1);
      var allow = new ListTag();
      allow.add(StringTag.m_129297_("test:sample"));
      d.m_128365_("allow2", allow);
      d.m_128379_("hasFilter", true);
      Storage.write(p, d, 1, 9, stack(16, 64, "apple"));
      p.inv.m_6836_(7, stack(60, 64, "apple"));
      var first = stack(7, 64, "apple");
      check(BagIntake.receive(p, d, first, true, auto, true));
      check(
          first.m_41619_()
              && p.inv.m_8020_(7).m_41613_() == 64
              && p.inv.m_8020_(0).m_41613_() == 3);
      check(Storage.read(p, d, 1, 9).m_41613_() == 16 && Storage.read(p, d, 2, 9).m_41619_());
      fill(p, 9);
      var second = stack(8, 64, "apple");
      check(BagIntake.receive(p, d, second, true, auto, true));
      check(Storage.read(p, d, 1, 9).m_41613_() == (auto ? 16 : 24));
      check(Storage.read(p, d, 2, 9).m_41613_() == (auto ? 8 : 0));
      GroundPickup.remember(p, second);
      check(!GroundPickup.claim(p, second.m_41777_()));
      check(GroundPickup.claim(p, second) && !GroundPickup.claim(p, second));
      GroundPickup.remember(p, second);
      p.f_19797_++;
      check(!GroundPickup.claim(p, second));
    }
    System.out.println(
        "PASS ground-only identity and expiry, both pickup modes, hotbar merge and empty before"
            + " bag, current page vs whitelist route");
  }

  static void mode() {
    var first = new ServerPlayer();
    check(!GroundPickup.auto(first));
    GroundPickup.configure(first, true);
    var next = new ServerPlayer();
    check(!GroundPickup.auto(next));
    next.saved = first.saved.m_6426_();
    check(GroundPickup.auto(next));
    GroundPickup.configure(next, false);
    check(GroundPickup.auto(first) && !GroundPickup.auto(next));
    for (boolean auto : new boolean[] {false, true}) {
      var p = new ServerPlayer();
      var d = new CompoundTag();
      d.m_128365_(CategoryRules.KEY, new CompoundTag());
      var dir = new Directory(3);
      dir.assign(2, 3, new PageDraft.Entry("sorted", PageDraft.bit(1), 3));
      Layout.store(d, dir);
      d.m_128405_("active", 1);
      fill(p, 9);
      check(BagIntake.receive(p, d, stack(3, 64, "incoming"), true, auto, true));
      check(Storage.read(p, d, auto ? 2 : 1, 9).m_41613_() == 3);
      check(Storage.read(p, d, auto ? 1 : 2, 9).m_41619_());
    }
    System.out.println(
        "PASS per-player mode save/reload and isolation, auto category page vs active page with"
            + " identical settings");
  }

  static void spill() {
    for (int first : new int[] {0, 8, 17}) {
      var d = new CompoundTag();
      d.m_128405_("pages", 2);
      d.m_128405_("rows0", 20);
      d.m_128405_("first0", first);
      var p = new ServerPlayer();
      fill(p, 36);
      for (int n = 0; n < 180; n++) {
        var water = stack(1, 1, "water");
        check(BagIntake.receive(p, d, water, false, true, false));
        check(water.m_41619_());
      }
      var surplus = stack(1, 1, "water");
      check(!BagIntake.receive(p, d, surplus, false, true, false) && surplus.m_41613_() == 1);
      int bottles = 0;
      for (int page = 0; page < 2; page++) {
        for (int id = 9; id < Rows.end(Storage.rows(d, page)); id++) {
          var s = Storage.read(p, d, page, id);
          if (Storage.slot(d, page, id) >= 0) check(s.m_41613_() == 64);
          else {
            check(s.m_41613_() == 1 && s.m_41783_().m_128461_("variant").equals("water"));
            bottles++;
          }
        }
      }
      check(bottles == 180 && Storage.first(d, 0) == first);
    }
    System.out.println(
        "PASS 540 individual bottle insertions, hidden rows and second page, no visible changes,"
            + " true full rejection and exact NBT");
    var p = new ServerPlayer();
    var d = new CompoundTag();
    d.m_128405_("pages", 4);
    fill(p, 36);
    d.m_128379_("frozen1", true);
    var filter = new ListTag();
    filter.add(StringTag.m_129297_("test:other"));
    d.m_128365_("allow2", filter);
    d.m_128405_("locks3", Rows.bit(9));
    for (int i = 11; i < 36; i++) Storage.write(p, d, 3, i, stack(64, 64, "other"));
    Storage.write(p, d, 3, 10, stack(60, 64, "iron"));
    var result = stack(9, 64, "iron");
    check(!BagIntake.receive(p, d, result, false, true, false) && result.m_41613_() == 9);
    check(BagIntake.receive(p, d, result, false, true, true) && result.m_41613_() == 5);
    check(Storage.read(p, d, 3, 10).m_41613_() == 64 && Storage.read(p, d, 3, 9).m_41619_());
    check(!BagIntake.receive(p, d, result, true, false, true) && result.m_41613_() == 5);
    Storage.write(p, d, 3, 12, ItemStack.f_41583_);
    check(Sweep.apply(p, d, null, SweepCheck.belt(new int[] {0}, 64)).contains("64"));
    check(p.inv.m_8020_(0).m_41619_() && Storage.read(p, d, 3, 12).m_41613_() == 64);
    System.out.println(
        "PASS partial shift and atomic returns, locks, frozen page, whitelist, hotbar to other"
            + " page, full pickup leaves remainder");
  }

  static final class Furnace extends AbstractContainerMenu implements FurnaceRoute {
    public int pocketpages$target(ItemStack s) {
      return switch (s.m_41783_().m_128461_("variant")) {
        case "ore" -> 0;
        case "coal" -> 1;
        default -> -1;
      };
    }
  }

  static void menus() {
    for (int prefix : new int[] {1, 2, 3, 4, 5, 9, 10, 27, 54}) {
      var p = new ServerPlayer();
      fill(p, 36);
      var m = new AbstractContainerMenu();
      for (int i = 0; i < prefix; i++) m.f_38839_.add(new Slot(1));
      for (int i = 0; i < 36; i++) {
        Slot cell = new Slot(0);
        cell.index = (i + 9) % 36;
        cell.f_40218_ = p.inv;
        m.f_38839_.add(cell);
      }
      var source = new ItemStack(32);
      check(Overflow.recipient(m, source, prefix, prefix + 36) == p.inv);
      check(Overflow.recipient(m, source, prefix, prefix + 27) == p.inv);
      check(Overflow.recipient(m, source, 0, prefix) == null);
      check(Overflow.recipient(m, source, prefix + 27, prefix + 36) == null);
      check(Overflow.recipient(m, p.inv.m_8020_(10), prefix, prefix + 36) == null);
      m.m_38853_(prefix).index = 10;
      check(Overflow.recipient(m, source, prefix, prefix + 36) == null);
    }
    System.out.println(
        "PASS nine menu layouts, main and combined ranges, hotbar-only and non-player destinations"
            + " excluded");
    var p = new ServerPlayer();
    var d = new CompoundTag();
    d.m_128405_("rows0", 20);
    var furnace = new Furnace();
    furnace.f_38840_ = 1;
    p.f_36096_ = furnace;
    for (int i = 0; i < 3; i++) furnace.f_38839_.add(new Slot(0));
    furnace.m_38853_(2).stack = stack(6, 64, "ingot");
    Storage.write(p, d, 0, 180, stack(32, 64, "ore"));
    Storage.write(p, d, 0, 181, stack(4, 64, "coal"));
    Storage.write(p, d, 0, 182, stack(6, 64, "wrong"));
    check(
        Sweep.apply(p, d, null, SweepCheck.swipe(new int[] {180, 181, 182}, 32, 4, 6))
            .contains("36"));
    check(
        furnace.m_38853_(0).stack.m_41613_() == 32
            && furnace.m_38853_(1).stack.m_41613_() == 4
            && furnace.m_38853_(2).stack.m_41613_() == 6);
    check(Storage.read(p, d, 0, 182).m_41613_() == 6);
    for (AbstractContainerMenu m :
        new AbstractContainerMenu[] {
          new HopperMenu(), new BrewingStandMenu(), new DispenserMenu()
        }) {
      m.f_38840_ = 1;
      p.f_36096_ = m;
      for (int i = 0; i < MachineSlots.inputs(m); i++) m.f_38839_.add(new Slot(0));
      Storage.write(p, d, 0, 188, stack(4, 64, "feed"));
      check(Sweep.apply(p, d, null, SweepCheck.swipe(new int[] {188}, 4)).contains("4"));
      check(m.m_38853_(m instanceof BrewingStandMenu ? 4 : 0).m_7993_().m_41613_() == 4);
    }
    System.out.println(
        "PASS expanded Shift sweep to inputs and fuel only, rejected materials stay, brewing,"
            + " hopper, dispenser routing");
  }

  static void run() {
    pickup();
    mode();
    var otherPage = new Directory(2);
    otherPage.assign(1, 2, new PageDraft.Entry("other", PageDraft.bit(2), 3));
    var options =
        Intake.destinations(otherPage, new java.util.TreeSet<>(java.util.Set.of(0)), 0, 1, 1);
    var changes =
        Intake.plan(otherPage, options, 1, 8, (page, index, merge) -> page == 1 && !merge ? 64 : 0);
    check(changes.size() == 1 && changes.get(0).page() == 1 && changes.get(0).amount() == 8);
    System.out.println(
        "PASS container take falls back to nonmatching priority page after general storage fills");
    spill();
    menus();
  }
}
