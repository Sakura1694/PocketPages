package dev.pages;

import static dev.pages.QuantityCheck.stack;
import static dev.pages.Regression.check;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Exercise the shipping slot/window code. The fixture's "variant" is its stack identity. */
final class ConservationCheck {
  static void run() {
    windows();
    wideCounts();
  }

  private static Map<String,Integer> totals(ServerPlayer p, CompoundTag d) {
    Map<String,Integer> result = new TreeMap<>();
    for (int page = 0; page < Storage.size(d); page++)
      for (int i = 9; i < Rows.end(Storage.rows(d, page)); i++) {
        var s = Storage.read(p, d, page, i);
        if (s.m_41619_()) continue;
        check(s.m_41613_() <= Storage.base(s));
        String v = s.m_41783_().m_128461_("variant");
        check(s.m_41783_().m_128469_("custom").m_128461_("name").equals("箱🔒" + v));
        result.merge(v, s.m_41613_(), Integer::sum);
      }
    return result;
  }

  private static ItemStack named(int n, int cap, String v) {
    var item = stack(n, cap, v);
    var nested = new CompoundTag();
    nested.m_128359_("name", "箱🔒" + v);
    item.m_41784_().m_128365_("custom", nested);
    return item;
  }

  private static void windows() {
    var p = new ServerPlayer();
    var d = new CompoundTag();
    d.m_128405_("pages", 3);
    d.m_128405_("rows0", 20);
    d.m_128405_("rows1", 20);
    d.m_128405_("rows2", 20);
    d.m_128405_("locks1", Rows.bit(9));
    d.m_128379_("frozen2", true);
    Storage.write(p,d,0,9,named(64,64,"A"));
    Storage.write(p,d,1,9,named(1,64,"A"));
    Storage.write(p,d,1,10,named(61,64,"A"));
    Storage.write(p,d,1,11,named(3,64,"B"));
    var before = totals(p,d);
    var move = new Pages.Move(1,0,0,0,9,64,1);
    var frozen = new Pages.Move(2,0,0,0,9,64,2);
    check(!Storage.move(p,d,frozen,s -> {}).isEmpty());
    check(Storage.move(p,d,move,s -> {}).isEmpty());
    check(!Storage.move(p,d,move,s -> {}).isEmpty());
    check(Storage.read(p,d,1,9).m_41613_()==1 && Storage.read(p,d,1,10).m_41613_()==64);
    check(Storage.read(p,d,1,11).m_41613_()==3 && Storage.read(p,d,1,12).m_41613_()==61);
    check(totals(p,d).equals(before));
    var random = new Random(20261227L);
    for (int page=0;page<2;page++) for(int i=13;i<189;i++) {
      int cap = new int[]{1,16,64}[random.nextInt(3)];
      if (random.nextBoolean()) Storage.write(p,d,page,i,named(1+random.nextInt(cap),cap,cap+"-"+random.nextInt(5)));
    }
    before = totals(p,d);
    int moved = 0;
    for (int n=0;n<250;n++) {
      int page=random.nextInt(2);
      int offset=random.nextInt(18);
      PageInventory.swap(p,d,page,offset);
      int slot=9+random.nextInt(27);
      int amount=p.inv.m_8020_(slot).m_41613_();
      var req=new Pages.Move(3+n,0,page,offset,slot,amount,1-page);
      if (Storage.move(p,d,req,s -> {}).isEmpty()) moved++;
      check(!Storage.move(p,d,req,s -> {}).isEmpty());
      d=d.m_6426_();
      check(before.equals(totals(p,d)));
    }
    check(moved>50);
    System.out.println("PASS 250 seeded page/row/transfer rounds, " + moved
        + " moves, immediate replays, locks, freeze, variant/NBT conservation");
  }

  private static void wideCounts() {
    List<String> failures = new ArrayList<>();
    for (int n : new int[]{65,127,128,130,255,256,257,1025}) {
      var p = new ServerPlayer();
      var d = new CompoundTag();
      p.inv.m_6836_(9,named(6,64,"first"));
      p.inv.m_6836_(35,named(n,64,"last"));
      var original=d.m_6426_();
      PageInventory.swap(p,d,1,0);
      if (n>127 && (!original.equals(d) || p.inv.m_8020_(9).m_41613_()!=6))
        failures.add("non-atomic swap "+n);
      PageInventory.swap(p,d,0,0);
      int got=p.inv.m_8020_(35).m_41613_();
      if (got!=n) failures.add(n+" -> "+got);
    }
    for (long n : new long[]{257, 4294967297L, -255}) {
      var raw = named(1,64,"wide").m_41739_(new CompoundTag());
      raw.m_128356_("Count",n);
      var page = new CompoundTag();
      page.m_128365_("9",raw);
      var d = new CompoundTag();
      d.m_128365_("p1",page);
      var prepared = SavedRecovery.prepare(d);
      if (!prepared.data().m_128469_(SavedRecovery.KEY).m_128469_("1/9").equals(raw))
        failures.add("unisolated raw Count="+n);
      PageInventory.dropSavedPages(d,x->false,x->failures.add("partial death drop "+n));
      if (!d.m_128469_("p1").m_128469_("9").equals(raw)) failures.add("lost raw "+n);
    }
    if (!failures.isEmpty()) throw new AssertionError(failures);
    System.out.println("PASS byte limits, wide/negative NBT, swap atomicity, death preservation");
  }
}
