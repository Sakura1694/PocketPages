package net.minecraft.client.gui.screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public class Screen {
  public void m_232761_() {}

  public Minecraft f_96541_ = new Minecraft();

  public void m_7522_(net.minecraft.client.gui.components.events.GuiEventListener x) {}

  public net.minecraft.client.gui.components.events.GuiEventListener focused;

  public net.minecraft.client.gui.components.events.GuiEventListener m_7222_() {
    return focused;
  }

  public int frames, starts, ends, clicks, ticks;
  public int f_96543_ = 480, f_96544_ = 246;

  public Screen(Component text) {}

  public void m_6575_(Minecraft mc, int width, int height) {
    starts++;
  }

  public void m_7861_() {
    ends++;
  }

  public void m_86600_() {
    ticks++;
  }

  public void m_280264_(GuiGraphics g, int mx, int my, float tick) {
    frames++;
  }

  public boolean m_6375_(double mx, double my, int b) {
    clicks++;
    return true;
  }
}
