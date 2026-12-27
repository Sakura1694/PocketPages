package dev.pages;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import static dev.pages.Regression.check;
import static dev.pages.QuantityCheck.stack;

final class PageSortCheck {
  static void run() {
    CompoundTag d = new CompoundTag();
    d.m_128405_("pages", 3);
    d.m_128405_("mode", 1);
    Organize.saveOrder(d, 1, false, 7);
    Organize.saveOrder(d, 2, false, 13);
    Organize.saveOrder(d, 1, true, 14);
    check(Organize.order(d, 0)==1 && Organize.order(d, 1)==7 && Organize.order(d, 2)==13);
    check(Organize.containerOrder(d, 2)==14);
    for (int mode=0; mode<15; mode++) {
      Organize.saveOrder(d, 0, false, mode);
      for (int active=0; active<3; active++) {
        d.m_128405_("active",active);
        var plan = new Organize.Plan();
        plan.allPages(d);
        for (int page=0;page<3;page++) {
          int m=Organize.order(d,page);
          var grid=plan.grid(3,m);
          for (int i=0;i<3;i++) {
            grid.include(i);
            var s=stack(i+1,64,page+"-"+i);
            s.item=new Item();
            s.m_41784_().m_128405_("damageLimit",100);
            s.m_41784_().m_128405_("damage",i*10);
            s.m_41784_().m_128405_("rarity",i);
            plan.add(s,0,v->{});
          }
        }
        var result=plan.sorted(Organize.order(d,active),CategoryRules.DEFAULT);
        check(result.size()==9 && result.get(3).m_41613_()==3 && result.get(6).m_41613_()==1);
        check(result.get(0).m_41613_()==(mode%5==2 || mode%5==4 ? 3:1));
      }
    }
    for (int mode : new int[]{0,5,10}) {
      var plan=new Organize.Plan();
      plan.allPages(d);
      var grid=plan.grid(3,mode);
      int[] slots=new int[27];
      for (int i=0;i<27;i++) {
        int index=SortOrder.cell(i,3,mode);
        if(index==26) continue;
        grid.include(i);
        ItemStack it=i>=3 ? ItemStack.f_41583_ : stack(i+1,64,"item"+i);
        if(i<3) it.item=new Item();
        plan.add(it,0,v->slots[index]=v.m_41613_());
      }
      plan.commit(plan.sorted(7,CategoryRules.DEFAULT));
      check(slots[0]==1 && slots[mode==10?9:1]==2 && slots[26]==0 && Arrays.stream(slots).sum()==6);
    }
    var restricted=new ListTag();
    restricted.add(StringTag.m_129297_("test:other"));
    d.m_128365_("allow0",restricted);
    var plan=new Organize.Plan();
    plan.allPages(d);
    plan.pages.add(0);plan.pages.add(1);
    plan.add(stack(3,64,"a"),0,v->{});
    plan.add(ItemStack.f_41583_,0,v->{});
    var result=plan.sorted(2,CategoryRules.DEFAULT);
    check(result.get(0)==null && result.get(1).m_41613_()==3);
    plan.stacks.set(1,stack(6,64,"b"));
    check(plan.sorted(2,CategoryRules.DEFAULT)==null && plan.stacks.get(0).m_41613_()==3);
    System.out.println("PASS 45 independent page orders, container isolation, grids, locks and allow lists");
  }
}
