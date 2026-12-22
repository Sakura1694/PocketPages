package dev.pages;

import static dev.pages.QuantityCheck.stack;
import static dev.pages.Regression.check;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

final class BindingCheck {

  static void run() {
    var d = new CompoundTag();
    d.m_128405_("pages", 5000);
    var s = stack(3, 64, "apple");
    var p = new ServerPlayer();
    String id = PageBindings.identity(s);
    String other = PageBindings.identity(stack(2, 64, "banana"));
    check(!id.equals(other) && PageBindings.identity(stack(18, 64, "apple")).equals(id));
    check(
        PageBindings.choices(d, 4, List.of(s, s)).size() == 1
            && PageBindings.choices(d, 4, List.of(s, s)).get(0).previous() == -1);
    check(PageBindings.target(d, id) == -1);
    Storage.write(p, d, 4999, 9, s);
    check(PageBindings.update(p, d, 4999, List.of(id), false));
    Storage.write(p, d, 4999, 9, ItemStack.f_41583_);
    d = d.m_6426_();
    check(PageBindings.target(d, id) == 4999 && Layout.candidates(d, true).contains(4999));
    check(PageBindings.choices(d, 4999, List.of(s)).isEmpty());
    check(
        PageBindings.choices(d, 1, List.of(s)).get(0).previous() == 4999
            && PageBindings.target(d, id) == 4999);
    Storage.write(p, d, 1, 9, s);
    Storage.write(p, d, 1, 10, stack(2, 64, "banana"));
    check(
        PageBindings.update(p, d, 1, List.of(id, other), false)
            && PageBindings.list(d, 4999).isEmpty());
    check(
        !PageBindings.update(p, d, 1, List.of("missing:bad"), false)
            && PageBindings.list(d, 1).size() == 2);
    check(
        !PageBindings.update(p, d, 5000, List.of(id), false)
            && !PageBindings.update(p, d, 1, Collections.nCopies(257, id), false));
    check(
        PageBindings.update(p, d, 1, List.of(other), true) && PageBindings.target(d, other) == -1);
    check(PageBindings.target(new CompoundTag(), id) == -1 && !PageFilter.hasFilter(d, 1));
    Storage.write(p, d, 1, 9, ItemStack.f_41583_);
    Storage.write(p, d, 1, 10, ItemStack.f_41583_);
    Storage.write(p, d, 0, 9, s);
    check(
        Organize.route(p, d, 0, new Directory(5000)) == 0
            && Storage.read(p, d, 1, 9).m_41613_() == 3);
    check(
        Organize.route(p, d, 1, new Directory(5000)) == 0
            && Storage.read(p, d, 1, 9).m_41613_() == 3);
    System.out.println(
        "PASS bind, skip, deduplicate, rebind, remove, invalid update, player isolation, sparse"
            + " page, reload and single-page sort");
    Storage.write(p, d, 1, 11, stack(1, 64, "a"));
    Storage.write(p, d, 1, 12, stack(1, 64, "b"));
    check(
        PageBindings.update(
            p,
            d,
            1,
            List.of(
                PageBindings.identity(stack(1, 64, "a")), PageBindings.identity(stack(1, 64, "b"))),
            false));
    for (int round = 0; round < 500; round++) {
      var plan = new Organize.Plan();
      plan.bindings = d;
      int limit = 1 + round % 9;
      int total = 0;
      for (int i = 0; i < 18 + limit; i++) {
        int page = i < 18 ? 0 : 1;
        plan.pages.add(page);
        int n = 1 + (round + i * 5) % 64;
        plan.add(stack(n, 64, i < 18 ? "a" : "b"), page == 0 ? PageDraft.bit(1) : 0, unused -> {});
        total += n;
      }
      var sorted = plan.sorted(1, CategoryRules.DEFAULT);
      int after = 0, resident = 0;
      for (int i = 0; i < sorted.size(); i++) {
        ItemStack item = sorted.get(i);
        if (item == null) continue;
        after += item.m_41613_();
        check(item.m_41613_() <= 64);
        if (item.m_41783_().m_128461_("variant").equals("b")) {
          check(i >= 18);
          resident += item.m_41613_();
        }
      }
      check(after == total && resident > 0 && sorted.get(18) != null);
    }
    var plan = new Organize.Plan();
    plan.bindings = d;
    for (int i = 0; i < 3; i++) {
      var grid = plan.grid(3, 0);
      for (int j = 0; j < 27; j++) {
        grid.include(j);
        plan.pages.add(i);
        plan.add(
            j == 0 && i < 2 ? s : ItemStack.f_41583_, i == 0 ? PageDraft.bit(1) : 0, unused -> {});
      }
    }
    var result = plan.sorted(1, CategoryRules.DEFAULT);
    check(result.get(0) == null && result.get(27).m_41613_() == 6);
    var sword = stack(1, 1, "iron_sword");
    sword.m_41784_().m_128405_("damageLimit", 250);
    var plain = sword.m_41777_();
    var tag = new CompoundTag();
    tag.m_128405_("Damage", 9);
    tag.m_128359_("Enchantments", "sharpness:5");
    tag.m_128359_("mod:affix", "keen");
    sword.m_41784_().m_128365_("tag", tag);
    var worn = sword.m_41777_();
    worn.m_41784_().m_128469_("tag").m_128405_("Damage", 135);
    var rank = sword.m_41777_();
    rank.m_41784_().m_128469_("tag").m_128359_("Enchantments", "sharpness:4");
    var affix = sword.m_41777_();
    affix.m_41784_().m_128469_("tag").m_128359_("mod:affix", "heavy");
    var caps = sword.m_41777_();
    caps.m_41784_().m_128365_("ForgeCaps", tag.m_6426_());
    Storage.write(p, d, 1, 13, sword);
    check(PageBindings.update(p, d, 1, List.of(PageBindings.identity(sword)), false));
    check(PageBindings.target(d, worn) == 1 && tag.m_128451_("Damage") == 9);
    for (var otherSword : List.of(plain, rank, affix, caps))
      check(PageBindings.target(d, otherSword) == -1);
    var batch = PageBindings.choices(d, 2, List.of(sword, worn, plain, rank, affix, caps));
    check(batch.size() == 5);
    Pages.NET.packet = null;
    var prompt = new BindingScreen(new PageBindings.Offer(0, 2, batch), null);
    prompt.m_7379_();
    check(Pages.NET.packet == null && PageBindings.target(d, sword) == 1);
    prompt.save();
    check(
        Pages.NET.packet instanceof PageFilter.Query q
            && q.action().equals("bind")
            && q.page() == 2
            && q.ids().size() == 5);
    prompt.switchMode();
    prompt.save();
    check(
        Pages.NET.packet instanceof PageFilter.Query q
            && q.action().equals("bindId")
            && q.ids().size() == 5);
    var next = new BindingScreen(new PageBindings.Offer(0, 3, batch), null);
    next.save();
    check(
        Pages.NET.packet instanceof PageFilter.Query q
            && q.action().equals("bind")
            && q.page() == 3);
    System.out.println(
        "PASS separate consecutive binding dialogs, first by ID and second default exact");
    String key = PageBindings.identity(plain), wildcard = PageBindings.broad(key);
    Storage.write(p, d, 2, 9, plain);
    check(!PageBindings.update(p, d, 2, List.of(wildcard), false, true));
    check(PageBindings.update(p, d, 2, List.of(key), false, true));
    d = d.m_6426_();
    check(PageBindings.list(d, 2).equals(List.of(wildcard)));
    for (var item : List.of(plain, rank, affix, caps)) check(PageBindings.target(d, item) == 2);
    check(PageBindings.target(d, sword) == 1 && PageBindings.target(d, worn) == 1);
    check(PageBindings.choices(d, 2, List.of(rank)).isEmpty());
    check(PageBindings.choices(d, 4, List.of(plain)).get(0).previous() == 2);
    check(PageBindings.update(p, d, 2, List.of(wildcard), true));
    check(PageBindings.target(d, rank) == -1 && PageBindings.target(d, sword) == 1);
    System.out.println(
        "PASS opt-in ID binding, exact enchantment precedence, validated samples, offer"
            + " suppression, reload and unbind");
    Client.closed = null;
    System.out.println(
        "PASS iron sword distinction: plain, enchantment level, affix, ForgeCaps, wear,"
            + " deduplicated batch, skip vs confirm");
    Layout.store(d, new Directory(1));
    check(PageBindings.target(d, id) == -1 && !d.m_128441_(PageBindings.KEY));
    System.out.println(
        "PASS 500 binding capacity and NBT variant checks, priority over exact category, merging,"
            + " deleted-page cleanup");
  }
}
