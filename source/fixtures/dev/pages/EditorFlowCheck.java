package dev.pages;

import static dev.pages.Regression.check;

import java.util.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

class EditorFlowCheck {
  static void run() {
    var stack = new ItemStack(1);
    stack.anim = UseAnim.EAT;
    var screen = new ItemEditorScreen(null, 0, stack, 0, 0);
    screen.f_96541_.f_91074_.inv.m_6836_(0, stack);
    screen.mode = ItemEditorScreen.CONSUME;
    screen.w = 306;
    screen.h = 214;
    var entries = new ArrayList<Choices.Entry>();
    for (int i = 0; i < 20; i++) entries.add(new Choices.Entry("other:item" + i, "other"));
    var row = new Choices.Entry("minecraft:speed", "速度");
    var second = new Choices.Entry("mod:instant", "瞬时");
    entries.add(row);
    entries.add(second);
    var choices = new Choices(entries);
    screen.picker = new Picker(9, 52, choices);
    screen.picker.consumable = true;
    screen.submit = new Button();
    screen.value = new EditBox();
    screen.seconds = new EditBox();
    screen.query = new EditBox();
    FieldChanges.listen(screen.value, screen::edited);
    FieldChanges.listen(screen.seconds, screen::edited);
    choices.scrollTo(14);
    screen.m_6375_(30, 167, 0);
    check(choices.selected == row && !screen.typedValue);
    screen.value.m_94144_("3");
    screen.seconds.m_94144_("0");
    screen.m_6375_(30, 186, 0);
    check(!screen.session.busy() && !screen.error.isEmpty() && choices.selected == row);
    screen.seconds.m_94144_("90");
    screen.m_6375_(30, 186, 0);
    var request = (Pages.Action) Pages.NET.packet;
    check(
        request.key().equals("minecraft:speed")
            && request.value() == 3
            && request.equipment() == 90);
    check(screen.session.busy() && choices.selected == row);
    Pages.lastReply = new EditSession.Reply(request.token(), false, 1);
    screen.m_86600_();
    check(
        !screen.session.busy()
            && choices.selected == row
            && screen.seconds.m_94155_().equals("90")
            && screen.typedValue);
    screen.m_6375_(30, 186, 0);
    request = (Pages.Action) Pages.NET.packet;
    check(
        ConsumableEffects.edit(
            stack,
            new ResourceLocation(request.key()),
            request.value(),
            request.equipment(),
            false));
    screen.m_5534_('2', 0);
    Pages.lastReply = new EditSession.Reply(request.token(), true, 1);
    screen.m_86600_();
    check(
        choices.first == 14
            && choices.selected == second
            && screen.value.m_94155_().equals("2")
            && screen.typedValue);
    screen.apply(false);
    request = (Pages.Action) Pages.NET.packet;
    check(request.key().equals("mod:instant") && request.value() == 2);
    check(
        ConsumableEffects.edit(
            stack,
            new ResourceLocation(request.key()),
            request.value(),
            request.equipment(),
            false));
    Pages.lastReply = new EditSession.Reply(request.token(), true, 1);
    screen.m_86600_();
    check(choices.first == 14 && choices.selected == second && screen.saved && !screen.typedValue);
    screen.m_6375_(30, 167, 0);
    check(
        choices.selected == row
            && screen.value.m_94155_().equals("3")
            && screen.seconds.m_94155_().equals("90"));
    for (int mode : new int[] {2, 3}) {
      var next = new Choices.Entry("example:next", "next");
      String id = mode == 2 ? "minecraft:unbreaking" : "minecraft:generic.armor";
      var before = new Choices.Entry(id, "before");
      var current = new Choices(List.of(before, next));
      current.selected = before;
      screen.picker = new Picker(9, 52, current);
      screen.mode = mode;
      screen.seconds = null;
      screen.part = mode == 2 ? 0 : 4;
      screen.value.m_94144_(mode == 2 ? "4" : "-4.5");
      screen.m_6375_(30, 73, 0);
      var action = (Pages.Action) Pages.NET.packet;
      check(action.key().equals(id) && action.op().equals(mode == 2 ? "enchant" : "attribute"));
      check(action.equipment() == screen.part && action.value() == (mode == 2 ? 4 : -4.5));
      check(screen.session.busy() && current.selected == before);
      Pages.lastReply = new EditSession.Reply(action.token(), false, 1);
      screen.m_86600_();
      check(current.selected == before && screen.typedValue && !screen.session.busy());
    }
    System.out.println(
        "PASS enchantment and attribute row switches submit previous ID, value and equipment slot"
            + " before navigation");
    System.out.println(
        "PASS item editor simulated clicks: invalid input, server rejection, auto-save before"
            + " switch, fast typing, apply keeps scroll and values");
  }
}
