package dev.pages;

import static dev.pages.ConsumableEffects.*;
import static dev.pages.Regression.check;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Finish;

class MealCheck {
  static void run() {
    var timed = new ResourceLocation("minecraft:speed");
    var instant = new ResourceLocation("mod:instant");
    for (UseAnim anim : new UseAnim[] {UseAnim.EAT, UseAnim.DRINK, UseAnim.NONE}) {
      var stack = new ItemStack(1);
      stack.anim = anim;
      if (anim == UseAnim.NONE) stack.item = new PotionItem();
      var p = new ServerPlayer();
      check(supports(stack));
      check(!edit(stack, new ResourceLocation("absent:unknown"), 1, 100, false));
      check(edit(stack, timed, 2, 30, false));
      check(edit(stack, instant, 3, 1, false));
      check(read(stack).size() == 2);
      check(read(stack).get("minecraft:speed").equals(new Value(2, 30)));
      check(p.timed == 0 && p.instant == 0);
      finish(new Finish(p, stack));
      if (anim == UseAnim.NONE) {
        check(p.timed == 0 && p.instant == 0 && stack.m_41783_().m_128425_(POTION, 9));
      } else {
        check(p.timed == 1 && p.instant == 1 && stack.m_41783_().m_128425_(FOOD, 9));
      }
      check(edit(stack, timed, 0, 1, false) && read(stack).size() == 1);
      check(edit(stack, null, 0, 0, true) && !stack.m_41782_());
    }
    var plain = new ItemStack(1);
    check(!edit(plain, timed, 1, 1, false) && !plain.m_41782_());
    System.out.println(
        "PASS simulated consumption: food and drink finish, timed and instant once, native potion"
            + " bypass, non-food and missing-effect rejection");
  }
}
