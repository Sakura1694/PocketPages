package dev.pages;

import static dev.pages.Regression.check;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class ToolbarCheck {
  static void run() {
    var menu = new AbstractContainerMenu();
    var screen = new AbstractContainerScreen<>(menu);
    var layout =
        StripLayout.fit(
            StripLayout.actions(StripLayout.DEFAULT, false),
            false,
            0,
            480,
            270,
            152,
            52,
            176,
            166,
            false,
            0);
    int buff = layout.hit(148, 8);
    int number = layout.hit(38, 8);
    QuickBar.press(screen, number, 0);
    check(Client.opened instanceof PageSettings settings && settings.parent == screen);
    Client.opened = null;
    QuickBar.press(screen, number, 1);
    check(Rails.open(screen) && Client.opened == null);
    QuickBar.press(screen, number, 1);
    check(!Rails.open(screen) && Client.opened == null);
    System.out.println(
        "PASS page counter left-click opens page settings and right-click expands or collapses the"
            + " shelf");
    Pages.cheats = true;
    menu.cursor = new ItemStack(12);
    Pages.shown = 2;
    Pages.firstRow = 4;
    QuickBar.press(screen, number, 1);
    check(Rails.open(screen) && menu.cursor.m_41613_() == 12);
    QuickBar.press(screen, number, 1);
    {
      int button = 0;
      Pages.NET.packet = null;
      QuickBar.press(screen, number, button);
      check(
          Pages.NET.packet instanceof Pages.Move m
              && m.source() == 2
              && m.dest() == 2
              && m.slot() == -1
              && m.first() == 4
              && m.check() == 12);
      Object sent = Pages.NET.packet;
      QuickBar.press(screen, number, button);
      check(Pages.NET.packet == sent);
      Rails.init(screen);
    }
    Pages.shown = Pages.firstRow = 0;
    System.out.println(
        "PASS left-click deposits into the displayed page, duplicate clicks blocked");
    QuickBar.press(screen, buff, 0);
    check(Client.opened == null && menu.cursor.m_41613_() == 12);
    menu.cursor = ItemStack.f_41583_;
    QuickBar.press(screen, buff, 0);
    check(Client.opened instanceof PlayerScreen panel && panel.parent == screen && panel.effects);
    Pages.cheats = false;
    QuickBar.press(screen, buff, 0);
    check(Client.opened instanceof Hub config && config.parent == screen && !Pages.cheats);
    Client.opened = null;
    QuickBar.press(screen, layout.hit(80, 8), 0);
    check(Rails.open(screen) && Selection.active != null && Client.opened == null);
    Selection.active.tool("done");
    check(Selection.active == null && Rails.open(screen));
    Rails.close();
    QuickBar.press(screen, 12, 0);
    check(Tools.lockMode);
    QuickBar.press(screen, 12, 0);
    check(!Tools.lockMode);
    QuickBar.press(screen, 10, 0);
    check(Pages.NET.packet instanceof Pages.Action a && a.key().equals("undo"));
    System.out.println("PASS Buff, multi-select entry and exit, lock toggle and undo shortcuts");
    var chest = new AbstractContainerMenu();
    chest.f_38840_ = 42;
    Minecraft.current = new Minecraft();
    var player = Minecraft.current.f_91074_;
    player.f_36096_ = chest;
    chest.f_38839_.add(new Slot(12));
    for (int i = 9; i < 36; i++) {
      var slot = new Slot(0);
      slot.index = i;
      slot.f_40218_ = player.inv;
      chest.f_38839_.add(slot);
    }
    var box = new AbstractContainerScreen<>(chest);
    Pages.NET.packet = null;
    QuickBar.press(box, StripLayout.TAKE, 0);
    check(Pages.NET.packet == null);
    QuickBar.press(box, StripLayout.TAKE, 0);
    check(
        Pages.NET.packet instanceof Pages.Action take
            && take.key().equals("take")
            && take.check() == 42);
    Pages.NET.packet = null;
    QuickBar.press(screen, StripLayout.TAKE, 0);
    QuickBar.press(screen, StripLayout.TAKE, 0);
    check(Pages.NET.packet == null);
    Minecraft.current = null;
    System.out.println(
        "PASS chest Take All requires confirmation and sends correct menu, unavailable in bag");
  }
}
