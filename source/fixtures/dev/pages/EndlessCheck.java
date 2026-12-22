package dev.pages;

import static dev.pages.Regression.check;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.*;

final class EndlessCheck {
  static ItemStack sample(Item type, UseAnim anim, int count) {
    var stack = new ItemStack(count);
    stack.item = type;
    stack.anim = anim;
    return stack;
  }

  static ItemStack finish(Player p, ItemStack original, ItemStack result) {
    var event = new Finish(p, original);
    event.setResultStack(result);
    ConsumableEffects.finish(event);
    EndlessFood.finish(event);
    return event.getResultStack();
  }

  static void run() {
    var p = new ServerPlayer();
    check(!EndlessFood.edit(sample(new Item(), UseAnim.NONE, 1), "on"));
    check(!EndlessFood.edit(sample(new ThrowablePotionItem(), UseAnim.DRINK, 1), "on"));
    for (int n : new int[] {1, 2, 64}) {
      var stack = sample(new Item(), UseAnim.EAT, n);
      check(!EndlessFood.edit(stack, "bad"));
      check(EndlessFood.edit(stack, "on"));
      check(ConsumableEffects.edit(stack, new ResourceLocation("minecraft:speed"), 5, 300, false));
      int start = p.timed;
      for (int i = 0; i < 100; i++) {
        stack = finish(p, stack, stack.m_255036_(n - 1));
        check(stack.m_41613_() == n && EndlessFood.enabled(stack) && p.timed == start + i + 1);
      }
      check(EndlessFood.edit(stack, "off") && !EndlessFood.enabled(stack));
      check(finish(p, stack, stack.m_255036_(n - 1)).m_41613_() == n - 1 && p.timed == start + 101);
    }
    System.out.println(
        "PASS 300 simulated meals, one effect per serving, counts 1/2/64, toggle off, nonfood and"
            + " throwable exclusion");
    for (Player side : new Player[] {p, new LocalPlayer()}) {
      for (Item type : new Item[] {new Item(), new PotionItem(), new HoneyBottleItem()}) {
        var food = sample(type, type.getClass() == Item.class ? UseAnim.EAT : UseAnim.DRINK, 1);
        check(EndlessFood.edit(food, "on"));
        var next = finish(side, food, new ItemStack(Items.f_42590_));
        check(EndlessFood.enabled(next) && next.item == type && next.m_41613_() == 1);
      }
      for (int before : new int[] {0, 7, 63, 64}) {
        var honey = sample(new HoneyBottleItem(), UseAnim.DRINK, 8);
        check(EndlessFood.edit(honey, "on"));
        var bottle = new ItemStack(Items.f_42590_);
        bottle.m_41764_(before);
        side.inv.m_6836_(15, bottle);
        side.using = honey;
        EndlessFood.beforeFinish(new Tick(side, honey, 1));
        var original = honey.m_41777_();
        honey.m_41774_(1);
        if (before < 64) bottle.m_41764_(before + 1);
        else {
          var toss = new ItemTossEvent();
          toss.p = side;
          toss.e.item = new ItemStack(new Item());
          EndlessFood.onDrop(toss);
          check(!toss.cancelled);
          toss.e.item = new ItemStack(Items.f_42590_);
          EndlessFood.onDrop(toss);
          check(toss.cancelled);
          toss.cancelled = false;
          EndlessFood.onDrop(toss);
          check(!toss.cancelled);
        }
        var restored = finish(side, original, honey);
        check(restored.m_41613_() == 8 && bottle.m_41613_() == before);
      }
    }
    System.out.println(
        "PASS simulated client/server last serving and stacked honey, original containers"
            + " preserved, only matching overflow drop cancelled");
    var food = sample(new Item(), UseAnim.EAT, 4);
    var editor = new ItemEditorScreen(null, 9, food.m_41777_(), 0, 0);
    editor.f_96541_.f_91074_.inv.m_6836_(9, food);
    editor.mode = ItemEditorScreen.ENDLESS;
    editor.submit = new Button();
    for (String flag : new String[] {"on", "off"}) {
      editor.toggleFood();
      var a = (Pages.Action) Pages.NET.packet;
      check(a.op().equals("endless") && a.key().equals(flag) && a.slot() == 9);
      check(EndlessFood.edit(food, a.key()));
      Pages.lastReply = new EditSession.Reply(a.token(), true, 4);
      editor.m_86600_();
      check(
          editor.saved
              && !editor.session.busy()
              && EndlessFood.enabled(editor.stack) == flag.equals("on"));
    }
    System.out.println(
        "PASS simulated food immortality panel, on and off request, acknowledgement and label"
            + " state");
  }
}
