package dev.pages;

import static dev.pages.Regression.check;
import java.lang.ref.WeakReference;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** A modded slot can pass simulation and decline the actual empty write. */
final class SettlementCheck {
  public static void main(String[] args) {
    var one = new ServerPlayer();
    var two = new ServerPlayer();
    check(Operations.acceptToken(one, 101) && Operations.acceptToken(two, 101));
    Operations.clear(one);
    check(!Operations.acceptToken(one, 101) && !Operations.acceptToken(one, 100));
    check(Operations.acceptToken(one, 102) && !Operations.acceptToken(one, 101));
    Operations.logout(one);
    check(Operations.acceptToken(one, 1) && !Operations.acceptToken(two, 101));
    check(Operations.acceptToken(one, Integer.MAX_VALUE));
    check(Operations.acceptToken(one, Integer.MIN_VALUE));
    check(!Operations.acceptToken(one, Integer.MAX_VALUE));
    System.out.println("PASS per-player single/batch tokens, undo, stale requests, logout, signed wrap");

    for (boolean reject : new boolean[]{false,true}) {
      for (boolean intoBox : new boolean[]{false,true}) {
        var p=new ServerPlayer();
        var d=new CompoundTag();
        var first=new Slot(17);
        var second=new Slot(29);
        second.reject=reject;
        var dest=new Slot(0);
        second.f_40219_=1; dest.f_40219_=2;
        var grid=new BoxGrid(List.of(first,second,dest));
        var clip=new Operations.Clip(true,-1,new int[]{256,257},
            List.of(first.stack.m_41777_(),second.stack.m_41777_()),new WeakReference<>(p.f_36096_));
        String error=Operations.place(p,d,clip,1,intoBox?258:-1,grid);
        int moved=dest.stack.m_41613_()+Storage.read(p,d,1,9).m_41613_();
        int total=first.stack.m_41613_()+second.stack.m_41613_()+moved;
        System.out.println("container -> "+(intoBox?"container":"hidden page")+" reject="+reject
            +" before=46 after="+total+" moved="+moved+" message="+error);
        check(total==46 && moved==(reject?0:46) && reject!=error.isEmpty());
        if(reject)check(first.stack.m_41613_()==17 && second.stack.m_41613_()==29);
      }
    }
    System.out.println("PASS container cut/paste verification and full rollback");
  }
}
