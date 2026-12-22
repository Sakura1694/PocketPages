package dev.pages;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

final class Ui {
  static void panel(GuiGraphics g, int x, int y, int w, int h) {
    g.m_280509_(x, y, x + w, y + h, -15658735);
    g.m_280509_(x + 1, y + 1, x + w - 1, y + h - 1, -1);
    g.m_280509_(x + 3, y + 3, x + w - 1, y + h - 1, -11184811);
    g.m_280509_(x + 3, y + 3, x + w - 3, y + h - 3, -3750202);
  }

  static void slot(GuiGraphics g, int x, int y, int u, boolean hover) {
    g.m_280411_(AbstractContainerScreen.f_97725_, x, y, u, u, 7.0F, 83.0F, 18, 18, 256, 256);
    if (hover) {
      g.m_280509_(x + 1, y + 1, x + u - 1, y + u - 1, -2130706433);
    }
  }

  static void item(GuiGraphics g, ItemStack item, String count, int left, int top, int u) {
    Minecraft mc = Minecraft.m_91087_();
    g.m_280168_().m_85836_();
    g.m_280168_().m_252880_(left, top, 0.0F);
    g.m_280168_().m_85841_(u / 18.0F, u / 18.0F, 1.0F);
    g.m_280480_(item, 1, 1);
    if (count.length() < 3 || count.startsWith("§e")) {
      g.m_280302_(mc.f_91062_, item, 1, 1, count.equals("1") ? null : count);
    } else {
      g.m_280168_().m_252880_(17.0F, 10.0F, 200.0F);
      String amount = count;
      float scale = Math.min(0.77F, 16.0F / mc.f_91062_.m_92895_(amount));
      g.m_280168_().m_85841_(scale, scale, 1.0F);
      g.m_280488_(mc.f_91062_, amount, -mc.f_91062_.m_92895_(amount), 0, -5439489);
    }

    g.m_280168_().m_85849_();
  }
}
