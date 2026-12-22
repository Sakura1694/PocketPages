package dev.pages;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Own one Forge layer. Only the front panel receives a render pass, ticks and input. */
abstract class PanelHost extends Screen {
  private final Deque<Screen> panels = new ArrayDeque<>();

  PanelHost(Component title) {
    super(title);
  }

  final Screen front() {
    Screen top = panels.peek();
    return top instanceof PanelHost host ? host.front() : top == null ? this : top;
  }

  void open(Screen panel) {
    panel.m_6575_(Minecraft.m_91087_(), f_96543_, f_96544_);
    panels.push(panel);
  }

  final void back() {
    if (!panels.isEmpty()) panels.pop().m_7861_();
  }

  @Override
  public final void m_7861_() {
    while (!panels.isEmpty()) back();
    super.m_7861_();
  }

  @Override
  protected final void m_7856_() {
    for (Screen panel : panels) panel.m_6574_(Minecraft.m_91087_(), f_96543_, f_96544_);
    initMain();
  }

  abstract void initMain();

  @Override
  public final void m_86600_() {
    if (panels.isEmpty()) tickMain();
    else panels.peek().m_86600_();
  }

  abstract void tickMain();

  @Override
  public final void m_88315_(GuiGraphics g, int x, int y, float partial) {
    if (panels.isEmpty()) drawMain(g, x, y, partial);
    else panels.peek().m_280264_(g, x, y, partial);
  }

  abstract void drawMain(GuiGraphics g, int x, int y, float partial);

  final void widgets(GuiGraphics g, int x, int y, float partial) {
    super.m_88315_(g, x, y, partial);
  }

  @Override
  public final boolean m_5534_(char c, int mods) {
    return panels.isEmpty() ? typeMain(c, mods) : panels.peek().m_5534_(c, mods);
  }

  boolean typeMain(char c, int mods) {
    return super.m_5534_(c, mods);
  }

  @Override
  public final boolean m_7933_(int key, int scan, int mods) {
    return panels.isEmpty() ? keyMain(key, scan, mods) : panels.peek().m_7933_(key, scan, mods);
  }

  boolean keyMain(int key, int scan, int mods) {
    return super.m_7933_(key, scan, mods);
  }

  @Override
  public final boolean m_6050_(double mx, double my, double delta) {
    return panels.isEmpty() ? scrollMain(mx, my, delta) : panels.peek().m_6050_(mx, my, delta);
  }

  boolean scrollMain(double mx, double my, double delta) {
    return super.m_6050_(mx, my, delta);
  }

  @Override
  public final boolean m_6375_(double mx, double my, int b) {
    return panels.isEmpty() ? clickMain(mx, my, b) : panels.peek().m_6375_(mx, my, b);
  }

  boolean clickMain(double mx, double my, int b) {
    return super.m_6375_(mx, my, b);
  }

  @Override
  public final boolean m_7979_(double mx, double my, int b, double dx, double dy) {
    return panels.isEmpty()
        ? dragMain(mx, my, b, dx, dy)
        : panels.peek().m_7979_(mx, my, b, dx, dy);
  }

  boolean dragMain(double mx, double my, int b, double dx, double dy) {
    return super.m_7979_(mx, my, b, dx, dy);
  }

  @Override
  public final boolean m_6348_(double mx, double my, int b) {
    return panels.isEmpty() ? releaseMain(mx, my, b) : panels.peek().m_6348_(mx, my, b);
  }

  boolean releaseMain(double mx, double my, int b) {
    return super.m_6348_(mx, my, b);
  }
}
