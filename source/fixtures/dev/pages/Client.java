package dev.pages;

import net.minecraft.network.chat.Component;

class Client {
  static final PageInput turns = new PageInput();
  static net.minecraft.client.gui.screens.Screen opened;

  static void overlay(net.minecraft.client.gui.screens.Screen child) {
    opened = child;
  }

  static boolean inventory(net.minecraft.client.gui.screens.Screen screen) {
    return !(screen
            instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s)
        || s.m_6262_().f_38840_ == 0;
  }

  static net.minecraft.client.gui.screens.Screen closed;

  static void dismiss(net.minecraft.client.gui.screens.Screen child) {
    closed = child;
  }

  static int menuId(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
    return screen == null ? 0 : screen.m_6262_().f_38840_;
  }

  static Component text(String s) {
    return null;
  }
}
