package dev.pages;

import net.minecraft.client.gui.GuiGraphics;

/** The hit box and drawing share one layout. Coordinates are GUI pixels. */
record QuickSortButtons(int right, int top) {
  static final int SIZE = 9;
  static final int STEP = SIZE + 1;

  int left(int mode) {
    return right - SIZE - (2 - mode) * STEP;
  }

  int hit(double x, double y) {
    if (y < top || y >= top + SIZE) return -1;
    for (int mode = 0; mode < 3; mode++) if (x >= left(mode) && x < left(mode) + SIZE) return mode;
    return -1;
  }

  void draw(GuiGraphics g, int hover) {
    for (int mode = 0; mode < 3; mode++) {
      int x = left(mode);
      boolean hot = mode == hover;
      int ink = hot ? 0xff202038 : 0xff404040;
      g.m_280509_(x, top, x + SIZE, top + SIZE, hot ? 0xff30304c : 0xff555555);
      g.m_280509_(x, top, x + SIZE - 1, top + SIZE - 1, hot ? 0xffe0e7ff : 0xffffffff);
      g.m_280509_(x + 1, top + 1, x + SIZE - 1, top + SIZE - 1, hot ? 0xffa4aff0 : 0xffc6c6c6);
      for (int line = 0; line < 3; line++) {
        int offset = 2 + 2 * line;
        if (mode == 2) g.m_280509_(x + offset, top + 2, x + offset + 1, top + 7, ink);
        else
          g.m_280509_(
              x + 2, top + offset, x + 7 - (mode == 0 ? line * 2 : 0), top + offset + 1, ink);
      }
    }
  }
}
