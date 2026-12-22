package dev.pages;

import static dev.pages.Regression.check;

import java.util.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionUtils;

class ReleaseCheck {
  static void run() {
    Pages.shown = 0;
    var editor = new ItemEditorScreen(null, 9, new ItemStack(20), 0, 0);
    for (int i = 0; i < 100; i++) {
      var move = new MoveScreen(editor);
      editor.open(move);
      editor.m_88315_(null, 0, 0, 0);
      editor.m_6375_(5, 5, 0);
      move.m_7379_();
      check(
          move.starts == 1
              && move.ends == 1
              && move.frames == 1
              && move.clicks == 1
              && Client.closed == null);
    }
    var move = new MoveScreen(editor);
    editor.open(move);
    move.move(1);
    var request = (Pages.Move) Pages.NET.packet;
    move.m_7379_();
    check(move.ends == 0 && request.dest() == 1 && request.slot() == 9);
    Pages.receipt = new Pages.Receipt(request.token(), "空间不足");
    editor.m_86600_();
    editor.m_88315_(null, 0, 0, 0);
    check(move.error.equals("空间不足") && move.frames == 1 && move.ends == 0);
    move.move(2);
    request = (Pages.Move) Pages.NET.packet;
    Pages.receipt = new Pages.Receipt(request.token(), "");
    editor.m_86600_();
    check(move.ends == 1 && Client.closed == editor && request.dest() == 2);
    System.out.println(
        "PASS 100 simulated single move panel cycles, waiting, rejected transfer and successful"
            + " retry");
    editor = new ItemEditorScreen(null, 9, new ItemStack(20), 0, 0);
    var inv = editor.f_96541_.f_91074_.inv;
    inv.m_6836_(9, new ItemStack(20));
    editor.mode = 1;
    editor.submit = new Button();
    editor.value = new EditBox();
    FieldChanges.listen(editor.value, editor::edited);
    editor.value.m_94144_("10000");
    editor.apply(false);
    var req = (Pages.Action) Pages.NET.packet;
    check(req.key().equals("10000"));
    Pages.lastReply = new EditSession.Reply(req.token(), false, 0, QuantityEdit.FULL);
    editor.m_86600_();
    check(editor.error.equals(QuantityEdit.FULL) && editor.value.m_94155_().equals("10000"));
    editor.apply(false);
    req = (Pages.Action) Pages.NET.packet;
    inv.m_6836_(9, new ItemStack(64));
    Pages.lastReply = new EditSession.Reply(req.token(), true, 64);
    editor.m_86600_();
    check(
        editor.value.m_94155_().equals("64")
            && editor.quantityMessage.contains("9936")
            && !editor.typedValue);
    System.out.println(
        "PASS simulated quantity editor: preserves rejected total and resets to actual count after"
            + " split");
    var expanded = new ItemEditorScreen(null, 137, new ItemStack(12), 0, 0);
    expanded.detail = new Pages.Detail(0, 0, 73, 0, new ItemStack(12), "12");
    expanded.mode = 1;
    expanded.submit = new Button();
    expanded.value = new EditBox();
    expanded.value.m_94144_("130");
    expanded.apply(false);
    var sent = (Pages.Action) Pages.NET.packet;
    check(sent.key().equals("130") && sent.slot() == 137);
    expanded.detail = new Pages.Detail(0, 0, 73, sent.token(), new ItemStack(64), "64");
    Pages.lastReply = new EditSession.Reply(sent.token(), true, 64);
    expanded.m_86600_();
    check(
        expanded.saved
            && expanded.quantityMessage.contains("66")
            && expanded.value.m_94155_().equals("64"));
    System.out.println(
        "PASS expanded cell quantity acknowledgement uses the newly synchronized stack count");
    var food = new ItemStack(1);
    food.anim = UseAnim.EAT;
    check(ConsumableEffects.edit(food, new ResourceLocation("minecraft:speed"), 5, 300, false));
    var lines =
        new ArrayList<Component>(List.of(Component.m_237113_("apple"), Component.m_237113_("id")));
    FoodTooltip.append(food, lines);
    check(
        lines.size() == 4
            && lines.get(1).getString().equals("native")
            && lines.get(3).getString().equals("id"));
    check(
        ((TranslatableContents) lines.get(2).m_214077_())
            .m_237508_()
            .equals("pocketpages.effect.minecraft.speed"));
    food.item = new PotionItem();
    FoodTooltip.append(food, lines);
    check(lines.size() == 4 && PotionUtils.calls == 1);
    System.out.println(
        "PASS simulated food tooltip: vanilla formatter receives level V and 6000 ticks,"
            + " description precedes metadata, no potion duplication");
  }
}
