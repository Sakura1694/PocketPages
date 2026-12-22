package dev.pages;

record Dock(int x, int y, int w, boolean top) {
  static boolean side(int left, int height, boolean box) {
    return box && left >= 115 && height >= 200;
  }

  static Dock tools(
      int width,
      int height,
      int left,
      int top,
      int guiWidth,
      int guiHeight,
      boolean creative,
      boolean box,
      int count) {
    if (side(left, height, box)) {
      int y = Math.min(height - count * 15 - 3, Math.max(4, (height - count * 15) / 2 + 10));
      return new Dock(left - 51, y, 30, false);
    } else {
      return at(width, height, left, top, guiWidth, guiHeight, creative, count);
    }
  }

  static int characterY(int top, int tabsY, boolean personal) {
    return Math.max(1, Math.min(tabsY - 42, personal ? top + 8 : tabsY - 42));
  }

  static Dock at(
      int width,
      int height,
      int left,
      int top,
      int guiWidth,
      int guiHeight,
      boolean creative,
      int count) {
    int y = creative ? top + guiHeight + 32 : top - 17;
    int w = Math.min(29, Math.min(width - 4, guiWidth + 30) / count);
    if (y >= 0 && y + 15 <= height) {
      int x = Math.max(2, Math.min(width - 2 - count * w, left + (guiWidth - count * w) / 2));
      return new Dock(x, y, w, true);
    } else {
      int right = left + guiWidth + 2;
      int size = Math.min(29, Math.max(1, width - right));
      return size >= 16
          ? new Dock(right, Math.max(0, (height - count * 15) / 2), size, false)
          : new Dock(
              Math.max(0, left - 46),
              Math.max(0, (height - count * 15) / 2),
              Math.max(1, Math.min(26, left - 20)),
              false);
    }
  }
}
